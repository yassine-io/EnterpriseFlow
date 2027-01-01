package com.enterpriseflow.user.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class UserTests {

    private static final String EMAIL = "user@example.com";
    private static final String HASH = "$2b$12$" + "a".repeat(53);

    @Test
    void normalizesEmailWithoutChangingAliasesAndEnablesNewAccounts() {
        User user = new User("  User+Work@EXAMPLE.Com\t", HASH, Role.ADMIN);

        assertThat(user.getEmail()).isEqualTo("user+work@example.com");
        assertThat(User.normalizeEmail(user.getEmail())).isEqualTo(user.getEmail());
        assertThat(user.getRole()).isEqualTo(Role.ADMIN);
        assertThat(user.isEnabled()).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "no-at-sign", "@example.com", "user@", "a@@example.com", "a b@example.com"})
    void rejectsMissingOrMalformedEmail(String email) {
        assertThatIllegalArgumentException().isThrownBy(() -> new User(email, HASH, Role.ADMIN));
    }

    @Test
    void measuresTheEmailLimitAfterNormalization() {
        String email = "a".repeat(60) + "@" + ("b".repeat(62) + ".").repeat(3) + "email";
        assertThat(email).hasSize(255);
        assertThat(new User(" " + email + " ", HASH, Role.ADMIN).getEmail()).isEqualTo(email);
        assertThatIllegalArgumentException().isThrownBy(() -> new User("a" + email, HASH, Role.ADMIN));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "plaintext", "$2b$12$", "$2b$12$has spaces"})
    void rejectsMissingOrUnencodedPasswordHashes(String invalidHash) {
        assertThatIllegalArgumentException().isThrownBy(() -> new User(EMAIL, invalidHash, Role.ADMIN));
    }

    @Test
    void rejectsOversizedHashesWithoutEchoingThem() {
        String oversized = "$2b$12$" + "a".repeat(249);
        assertThatIllegalArgumentException().isThrownBy(() -> new User(EMAIL, oversized, Role.ADMIN))
                .withMessageNotContaining(oversized);
    }

    @Test
    void requiresAGlobalRole() {
        assertThatNullPointerException().isThrownBy(() -> new User(EMAIL, HASH, null));
    }

    @Test
    void deactivationIsIdempotentAndPreservesIdentity() {
        User user = new User(EMAIL, HASH, Role.MANAGER);
        user.deactivate();
        user.deactivate();

        assertThat(user.isEnabled()).isFalse();
        assertThat(user.getEmail()).isEqualTo(EMAIL);
        assertThat(user.getRole()).isEqualTo(Role.MANAGER);
        assertThat(user.toString()).doesNotContain(HASH);
    }
}
