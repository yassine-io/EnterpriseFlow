# Logical PostgreSQL model

[Domain and UML](domain-model.md) · [Decisions for review](open-decisions.md)

This is a proposed mapping for issue #3. Table and column names, nullability
and storage choices are subject to review. No schema change ships with this
design. Later Flyway migrations will create the schema incrementally.
Hibernate will validate the mappings.

## Reading the tables

- Every table has an `id` primary key of type `uuid`. All references are
  `uuid` foreign keys to the target table's `id`.
- A trailing `?` marks a nullable column. Other columns are required in this
  proposal. A suffix of `_at` means `timestamptz`, and `_date` means `date`.
  Flags are `boolean`. Names, messages, hashes and enum labels use `text`.
- `users`, `departments`, `employee_profiles`, `projects` and `tasks`
  also carry `created_at` and `updated_at`.

## Current records

| Table | Data columns | Foreign keys |
| --- | --- | --- |
| `users` | `email`, `password_hash`, `role`, `enabled` | None |
| `departments` | `name`, `description?`, `enabled` | `manager_user_id` → `users` |
| `employee_profiles` | `first_name`, `last_name`, `job_title?` | `user_id` → `users`, `department_id?` → `departments` |
| `projects` | `name`, `description?`, `status`, `start_date`, `end_date?`, `archived_at?` | `owner_user_id` → `users` |
| `project_members` | `joined_at`, `left_at?` | `project_id` → `projects`, `user_id` → `users` |
| `tasks` | `title`, `description?`, `status`, `priority`, `due_date?`, `blocking_reason?`, `archived_at?` | `project_id` → `projects`, `created_by_user_id` → `users`, `assignee_user_id?` → `users` |
| `notifications` | `type`, `title`, `message`, `created_at`, `read_at?` | `recipient_user_id` → `users` |

### Constraints and responsibilities

| Rule | PostgreSQL | Application service |
| --- | --- | --- |
| Login and role | Unique `email`. Check `role` against `ADMIN`, `MANAGER`, `EMPLOYEE`. | Normalize email before persistence and lookup. Persist only the password hash. |
| Primary manager | Unique department name. A required manager FK with no uniqueness constraint permits the same manager in multiple departments. | Check manager eligibility when assigning or replacing a manager. Resolve deactivation and role changes under D2. |
| Employment | Unique `user_id` on the profile. A single nullable department FK sets the upper bound to one. | Apply the profile creation rule once D1 is settled. |
| Project | Check `end_date IS NULL OR end_date >= start_date`. | Check ownership, transfer rights and the caller's authorization for this project (D3). |
| Membership | Check `left_at IS NULL OR left_at >= joined_at`. A partial unique index on `(project_id, user_id) WHERE left_at IS NULL` permits one open period. | Close the current period on departure. Confirm re-entry rules and what happens to assigned tasks (D4). |
| Assignment | A single nullable assignee FK permits zero or one assignee. | Verify an active membership for the same project and user at assignment time. A user FK alone cannot enforce that rule. |
| Workflow | Restrict status, priority and action labels to the approved sets once agreed. | Validate allowed transitions, user permissions, blocking reasons and applicable date rules (D5–D6). |
| Notification | A null `read_at` represents unread. | Enforce recipient access. Confirm triggers and read behavior (D8). |

The proposed membership index prevents duplicate open periods. It does not
check for overlaps between closed periods. A permanent unique pair would
prevent recording a second period for a returning member.

## History

Each proposed history row has its own `id`, a required parent FK,
`changed_at` and `changed_by_user_id` → `users`. D7 asks whether a change
can occur without a user initiating it. All additional `*_user_id` columns
also reference `users`. Each user can appear in many changes.

| Table | Parent | Change data |
| --- | --- | --- |
| `project_status_history` | `project_id` → `projects` | `previous_status?`, `new_status` |
| `project_lifecycle_history` | `project_id` → `projects` | `action` |
| `project_ownership_history` | `project_id` → `projects` | `previous_owner_user_id?`, `new_owner_user_id` |
| `task_status_history` | `task_id` → `tasks` | `previous_status?`, `new_status`, `blocking_reason?` |
| `task_assignment_history` | `task_id` → `tasks` | `previous_assignee_user_id?`, `new_assignee_user_id?` |
| `task_lifecycle_history` | `task_id` → `tasks` | `action` |

An assignment from null to a user records a first assignment. A change from
one user to another records reassignment. A change to null records removal.
For changes only, `previous_assignee_user_id IS DISTINCT FROM new_assignee_user_id`
rejects no-ops, including two nulls. D7 determines whether to log initial
states and how to represent them.

The proposed `archived_at` keeps the last workflow status available during
archival. Lifecycle history records each archive and restore. D5 must settle
whether archival is independent of status before either representation is
implemented. Membership periods preserve their own history under D4.

## Transaction boundaries and verification

The application service should update the current record and append its
history in one transaction. Keep historical references intact during
deactivation, transfer, removal and archival. Avoid cascading deletes into
history. Coordinate assignment and membership removal on the same membership
row so a concurrent departure cannot invalidate the assignment check.

When mappings are implemented, test each migration against PostgreSQL with
Hibernate validation enabled. Cover duplicate open memberships, an invalid
project date range, concurrent removal and assignment, and rollback when a
history write fails. Verify that reassignment preserves the original creator
and all prior assignments. These are planned integration tests.
