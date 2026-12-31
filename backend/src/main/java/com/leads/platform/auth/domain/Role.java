package com.leads.platform.auth.domain;

import com.leads.platform.common.ApiException;

import java.time.Instant;
import java.util.UUID;

public class Role {
    private final UUID id;
    private final String code;
    private String name;
    private String description;
    private final boolean systemRole;
    private final Instant createdAt;

    public Role(UUID id, String code, String name, String description, boolean systemRole, Instant createdAt) {
        this.id = id;
        this.code = normalizeCode(code);
        this.name = requireText(name, "name");
        this.description = description != null ? description.trim() : null;
        this.systemRole = systemRole;
        this.createdAt = createdAt;
    }

    public static Role createCustom(String code, String name, String description) {
        return new Role(null, code, name, description, false, null);
    }

    public void update(String name, String description) {
        this.name = requireText(name, "name");
        this.description = description != null ? description.trim() : null;
    }

    public void ensureCanDelete() {
        if (this.systemRole) {
            throw ApiException.badRequest("Systémovou roli nelze smazat.");
        }
    }

    public static String normalizeCode(String raw) {
        String value = requireText(raw, "code");
        return value.toUpperCase().replaceAll("[^A-Z0-9_]", "_");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isBlank()) {
            throw ApiException.badRequest("Pole '" + field + "' je povinné.");
        }
        return value.trim();
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public boolean isSystemRole() { return systemRole; }
    public Instant getCreatedAt() { return createdAt; }
}
