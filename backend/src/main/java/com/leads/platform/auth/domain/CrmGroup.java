package com.leads.platform.auth.domain;

import com.leads.platform.common.ApiException;

import java.time.Instant;
import java.util.UUID;

public class CrmGroup {
    private final UUID id;
    private String name;
    private String description;
    private final Instant createdAt;
    private final Instant updatedAt;

    public CrmGroup(UUID id, String name, String description, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.name = requireText(name, "name");
        this.description = description != null ? description.trim() : null;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static CrmGroup create(String name, String description) {
        return new CrmGroup(null, name, description, null, null);
    }

    public void update(String name, String description) {
        this.name = requireText(name, "name");
        this.description = description != null ? description.trim() : null;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isBlank()) {
            throw ApiException.badRequest("Pole '" + field + "' je povinné.");
        }
        return value.trim();
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
