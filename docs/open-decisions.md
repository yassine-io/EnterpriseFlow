# Domain decisions awaiting review

[Domain and UML](domain-model.md) · [PostgreSQL model](database-model.md)

The [confirmed rules](domain-model.md#confirmed-business-rules) are the
baseline. The questions below identify choices that affect implementation.
The example mappings keep these choices visible for review. Approval of a
diagram alone should leave unanswered questions open.

## Before implementing enums

The only confirmed value set is `Role` with `ADMIN`, `MANAGER` and
`EMPLOYEE`. Confirm each remaining set before implementing that enum.

| Type | Candidate values | Decision |
| --- | --- | --- |
| ProjectStatus | `PLANNED`, `ACTIVE`, `ON_HOLD`, `COMPLETED` | D5 also considers `ARCHIVED`. |
| TaskStatus | `TODO`, `IN_PROGRESS`, `BLOCKED`, `DONE` | D6 covers transitions and reasons. |
| TaskPriority | `LOW`, `MEDIUM`, `HIGH`, `URGENT` | D6 covers defaults. |
| LifecycleAction | `ARCHIVE`, `RESTORE` | D5 covers project and task semantics. |
| Notification type | No agreed event list | D8 covers delivery triggers. |

## Accounts and departments

### D1. Who needs a profile?

Can an employee exist before an account is created? Must every `EMPLOYEE`
have a profile, and may managers or administrators have one? Which
professional fields are mandatory? The proposed unique, required profile
reference to a user would rule out profiles created before accounts.
Resolve this before choosing the profile key and creation workflow.

### D2. How should manager reassignment and deactivation work?

Each department needs a primary manager. Must that user be enabled and hold
the `MANAGER` role? Must a replacement be supplied when the manager is
deactivated or changes role? What happens to employees when a department
is deactivated? Is there an independent direct supervisor, or does the
department manager cover that responsibility? The model leaves a separate
supervisor relationship out pending confirmation.

## Projects and membership

### D3. Who can own and manage a project?

Which users can own a project, who can transfer it, and must the owner
also be an active member? Which projects may a manager administer beyond
those they own? Decide how to handle an owner losing eligibility. These
answers determine authorization and transfer checks. No project role or
department-to-project relationship has been assumed.

### D4. What happens when membership ends?

Can a former member rejoin? Does account deactivation end a membership?
When tasks remain assigned, should removal be refused, clear assignments
or require reassignment? The proposed period model preserves earlier
memberships. The departure rule determines which changes and history
entries must occur together.

## Workflows and history

### D5. How do archival and restoration affect workflow?

Should `ARCHIVED` be a project status, or should archival preserve the
underlying status separately as shown in the model? Which project statuses
and transitions are allowed? Who may archive and restore a project or task?
Which operations remain available while archived, and what happens to a
project's tasks on archive and restore? Resolve this before defining status
constraints or writing lifecycle history.

### D6. Which task updates are permitted?

Confirm status and priority values, initial values, transition rules and
the fields an employee may edit. When is a blocking reason required, and
what should remain visible after unblocking? Which dates are valid relative
to the project? Which time zone, cutoff and task states determine whether
a task is overdue? The model leaves overdue as a calculation.

### D7. What does a history entry capture?

Should creation record an initial status, owner or assignment? Can an
automated action have no user actor? Which changes require a reason?
These answers determine whether the previous value and actor can be null
and which records must be written with each change.

## Notifications

### D8. What generates an in-app notification?

Which events notify which recipients? Should a user receive notifications
for their own actions? Can a read notification be marked unread again?
Settle the trigger list and read behavior before defining notification types
and service tests.
