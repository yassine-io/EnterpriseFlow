# Domain decision register

[Domain and UML](domain-model.md) · [PostgreSQL model](database-model.md)

**Approved** identifies requirements already confirmed by the maintainer.
**Technical default** identifies a selected implementation choice.
**Business proposal** requires maintainer approval before implementation.
Unless marked as approved, recommendations below confer no permissions.

The first policy decision is [ADMIN project creation](#d3-project-ownership-and-authority).
The proposed exception changes who owns a project at creation.

## D1. Profiles

**Approved.** Every profile requires one user. ADMIN has zero
or one profile. MANAGER and EMPLOYEE each require exactly one. A profile
cannot exist before its account.

**Technical default.** A unique user reference prevents duplicate profiles
but cannot require a profile for a given role. Create or validate the profile
in the same transaction as account creation or a role change. Roll back
both writes if the required profile is missing.

**Business proposal.** Require first and last names and allow an absent
job title. This gives profiles a display name but would reject single-name
profiles. Confirm the name requirement before enforcing nullability.

## D2. Department supervision

**Approved.** Every department requires an enabled MANAGER
at creation and thereafter. A manager can manage several departments.
The employee's single optional department determines their hierarchical
manager. ADMIN replaces outgoing managers before deactivation. Keep
profiles and reassignment history intact.

**Technical default.** Read the manager through the department. To retain
each replacement without rewriting profiles, use a manager history row in
the same transaction. The specific `DepartmentManagerHistory` entity awaits
design confirmation in D7.

**Business proposals.** Deactivating a department could leave employees
reporting through an inactive department. First move them or clear their
optional department link. Block deactivation while projects remain
unarchived. Retain the
department and its manager reference for history. Because a project's
department is immutable, an unfinished project would delay deactivation.
For role changes, require replacement managers and resolution of any
incompatible ownership or membership before changing the role. This
prevents a demotion from silently moving work.

## D3. Project ownership and authority

**Approved.** Each project has one immutable department and a
permanent creator. The creator becomes the first owner. Owners must hold
active membership. Transfers require an enabled MANAGER or EMPLOYEE with
a profile and active membership in the project. Transfer precedes owner
departure. EMPLOYEE ownership grants no project editing rights.

**Conflict blocking ADMIN creation.** ADMIN has global creation rights.
The creator must own the project and every owner must be an active member.
Only MANAGER and EMPLOYEE may join. No valid ADMIN creation transaction
exists under all four rules.

**Business proposal requiring explicit confirmation.** Make one exception
to creator-as-owner for ADMIN creation. Keep ADMIN as the immutable
creator. Make the selected department's primary manager the initial
operational owner and add that manager as an active member in the same
transaction. ADMIN receives no membership. This preserves accountability
and membership eligibility. A subsequent department manager replacement
does not itself transfer an existing project.

| Creator | Permanent creator | Initial owner and first member | Decision |
| --- | --- | --- | --- |
| Authorized MANAGER | Acting manager | Acting manager | Approved |
| ADMIN | Acting administrator | Department's primary manager | Proposed only |
| EMPLOYEE | No project | No membership | Creation prohibited |

**Technical default.** Guard creation against concurrent manager replacement.
Read the selected department and verify the proposed owner is enabled,
eligible and has a profile inside the creation transaction. If validation
fails, persist neither project nor membership. Never fall back to ADMIN
ownership.

**Business proposals.** To define authorization without adding project
roles, limit MANAGER scope to departments they currently manage. Allow
ADMIN globally and the department's authorized MANAGER to perform transfers
directly. An EMPLOYEE owner would need an authorized actor to transfer
ownership before leaving. Require transfer before an owner loses eligibility
through deactivation or a role change. This retains a responsible owner
and can postpone account changes.

## D4. Membership periods

**Approved.** One active period is allowed per project and user.
Leaving closes it and preserves history. Re-entry starts a new period with
a new UUID. Only MANAGER and EMPLOYEE may join. ADMIN manages membership
globally, MANAGER within authorized projects and EMPLOYEE never manages it.

**Technical default.** Use a partial unique index for open periods and
serialize membership closure with ownership and assignment changes.
A duplicate join fails even if two requests race.

**Business proposals.** Closing a period could invalidate an assignment.
Require explicit transfer of ownership and reassignment or unassignment
of outstanding tasks before departure. Restore archived tasks first if
their assignment must change. This keeps archived assignments intact
but can delay departure until the parent project is restored.

Applying that same restriction to account deactivation could delay access
revocation. After required manager replacement and any ownership transfer,
disable access without automatically closing membership periods. Block new
assignments to disabled users. Existing assignments would remain visible
to authorized managers, and only an explicit departure would generate a
removal event. Confirm that reactivation should retain these memberships.

## D5. Project workflow and archival

**Approved.** The [project workflow](domain-model.md#project-workflow)
lists all five ordinary transitions. COMPLETED cannot return to ACTIVE.
Only dedicated restoration returns an archived project to its prior
status. Preserve tasks, memberships and histories. Archived tasks retain
status and assignment. Authorized managers can restore projects and tasks.

**Technical default.** A separate `archived_at` retains the workflow
status across archive and restore. Record the previous and new values
of that timestamp so repeated archive cycles can be reconstructed.

**Business proposals.** Start projects in PLANNED to distinguish preparation
from work in progress. Allow ADMIN globally and authorized managers to
archive and restore projects and tasks. This would extend the confirmed
manager restoration right to ADMIN. Permit reads within existing scope
and block changes except restoration while archived. Apply this restriction
to tasks inside an archived project without changing their own archive
flags. The project must then be restored before any contained task changes.

## D6. Task updates and overdue calculation

**Approved.** The [task model](domain-model.md#tasks) fixes all four
statuses and priorities, employee edit limits, manager scope and the two
mandatory reasons. Reopening DONE to IN_PROGRESS is allowed. Both reasons
are limited to 1,000 characters. Overdue derives from due date and status.

**Technical default.** Use a clock supplied to the calculation and a
calendar date for comparison. This makes midnight boundaries testable
without a stored overdue flag. Keep each required reason on its status
history row, so reopening cannot overwrite a blocking explanation.

**Business proposals.** Default new tasks to TODO and MEDIUM. Permit
TODO → IN_PROGRESS or BLOCKED, IN_PROGRESS → BLOCKED or DONE, and
BLOCKED → IN_PROGRESS, alongside the approved DONE → IN_PROGRESS.
This would require starting or resuming work before completion.
If a due date is supplied, require it within the inclusive project dates
with no upper limit when the project has no end date. These bounds would
also need checking when project dates change.

For a consistent daily cutoff, propose UTC and consider a task overdue
when it has a due date earlier than today's UTC date and its status is
not DONE. Undated tasks and tasks due today would be excluded. Reopening
a past-due task would make it overdue again. Confirm the calendar and
cutoff before using this calculation in reports.

## D7. Historical records

**Approved.** Preserve project and task changes, manager
reassignments and membership periods. Record the parent, actor and time
for user actions. Keep lifecycle events separate from status changes.
Task status and assignment updates each commit with their history.

**Technical default.** Record changes as append-only rows, each with a
parent, user actor, timestamp and before/after values. Derive the initial
owner or status from the first change's previous value, or the current
value if unchanged. This avoids synthetic creation transitions and keeps
the original creator distinct from the initial owner. A first task assignment
still records the change from no assignee to a user.

**Design confirmation.** Use `DepartmentManagerHistory` for replacements.
This adds one table with references to the department, actor and both
managers. Recording reassignment history is already required.

**Business proposals.** Limit V1 changes to identifiable user actors and
require no further reasons beyond blocking and reopening. Automated
changes would need a separate actor policy. Confirm whether audits also
require explicit creation entries before finalizing history nullability.

## D8. Notifications

**Approved.** Only the [four in-app events](domain-model.md#in-app-notifications)
generate notifications. Reassignment reaches the previous and new assignees
when applicable. Users can access only their own notifications. Disabled
accounts retain notifications and cannot authenticate or access them.

**Technical default.** Insert one in-app row per distinct recipient in
the business transaction. A rolled-back membership or assignment change
cannot leave a notification behind. Use nullable `read_at` for read state.

**Business proposals.** Notify the new assignee on first assignment and
the affected member on each join or departure. Treat clearing an assignment
as TASK_REASSIGNED to the previous assignee only. Include the actor when
they are a recipient, so joining one's own project also generates a notice.
This covers removals without adding a fifth event. Allow recipients to
mark their own notifications unread by clearing `read_at`, which loses
the previous read timestamp.
