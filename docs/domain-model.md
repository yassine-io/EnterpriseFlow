# EnterpriseFlow domain model

[Issue #3](https://github.com/yassine-io/EnterpriseFlow/issues/3) · V1 design for review · [PostgreSQL model](database-model.md) · [Decision register](open-decisions.md)

The four UML views describe one model. All persisted objects have UUIDs.
Each multiplicity counts instances at that end per instance at the other
end. The diagrams show selected attributes. The database model specifies
nullable fields and foreign keys. V1 excludes comments and attachments.

**Creation conflict (D3).** An ADMIN may create a project globally, but
the creator must become its first owner. Every owner must be an active
member and ADMIN cannot join. No ADMIN creation flow satisfies all four
rules. This design leaves that case open without granting an exception.

## Accounts and departments

```mermaid
classDiagram
    direction LR
    class Role {
        <<enumeration>>
        ADMIN
        MANAGER
        EMPLOYEE
    }
    class User {
        UUID id
        String email
        Role role
        boolean enabled
    }
    class EmployeeProfile {
        UUID id
        String firstName
        String lastName
        String jobTitle
    }
    class Department {
        UUID id
        String name
        boolean enabled
    }
    class Notification {
        UUID id
        NotificationType type
        Instant readAt
    }
    User ..> Role : uses
    User "1" -- "0..1" EmployeeProfile : has
    User "1" -- "0..*" Department : manages
    Department "0..1" -- "0..*" EmployeeProfile : groups
    User "1" -- "0..*" Notification : receives
```

Every user has one global role. The profile multiplicity is **0..1 for
ADMIN** and **1 for MANAGER and EMPLOYEE**. Each profile belongs to exactly
one account. Managing several departments never requires several profiles.

A department requires one enabled MANAGER from creation. An employee belongs
to at most one department and inherits its primary manager. There is no
separate supervisor field. Before disabling a manager, ADMIN must replace
them in every department they manage. Record each reassignment while
preserving profiles and historical references. Disabling an account prevents
authentication and notification access and retains its notifications.

## Projects and membership

```mermaid
classDiagram
    direction TB
    class Department
    class User
    class Project {
        UUID id
        UUID departmentId
        UUID createdByUserId
        UUID ownerUserId
        ProjectStatus status
        LocalDate startDate
        LocalDate endDate
        Instant archivedAt
    }
    class ProjectMember {
        UUID id
        Instant joinedAt
        Instant leftAt
    }
    Department "1" -- "0..*" Project : contains
    User "1" -- "0..*" Project : creates
    User "1" -- "0..*" Project : owns
    Project "1" -- "1..*" ProjectMember : membership periods
    User "1" -- "0..*" ProjectMember : participates through
```

A project's department and original creator never change. The creator
becomes its first owner. Each project must always have one current owner
with an active membership in that project. This requires at least one
membership period per project, including at creation.

| Global role | Projects | Membership |
| --- | --- | --- |
| ADMIN | Create and manage globally, subject to D3 | Manage globally, ineligible to join |
| MANAGER | Create and manage in authorized departments only | Manage in authorized projects, eligible to join |
| EMPLOYEE | Cannot create or modify projects | Cannot manage membership, eligible to join |

Project membership carries no extra role. Ownership does not expand global
permissions. A transfer requires an authorized actor and a new owner who
is an enabled MANAGER or EMPLOYEE with a profile and active membership
in that project. The outgoing owner must transfer ownership before leaving.
A project cannot lose its last owner. D3 covers transfer authority.

A membership is active while `leftAt` is null. Removal ends that period.
Rejoining creates a new UUID and preserves all previous periods. At most
one period per user and project can be active at a time.

### Project workflow

| From | Allowed ordinary transitions |
| --- | --- |
| `PLANNED` | `ACTIVE` |
| `ACTIVE` | `ON_HOLD`, `COMPLETED` |
| `ON_HOLD` | `ACTIVE`, `COMPLETED` |
| `COMPLETED` | None |

The proposed mapping uses `archivedAt` to represent the ARCHIVED state
separately from workflow status. Archiving preserves tasks, memberships,
history and the underlying status. Only a dedicated restore operation can
leave the archived state. An authorized manager can restore the project.
Restoring a previously completed project returns it to `COMPLETED`.

## Tasks

```mermaid
classDiagram
    direction LR
    class Project
    class User
    class Task {
        UUID id
        String title
        TaskStatus status
        TaskPriority priority
        LocalDate dueDate
        Instant archivedAt
    }
    Project "1" -- "0..*" Task : contains
    User "1" -- "0..*" Task : creates
    User "0..1" -- "0..*" Task : assignee
```

Each task belongs to one project. The optional assignee must be an active
member of that project. MANAGER can manage details in authorized projects.
EMPLOYEE can change only the status of their own assigned tasks. A required
transition reason accompanies that change without granting general edit rights.

- Status values are `TODO`, `IN_PROGRESS`, `BLOCKED` and `DONE`.
- Priorities are `LOW`, `MEDIUM`, `HIGH` and `URGENT`.
- Entering `BLOCKED` requires a blocking reason. Reopening from `DONE` to
  `IN_PROGRESS` requires a reopening reason. Both MANAGER and EMPLOYEE
  must supply the applicable reason, up to 1,000 characters. Preserve it
  on the status change. Other transition rules remain open in D6.
- Calculate overdue dynamically from `dueDate` and status. `OVERDUE` is
  neither a stored status nor a persisted flag.
- Logical archival retains the task, its status and its assignment.
  Authorized managers can restore it with that state intact. Archive and
  restore actions have their own lifecycle history.

## Change history

```mermaid
classDiagram
    direction LR
    class Department
    class Project
    class Task
    class DepartmentManagerHistory {
        UUID previousManagerUserId
        UUID newManagerUserId
    }
    class ProjectStatusHistory {
        ProjectStatus previousStatus
        ProjectStatus newStatus
    }
    class ProjectLifecycleHistory {
        LifecycleAction action
        ProjectStatus statusAtAction
    }
    class ProjectOwnershipHistory {
        UUID previousOwnerUserId
        UUID newOwnerUserId
    }
    class TaskStatusHistory {
        TaskStatus previousStatus
        TaskStatus newStatus
        String reason
    }
    class TaskLifecycleHistory {
        LifecycleAction action
        TaskStatus statusAtAction
        UUID assigneeUserId
    }
    class TaskAssignmentHistory {
        UUID previousAssigneeUserId
        UUID newAssigneeUserId
    }
    Department "1" -- "0..*" DepartmentManagerHistory : reassignments
    Project "1" -- "0..*" ProjectStatusHistory : transitions
    Project "1" -- "0..*" ProjectLifecycleHistory : archive and restore
    Project "1" -- "0..*" ProjectOwnershipHistory : transfers
    Task "1" -- "0..*" TaskStatusHistory : transitions
    Task "1" -- "0..*" TaskLifecycleHistory : archive and restore
    Task "1" -- "0..*" TaskAssignmentHistory : assignments
```

Each entry references exactly one parent. The proposed records include
an ID, actor and timestamp. A user may act in many changes. The actor can
differ from the previous and new holders. `DepartmentManagerHistory` is a
proposed way to retain reassignments. See [history fields](database-model.md#history)
for the user references and [transaction rules](database-model.md#transactions)
for how changes and history stay consistent.

## In-app notifications

Only these events generate V1 notifications. The recipient column separates
confirmed delivery from details awaiting review in D8.

| Event | Trigger | Recipient |
| --- | --- | --- |
| `TASK_ASSIGNED` | An unassigned task receives an assignee | New assignee proposed |
| `TASK_REASSIGNED` | The assignee changes | Previous and new assignees when applicable |
| `PROJECT_MEMBER_ADDED` | A membership period opens, including re-entry | Added member proposed |
| `PROJECT_MEMBER_REMOVED` | A membership period closes | Removed member proposed |

Only an enabled recipient can access their own notifications. Account
deactivation preserves every notification. No email delivery is in scope.
