package com.leads.platform.auth.domain;

import com.leads.platform.common.ApiException;

import java.util.UUID;

public class AppModule {
    private final UUID id;
    private final String code;
    private final String name;
    private final String description;
    private final String category;
    private final String icon;
    private final String route;
    private final String entityName;
    private final int sortOrder;
    private final boolean active;
    private final boolean systemModule;

    public AppModule(UUID id, String code, String name, String description, String category,
                     String icon, String route, String entityName, int sortOrder,
                     boolean active, boolean systemModule) {
        this.id = id;
        this.code = normalizeCode(code);
        this.name = requireText(name, "name");
        this.description = description != null ? description.trim() : null;
        this.category = category != null && !category.isBlank() ? category : "CUSTOM";
        this.icon = icon != null && !icon.isBlank() ? icon : "layers";
        this.route = route != null && !route.isBlank() ? route : "/data/" + this.code;
        this.entityName = entityName != null && !entityName.isBlank() ? entityName.trim() : null;
        this.sortOrder = sortOrder;
        this.active = active;
        this.systemModule = systemModule;
    }

    public static AppModule createCustom(String code, String name, String description, String category,
                                         String icon, String route, String entityName, int sortOrder) {
        return new AppModule(null, code, name, description, category, icon, route, entityName, sortOrder, true, false);
    }

    public void ensureCanDelete() {
        if (this.systemModule) {
            throw ApiException.badRequest("Systémový modul nelze smazat.");
        }
    }

    public static String normalizeCode(String raw) {
        return requireText(raw, "code").toLowerCase().replaceAll("[^a-z0-9_]", "_");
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
    public String getCategory() { return category; }
    public String getIcon() { return icon; }
    public String getRoute() { return route; }
    public String getEntityName() { return entityName; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }
    public boolean isSystemModule() { return systemModule; }
}
