package com.enterpriseflow.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

@Entity
@Table(name = "users")
public class User {

    private static final int EMAIL_LIMIT = 255;
    private static final int HASH_LIMIT = 255;
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern ENCODED_HASH = Pattern.compile("\\$[A-Za-z0-9-]+(?:\\$[^$\\s]+){2,}");

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Email
    @Column(nullable = false, unique = true, length = EMAIL_LIMIT)
    private String email;

    @Column(name = "password_hash", nullable = false, length = HASH_LIMIT)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Role role;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected User() {
        // Required by JPA for field-based hydration.
    }

    /** The caller supplies an already encoded hash, for example a bcrypt or Argon2 hash. */
    public User(String email, String passwordHash, Role role) {
        this.email = normalizeEmail(email);
        if (passwordHash == null || passwordHash.length() > HASH_LIMIT
                || !ENCODED_HASH.matcher(passwordHash).matches()) {
            throw new IllegalArgumentException("An encoded password hash is required");
        }
        this.passwordHash = passwordHash;
        this.role = Objects.requireNonNull(role, "Role is required");
    }

    public static String normalizeEmail(String email) {
        if (email == null) {
            throw new IllegalArgumentException("Email is required");
        }
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > EMAIL_LIMIT || !EMAIL.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid email address");
        }
        return normalized;
    }

    public void deactivate() {
        enabled = false;
    }

    @PrePersist
    private void initializeTimestamps() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    private void updateTimestamp() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
