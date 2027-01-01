# Domain decision register

[Domain and UML](domain-model.md) · [PostgreSQL model](database-model.md)

Each entry separates approved rules from remaining questions. An open
detail applies only to the choice identified. Proposed column names and
history snapshots are design choices for review.

## D1. Profiles

**Resolved relationship.** Every profile requires one user. ADMIN has zero
or one profile. MANAGER and EMPLOYEE each require exactly one. A profile
cannot exist before its account.

**Open.** Which professional fields are mandatory? The database proposal
currently requires first and last names and permits a missing job title.

## D2. Department supervision

**Resolved manager rules.** Every department requires an enabled MANAGER
at creation and thereafter. A manager can manage several departments.
The employee's single optional department determines their hierarchical
manager. ADMIN replaces outgoing managers before deactivation. Keep
profiles and reassignment history intact.

**Open.** What happens to employees when their department is deactivated?
How should an account role change be coordinated with existing responsibilities?

## D3. Project ownership and authority

**Resolved constraints.** Each project has one immutable department and a
permanent creator. The creator becomes the first owner. Owners must hold
active membership. Transfers require an enabled MANAGER or EMPLOYEE with
a profile and active membership in the project. Transfer precedes owner
departure. EMPLOYEE ownership grants no project editing rights.

**Conflict blocking ADMIN creation.** ADMIN has global creation rights.
The creator must own the project and every owner must be an active member.
Only MANAGER and EMPLOYEE may join. Which rule should change for ADMIN
creation? No exception or alternate owner has been assumed.

**Open.** Who may initiate or approve a transfer, especially when the
current owner is an EMPLOYEE? How is a manager's authorized scope determined?
What must happen before an owner loses account or role eligibility?

## D4. Membership periods

**Resolved lifecycle.** One active period is allowed per project and user.
Leaving closes it and preserves history. Re-entry starts a new period with
a new UUID. Only MANAGER and EMPLOYEE may join. ADMIN manages membership
globally, MANAGER within authorized projects and EMPLOYEE never manages it.

**Open.** Does disabling an account end its memberships? When a member
has assigned tasks, must departure wait, clear assignments or require
reassignment? Include archived tasks in the decision. Their assignment
must survive archival, and assignees must remain active project members.

## D5. Project workflow and archival

**Resolved transitions and restoration.** The [project workflow](domain-model.md#project-workflow)
lists all five ordinary transitions. COMPLETED cannot return to ACTIVE.
Only dedicated restoration returns an archived project to its prior
status. Preserve tasks, memberships and histories. Archived tasks retain
status and assignment. Authorized managers can restore projects and tasks.

**Open.** Which status starts a new project? Who may archive projects
and tasks? What operations remain available on archived records and on
tasks inside an archived project? Is restoration also available to ADMIN?

## D6. Task updates and overdue calculation

**Resolved rules.** The [task model](domain-model.md#tasks) fixes all four
statuses and priorities, employee edit limits, manager scope and the two
mandatory reasons. Reopening DONE to IN_PROGRESS is allowed. Both reasons
are limited to 1,000 characters. Overdue derives from due date and status.

**Open.** Which other transitions are legal? What are the initial status
and priority? Which project date limits apply? Which time zone, cutoff
and statuses determine overdue, and how should missing dates be handled?

## D7. Historical records

**Resolved preservation.** Preserve project and task changes, manager
reassignments and membership periods. Record the parent, actor and time
for user actions. Keep lifecycle events separate from status changes.
Task status and assignment updates each commit with their history.

**Open.** Does creation also generate initial status or ownership entries?
Can an automated change occur without a user actor? Are reasons required
for any changes beyond blocking and reopening? The proposed change rows
assume previous values for status and ownership transitions.

## D8. Notifications

**Resolved scope.** Only the [four in-app events](domain-model.md#in-app-notifications)
generate notifications. Reassignment reaches the previous and new assignees
when applicable. Users can access only their own notifications. Disabled
accounts retain notifications and cannot authenticate or access them.

**Open.** Confirm recipients for first assignment and membership changes.
Does clearing the assignee count as reassignment? How should self-triggered
events be handled? Can a recipient mark a read notification unread again?
