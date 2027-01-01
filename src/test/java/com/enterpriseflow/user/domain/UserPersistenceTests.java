package com.enterpriseflow.user.domain;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${USER_TEST_DB_URL:jdbc:h2:mem:user_tests;MODE=PostgreSQL}",
        "spring.datasource.username=${USER_TEST_DB_USERNAME:${random.uuid}}",
        "spring.datasource.password=${USER_TEST_DB_PASSWORD:${random.uuid}}"
})
@Transactional
class UserPersistenceTests {

    private static final String HASH = "$2b$12$" + "a".repeat(53);

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @ParameterizedTest
    @EnumSource(Role.class)
    void persistsAGeneratedUuidNormalizedEmailHashAndNamedRole(Role role) {
        User user = new User("  Alice@EXAMPLE.com ", HASH, role);
        entityManager.persist(user);
        entityManager.flush();
        UUID id = user.getId();
        assertThat(id).isNotNull();
        entityManager.clear();

        User stored = entityManager.find(User.class, id);
        assertThat(stored.getEmail()).isEqualTo("alice@example.com");
        assertThat(stored.getRole()).isEqualTo(role);
        assertThat(stored.isEnabled()).isTrue();
        assertThat(stored.getCreatedAt()).isNotNull().isEqualTo(stored.getUpdatedAt());
        assertThat(jdbc.queryForObject("SELECT role FROM users WHERE id = ?", String.class, id))
                .isEqualTo(role.name());
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, id))
                .isEqualTo(HASH);
    }

    @Test
    void rejectsAnotherAccountWithTheSameNormalizedEmail() {
        entityManager.persist(new User("Alice@example.com", HASH, Role.ADMIN));
        entityManager.flush();
        entityManager.persist(new User("  ALICE@EXAMPLE.COM ", HASH, Role.EMPLOYEE));

        assertThatThrownBy(entityManager::flush).rootCause()
                .isInstanceOfSatisfying(SQLException.class, error -> assertThat(error.getSQLState()).isEqualTo("23505"));
    }

    @Test
    void deactivationUpdatesTheExistingRowAndKeepsTheCreationTime() {
        UUID id = UUID.randomUUID();
        OffsetDateTime original = OffsetDateTime.parse("2020-01-01T01:00:00+01:00");
        jdbc.update("""
                INSERT INTO users (id, email, password_hash, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, "alice@example.com", HASH, "ADMIN", original, original);
        User user = entityManager.find(User.class, id);
        assertThat(user.isEnabled()).isTrue();
        user.deactivate();
        entityManager.flush();
        entityManager.clear();

        User stored = entityManager.find(User.class, id);
        assertThat(stored.isEnabled()).isFalse();
        assertThat(stored.getCreatedAt()).isEqualTo(original.toInstant());
        assertThat(stored.getUpdatedAt()).isAfter(stored.getCreatedAt());
    }

    @ParameterizedTest
    @CsvSource({
            "Alice@EXAMPLE.COM, ADMIN",
            "alice@example.com, UNKNOWN"
    })
    void databaseRejectsUnnormalizedEmailAndUnknownRolesEvenIfTheEntityIsBypassed(String email, String role) {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO users (id, email, password_hash, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), email, HASH, role))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
