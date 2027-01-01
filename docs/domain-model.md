# EnterpriseFlow domain model

[Issue #3](https://github.com/yassine-io/EnterpriseFlow/issues/3) · V1 design for review · [PostgreSQL model](database-model.md) · [Decision register](open-decisions.md)

The four UML views describe one model. All persisted objects have UUIDs.
Each multiplicity counts instances at that end per instance at the other
end. The diagrams show selected attributes. The database model specifies
nullable fields and foreign keys. V1 excludes comments and attachments.

[D3 is resolved](open-decisions.md#d3-project-ownership-and-authority).
For an ADMIN-created project, the administrator is the permanent creator
and the department's primary manager is the initial owner and first member.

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
preserving profiles and historical references. Deactivate accounts instead
of deleting them. Disabled users cannot authenticate or access notifications.
Their existing notifications and history remain intact.

## Projects and membership

```mermaid
classDiagram
    direction TB
    class Department {
        UUID id
        UUID managerUserId
    }
    class User {
        Role role
        boolean enabled
    }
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
    User "1" -- "0..*" Project : original creator
    User "1" -- "0..*" Project : current owner
    Project "1" -- "1..*" ProjectMember : membership periods
    User "1" -- "0..*" ProjectMember : participates through
```

A project's department and original creator never change. Each project
must have exactly one current owner and an active membership for that
owner in the same project. The UML lower bound of one membership period
counts all periods. The service must also ensure one of them is open for
the owner at commit.

| Global role | Projects | Membership |
| --- | --- | --- |
| ADMIN | Create and manage in any department | Manage globally, ineligible to join |
| MANAGER | Create and manage in authorized departments only | Manage in authorized projects, eligible to join |
| EMPLOYEE | Cannot create or modify projects | Cannot manage membership, eligible to join |

Project membership carries no extra role. Ownership does not expand global
permissions. A transfer requires an authorized actor and a new owner who
is an enabled MANAGER or EMPLOYEE with a profile and active membership
in that project. The outgoing owner must transfer ownership before leaving.
A project cannot lose its last owner. The exact scope of transfer authority
remains [open for review](open-decisions.md#transfer-authority).

A membership is active while `leftAt` is null. Removal ends that period.
Rejoining creates a new UUID and preserves all previous periods. At most
one period per user and project can be active at a time.

### Project creation

An authorized MANAGER becomes the creator, initial owner and first active
member of the project they create. For ADMIN creation the service records
the acting ADMIN as creator and automatically adds the selected department's
primary manager as the first active `ProjectMember` and initial owner.
ADMIN receives no membership. Reject creation if the department lacks an
eligible active MANAGER. Never substitute another owner.

```mermaid
sequenceDiagram
    actor A as ADMIN
    participant S as Project service
    participant DB as PostgreSQL
    A->>S: Create project in selected department
    S->>DB: Begin transaction and lock department
    DB-->>S: Primary manager, account and profile
    alt Missing or ineligible primary manager
        S->>DB: Roll back
        S-->>A: Reject creation
    else Enabled MANAGER with a profile
        S->>DB: Insert project with ADMIN creator and manager owner
        S->>DB: Open first membership for manager only
        S->>DB: Record initial ownership and member addition
        S->>DB: Commit together
        S-->>A: Project created
    end
```

The [creation transaction](database-model.md#project-creation) rolls back
all writes on failure. After creation, the stored owner identifies the
responsible user even if the department changes managers. A transfer
changes the owner and appends history while preserving the creator.

### Project workflow

| From | Allowed ordinary transitions |
| --- | --- |
| `PLANNED` | `ACTIVE` |
| `ACTIVE` | `ON_HOLD`, `COMPLETED` |
| `ON_HOLD` | `ACTIVE`, `COMPLETED` |
| `COMPLETED` | None |

The selected mapping uses `archivedAt` to represent the ARCHIVED state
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
        ProjectLifecycleAction action
        Instant previousArchivedAt
        Instant newArchivedAt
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
        TaskLifecycleAction action
        Instant previousArchivedAt
        Instant newArchivedAt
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
    Project "1" -- "1..*" ProjectOwnershipHistory : initial owner and transfers
    Task "1" -- "0..*" TaskStatusHistory : transitions
    Task "1" -- "0..*" TaskLifecycleHistory : archive and restore
    Task "1" -- "0..*" TaskAssignmentHistory : assignments
```

Each project has an initial `ProjectOwnershipHistory` entry. Only that
entry has no previous owner. Its actor is the creator and its new owner
is the first active member. Each transfer appends the previous and new
owners, the acting user and the change time.

Every history entry references one parent and has a UUID, a user actor
and a change timestamp. A user may act in many changes and may differ
from either affected user. Lifecycle entries record the archive timestamp
before and after the action alongside the preserved workflow status.
Manager reassignment history is mandatory. The `DepartmentManagerHistory`
entity awaits [D7 confirmation](open-decisions.md#d7-historical-records).
See [history fields](database-model.md#history)
for the user references and [transaction rules](database-model.md#transactions)
for how changes and history stay consistent.

## In-app notifications

Only these events generate V1 notifications. The recipient column separates
confirmed delivery from details awaiting review in D8.

| Event | Trigger | Recipient |
| --- | --- | --- |
| `TASK_ASSIGNED` | An unassigned task receives an assignee | New assignee proposed |
| `TASK_REASSIGNED` | An existing assignee is replaced | Previous and new assignees when applicable |
| `PROJECT_MEMBER_ADDED` | A membership period opens, including re-entry | Added member proposed |
| `PROJECT_MEMBER_REMOVED` | A membership period closes | Removed member proposed |

[D8](open-decisions.md#d8-notifications) proposes treating removal of an
assignee as a reassignment with only the previous recipient. Only an
enabled recipient can access their own notifications. Account deactivation
preserves every notification. No email delivery is in scope.

## Implemented domain enums

Each Java enum lives in its module's `domain` package under
`com.enterpriseflow`. Workflow status survives archival and restoration.
Reopening a task returns it to `IN_PROGRESS`, and overdue is calculated.

| Type | Values | Purpose |
| --- | --- | --- |
| `Role` | `ADMIN`, `MANAGER`, `EMPLOYEE` | Global role of a user account |
| `ProjectStatus` | `PLANNED`, `ACTIVE`, `ON_HOLD`, `COMPLETED` | Project workflow stage |
| `ProjectLifecycleAction` | `ARCHIVED`, `RESTORED` | Action recorded in project lifecycle history |
| `TaskStatus` | `TODO`, `IN_PROGRESS`, `BLOCKED`, `DONE` | Task workflow stage |
| `TaskPriority` | `LOW`, `MEDIUM`, `HIGH`, `URGENT` | Task urgency |
| `TaskLifecycleAction` | `ARCHIVED`, `RESTORED` | Action recorded in task lifecycle history |
| `NotificationType` | `TASK_ASSIGNED`, `TASK_REASSIGNED`, `PROJECT_MEMBER_ADDED`, `PROJECT_MEMBER_REMOVED` | Event that triggers an in-app notification |

The enums define labels only. [User persistence](database-model.md#user-persistence)
stores the role name. Transition checks and authorization remain planned.
The [decision register](open-decisions.md) covers open policies.
