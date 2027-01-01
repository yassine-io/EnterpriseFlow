package com.enterpriseflow;

import com.enterpriseflow.notification.domain.NotificationType;
import com.enterpriseflow.project.domain.ProjectLifecycleAction;
import com.enterpriseflow.project.domain.ProjectStatus;
import com.enterpriseflow.task.domain.TaskLifecycleAction;
import com.enterpriseflow.task.domain.TaskPriority;
import com.enterpriseflow.task.domain.TaskStatus;
import com.enterpriseflow.user.domain.Role;
import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class DomainEnumTests {

    @Test
    void rolesMatchGlobalAccountRoles() {
        assertValues(Role.values(), Role::valueOf, "ADMIN", "MANAGER", "EMPLOYEE");
    }

    @Test
    void projectStatusesExcludeArchival() {
        assertValues(ProjectStatus.values(), ProjectStatus::valueOf,
                "PLANNED", "ACTIVE", "ON_HOLD", "COMPLETED");
        assertThatIllegalArgumentException().isThrownBy(() -> ProjectStatus.valueOf("ARCHIVED"));
    }

    @Test
    void taskStatusesExcludeDerivedConditionsAndActions() {
        assertValues(TaskStatus.values(), TaskStatus::valueOf,
                "TODO", "IN_PROGRESS", "BLOCKED", "DONE");
        assertThatIllegalArgumentException().isThrownBy(() -> TaskStatus.valueOf("OVERDUE"));
        assertThatIllegalArgumentException().isThrownBy(() -> TaskStatus.valueOf("REOPENED"));
        assertThatIllegalArgumentException().isThrownBy(() -> TaskStatus.valueOf("ARCHIVED"));
    }

    @Test
    void taskPrioritiesMatchTheFourUrgencyLevels() {
        assertValues(TaskPriority.values(), TaskPriority::valueOf, "LOW", "MEDIUM", "HIGH", "URGENT");
    }

    @Test
    void notificationTypesCoverOnlyAssignmentAndMembershipEvents() {
        assertValues(NotificationType.values(), NotificationType::valueOf,
                "TASK_ASSIGNED", "TASK_REASSIGNED", "PROJECT_MEMBER_ADDED", "PROJECT_MEMBER_REMOVED");
    }

    @Test
    void taskLifecycleActionsRecordArchivalAndRestoration() {
        assertValues(TaskLifecycleAction.values(), TaskLifecycleAction::valueOf, "ARCHIVED", "RESTORED");
    }

    @Test
    void projectLifecycleActionsRecordArchivalAndRestoration() {
        assertValues(ProjectLifecycleAction.values(), ProjectLifecycleAction::valueOf, "ARCHIVED", "RESTORED");
    }

    private static <E extends Enum<E>> void assertValues(E[] values, Function<String, E> valueOf,
                                                        String... expectedNames) {
        assertThat(values).extracting(Enum::name).containsExactly(expectedNames);
        for (E value : values) {
            assertThat(valueOf.apply(value.name())).isSameAs(value);
        }
    }
}
