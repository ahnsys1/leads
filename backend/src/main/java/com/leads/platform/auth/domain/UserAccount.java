package com.leads.platform.auth.domain;

import com.leads.platform.common.ApiException;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class UserAccount {
    public static final int MIN_PASSWORD_LENGTH = 6;

    private final UUID id;
    private final String username;
    private String email;
    private String fullName;
    private String passwordHash;
    private boolean active;
    private final Instant createdAt;
    private Instant updatedAt;
    private List<String> roles;

    public UserAccount(UUID id, String username, String email, String fullName,
                       String passwordHash, boolean active, Instant createdAt,
                       Instant updatedAt, List<String> roles) {
        this.id = id;
        this.username = normalizeUsername(username);
        this.email = requireText(email, "email");
        this.fullName = requireText(fullName, "fullName");
        this.passwordHash = passwordHash;
        this.active = active;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.roles = roles != null ? List.copyOf(roles) : List.of();
    }

    public static UserAccount create(String username, String email, String fullName,
                                     String passwordHash, boolean active, List<String> roles) {
        return new UserAccount(null, username, email, fullName, passwordHash, active, null, null, roles);
    }

    public static void validateRawPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.trim().length() < MIN_PASSWORD_LENGTH) {
            throw ApiException.badRequest("Heslo musí mít alespoň " + MIN_PASSWORD_LENGTH + " znaků.");
        }
    }

    public void updateProfile(String email, String fullName, boolean targetActive, String actorUsername) {
        if (!targetActive && this.username.equalsIgnoreCase(actorUsername)) {
            throw ApiException.badRequest("Nemůžete deaktivovat svůj vlastní přihlášený účet.");
        }
        this.email = requireText(email, "email");
        this.fullName = requireText(fullName, "fullName");
        this.active = targetActive;
    }

    public void changePasswordHash(String newPasswordHash) {
        if (newPasswordHash == null || newPasswordHash.isBlank()) {
            throw ApiException.badRequest("Hash hesla nesmí být prázdný.");
        }
        this.passwordHash = newPasswordHash;
    }

    public void assignRoles(List<String> roleCodes) {
        if (roleCodes == null) {
            this.roles = List.of();
            return;
        }
        this.roles = roleCodes.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    public void ensureCanLogin() {
        if (!this.active) {
            throw ApiException.forbidden("Uživatelský účet je deaktivován.");
        }
    }

    public void ensureCanDelete(String actorUsername) {
        if (this.username.equalsIgnoreCase(actorUsername)) {
            throw ApiException.badRequest("Nemůžete smazat svůj vlastní přihlášený účet.");
        }
    }

    public static String normalizeUsername(String raw) {
        return requireText(raw, "username").toLowerCase();
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isBlank()) {
            throw ApiException.badRequest("Pole '" + field + "' je povinné.");
        }
        return value.trim();
    }

    public UUID getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getPasswordHash() { return passwordHash; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<String> getRoles() { return Collections.unmodifiableList(roles); }
}
