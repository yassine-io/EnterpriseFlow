# Logical PostgreSQL model

[Domain and UML](domain-model.md) · [Decision register](open-decisions.md)

This design proposes a relational mapping for V1. Later Flyway migrations
will define the schema and Hibernate will validate it. No business tables
or migrations are implemented here.

## Column conventions

- Every table, including every history table, has `id uuid PRIMARY KEY`.
  Each reference below is a UUID foreign key to the named table's `id`.
- A trailing `?` marks a nullable column. All other fields are required
  in this proposal. Fields ending in `_at` use `timestamptz`, dates use
  `date`, `enabled` uses `boolean` and other data fields use `text`.
- `users`, `departments`, `employee_profiles`, `projects` and `tasks`
  also have `created_at` and `updated_at`.

## Current records

| Table | Data columns | Foreign keys |
| --- | --- | --- |
| `users` | `email`, `password_hash`, `role`, `enabled` | None |
| `departments` | `name`, `description?`, `enabled` | `manager_user_id` → `users` |
| `employee_profiles` | `first_name`, `last_name`, `job_title?` | `user_id` → `users`, `department_id?` → `departments` |
| `projects` | `name`, `description?`, `status`, `start_date`, `end_date?`, `archived_at?` | `department_id` → `departments`, `created_by_user_id` → `users`, `owner_user_id` → `users` |
| `project_members` | `joined_at`, `left_at?` | `project_id` → `projects`, `user_id` → `users` |
| `tasks` | `title`, `description?`, `status`, `priority`, `due_date?`, `archived_at?` | `project_id` → `projects`, `created_by_user_id` → `users`, `assignee_user_id?` → `users` |
| `notifications` | `type`, `title`, `message`, `created_at`, `read_at?` | `recipient_user_id` → `users` |

## Database constraints

- Normalize email before storage and lookup. Enforce uniqueness on
  `users.email`, `departments.name` and `employee_profiles.user_id`.
  A profile references one account and at most one department. Leave
  `departments.manager_user_id` non-unique to permit multiple departments.
- Check `projects.end_date IS NULL OR projects.end_date >= projects.start_date`.
  Keep department and creator immutable in the project service.
- Check `left_at IS NULL OR left_at >= joined_at`. A partial unique index
  permits a new period on re-entry while preventing duplicate open memberships.

```sql
CREATE UNIQUE INDEX uq_project_members_active
    ON project_members (project_id, user_id)
    WHERE left_at IS NULL;
```

- Use check constraints for the [approved value sets](domain-model.md).
  Restrict `role` to `ADMIN`, `MANAGER`, `EMPLOYEE` and project status to
  `PLANNED`, `ACTIVE`, `ON_HOLD`, `COMPLETED`. Task status permits `TODO`,
  `IN_PROGRESS`, `BLOCKED`, `DONE`. Priority permits `LOW`, `MEDIUM`, `HIGH`,
  `URGENT`. Apply the corresponding status checks to history fields too.
- Restrict notification type to `TASK_ASSIGNED`, `TASK_REASSIGNED`,
  `PROJECT_MEMBER_ADDED` and `PROJECT_MEMBER_REMOVED`. A null `read_at`
  represents unread. Require a recipient even when the account is disabled.
- Model archival with nullable `archived_at` on projects and tasks.
  The stored workflow status survives archival. Compute overdue at read
  time using task status and `due_date`.

## History

All seven proposed tables include `id`, the required parent FK shown below,
`changed_at` and `changed_by_user_id` → `users` for the actor. Every additional
`*_user_id` also references `users`. An actor may appear in any number of
entries. The mapping covers user actions. D7 leaves initial events and
automated actions open.

| Table | Parent FK | Change data |
| --- | --- | --- |
| `department_manager_history` | `department_id` → `departments` | `previous_manager_user_id`, `new_manager_user_id` |
| `project_status_history` | `project_id` → `projects` | `previous_status`, `new_status` |
| `project_lifecycle_history` | `project_id` → `projects` | `action`, `status_at_action` |
| `project_ownership_history` | `project_id` → `projects` | `previous_owner_user_id`, `new_owner_user_id` |
| `task_status_history` | `task_id` → `tasks` | `previous_status`, `new_status`, `reason?` |
| `task_assignment_history` | `task_id` → `tasks` | `previous_assignee_user_id?`, `new_assignee_user_id?` |
| `task_lifecycle_history` | `task_id` → `tasks` | `action`, `status_at_action`, `assignee_user_id?` |

