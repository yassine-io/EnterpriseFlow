# EnterpriseFlow domain model

[Issue #3](https://github.com/yassine-io/EnterpriseFlow/issues/3) · Phase 1 · Design for maintainer review

This design covers the V1 modular monolith. It describes the intended domain.
The application currently has no business entities or business migrations.

Review this document alongside the [PostgreSQL model](database-model.md)
and the [decision report](open-decisions.md). The diagrams show a proposed
mapping where the business rules leave room for a choice. The three views
show different parts of the same model.

## Confirmed business rules

| Area | Rule |
| --- | --- |
| Identity | Each user has exactly one global role, either `ADMIN`, `MANAGER` or `EMPLOYEE`. |
| Management | Each department has exactly one primary manager. A manager may manage several departments. |
| Employment | An employee may belong to zero or one department. |
| Membership | Project membership carries no project-specific role. |
| Assignment | A task may be unassigned or have one assignee. |
| Notifications | V1 delivers notifications in the application only. |
| Exclusions | V1 excludes comments and attachments. |

## UML class diagram

Read a multiplicity next to a class as the number of instances of that class
per instance at the opposite end. Attributes show selected business data.
The database model lists keys and timestamps.

### Accounts, departments and notifications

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
        String description
    }
    class Notification {
        UUID id
        String type
        String title
        String message
        Instant readAt
    }
    User ..> Role : uses
    User "1" -- "0..1" EmployeeProfile : has
    User "1" -- "0..*" Department : manages
    Department "0..1" -- "0..*" EmployeeProfile : groups
    User "1" -- "0..*" Notification : receives
```

The proposed profile links professional details to a single account. Which
accounts require a profile is open (D1). Managing a department and belonging
to one are independent relationships. A manager can manage two departments
without creating two profiles. The model does not assume a separate reporting
line for each employee (D2).

The notification module records the recipient and read state. The dashboard
can query persisted data according to the caller's permissions. It needs no
separate domain entity for this scope.

### Projects, membership and tasks

```mermaid
classDiagram
    direction TB
    class User
    class Project {
        UUID id
        String name
        ProjectStatus status
        LocalDate startDate
        LocalDate endDate
    }
    class ProjectMember {
        UUID id
        Instant joinedAt
        Instant leftAt
    }
    class Task {
        UUID id
        String title
        TaskStatus status
        TaskPriority priority
        LocalDate dueDate
        String blockingReason
    }
    User "1" -- "0..*" Project : owns
    Project "1" -- "0..*" ProjectMember : includes
    User "1" -- "0..*" ProjectMember : participates through
    Project "1" -- "0..*" Task : contains
    User "1" -- "0..*" Task : creates
    User "0..1" -- "0..*" Task : assignee
```

The project module manages owners and members. The proposed
`ProjectMember` represents one period of participation in one project.
Ownership identifies responsibility for the project. Whether the owner also
needs an explicit membership is open (D3).

The task module distinguishes the creator from the current assignee.
Assignment requires active membership in the task's own project. A user
who belongs only to project A cannot be assigned a task in project B.
The outcome when an assigned member leaves is open (D4).

### Project and task history

```mermaid
classDiagram
    direction LR
    class Project
    class Task
    class ProjectStatusHistory {
        ProjectStatus previousStatus
        ProjectStatus newStatus
    }
    class ProjectLifecycleHistory {
        LifecycleAction action
    }
    class ProjectOwnershipHistory {
        UUID previousOwnerUserId
        UUID newOwnerUserId
    }
    class TaskStatusHistory {
        TaskStatus previousStatus
        TaskStatus newStatus
    }
    class TaskLifecycleHistory {
        LifecycleAction action
    }
    class TaskAssignmentHistory {
        UUID previousAssigneeUserId
        UUID newAssigneeUserId
    }
    Project "1" -- "0..*" ProjectStatusHistory : status changes
    Project "1" -- "0..*" ProjectLifecycleHistory : archives and restores
    Project "1" -- "0..*" ProjectOwnershipHistory : owner changes
    Task "1" -- "0..*" TaskStatusHistory : status changes
    Task "1" -- "0..*" TaskLifecycleHistory : archives and restores
    Task "1" -- "0..*" TaskAssignmentHistory : assignee changes
```

Each history entry belongs to one project or task. The proposal records
when the change happened and who made it. The actor can differ from either
user affected by a transfer. The [history mappings](database-model.md#history)
describe these additional user references. D5 and D7 cover lifecycle semantics
and the first entry in each history.

## Review criteria

1. Trace each confirmed rule to a relationship or a constraint. Check that
   the model allows an employee without a department and a task without an assignee.
2. Check that transferring ownership, reassigning a task and leaving a project
   can preserve earlier events without granting new permissions.
3. Review the proposed database constraints and the service checks that cross
   table boundaries. Resolve or explicitly defer each [open decision](open-decisions.md)
   before implementing the affected feature.
4. Keep Java enums, entities, migrations and API behavior in subsequent issues
   after maintainer approval and merge.