These rows describe changes. Require different old and new values for
transfers, reassignments and status transitions. For task assignments,
`previous_assignee_user_id IS DISTINCT FROM new_assignee_user_id` handles
first assignment, reassignment and removal while rejecting two nulls.

A single `reason` field on each task status change preserves the explanation
for that transition. Require a nonblank reason of at most 1,000 characters
when `new_status = 'BLOCKED'` or when `previous_status = 'DONE'` and
`new_status = 'IN_PROGRESS'`. Validate in the service and mirror the rule
with a row check that explicitly rejects null for those cases. A later
change cannot overwrite an earlier reason.

The proposed lifecycle action values are `ARCHIVE` and `RESTORE`.
`status_at_action` captures the underlying status at each operation.
Task lifecycle rows also capture the optional assignee. Keep these records
separate from status, assignment and ownership history. Preserve historical
references through deactivation, membership removal and archival. Avoid
cascading deletes into history.

## Transactions

An ordinary FK proves the referenced row exists. It cannot enforce actor
permissions, account eligibility or the existence of an open membership.
The partial unique index limits open periods but cannot require one. A
foreign key targeting just the project/user pair in `project_members`
cannot use the partial index as a unique target. That pair can occur
in several historical rows.

For every committed project, exactly one open membership must match
both `project_members.project_id = projects.id` and
`project_members.user_id = projects.owner_user_id`. Check this invariant
at creation, transfer and departure. The required owner FK to `users`
allows the project row to be inserted before the first membership within
the same transaction.

Enforce the following in application service transactions. Coordinate
competing changes using a consistent lock order and recheck eligibility
before writing. A failed check or history insert rolls back the change.

| Operation | Checks and writes in one transaction |
| --- | --- |
| Create account or change role | Check one global role. Ensure MANAGER and EMPLOYEE have exactly one profile at commit. ADMIN may have none. A unique profile FK alone enforces only the upper bound. |
| Create department or replace manager | Require an enabled MANAGER with a profile. On replacement update the manager FK and append manager history. Resolve employee supervision through the department, leaving profiles intact. |
| Disable manager | ADMIN appoints a replacement for each managed department first. Coordinate with concurrent appointments and verify no department still points to that manager. Retain the account and history. D3 and D4 cover other outstanding responsibilities. |
| Create project | Check department authorization. For an eligible creator, insert the project with creator and owner equal, then insert the creator's active membership before commit. Record the member addition. ADMIN creation remains blocked by D3. |
| Transfer ownership | Check transfer authority and lock the project and candidate membership. Require an enabled MANAGER or EMPLOYEE with a profile and an open period for this project. Update only the owner reference and append ownership history. Preserve the creator. |
| Add or remove member | Check management scope. Only MANAGER and EMPLOYEE can join. Insert a fresh period or set `left_at`. Serialize removal with transfers and assignments. Require ownership transfer before owner departure. D4 remains open for members with assigned tasks. |
| Assign task | Verify project authorization and an open same-project membership for a non-null assignee. Coordinate with departure. Write the assignee and assignment history atomically. |
| Change task status | Validate actor, assignment, transition and reason. Write status and status history atomically. An EMPLOYEE may change only the status of their assigned task and supply the required reason. |
| Change project status | Enforce the [transition matrix](domain-model.md#project-workflow) and authorization. Reject ordinary transitions while archived. Write status and history together. |
| Archive or restore | Check permission and current lifecycle state. Set or clear `archived_at` and append lifecycle history. Restore only through the dedicated operation. Retain task assignment and status, project status, related tasks, memberships and all earlier history. |

Apply the [notification triggers](domain-model.md#in-app-notifications) to
successful changes only. Authenticate enabled accounts only. Scope every
notification read or update to the enabled recipient. A recipient FK
cannot authorize access.

## Verification planned for implementation

Run versioned migrations against PostgreSQL. Test concurrent membership
creation, owner transfer versus departure, assignment versus departure,
rollback after a failed history write, and restoration of completed projects
and assigned tasks. Test role and recipient restrictions separately. These
checks require implementation and are outside this documentation change.
