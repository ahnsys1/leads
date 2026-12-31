package com.leads.platform.auth.domain;

public record RoleModulePermission(
        String moduleId,
        String moduleCode,
        String moduleName,
        String category,
        boolean canList,
        boolean canRead,
        boolean canCreate,
        boolean canUpdate,
        boolean canDelete
) {
    public boolean hasAnyPermission() {
        return canList || canRead || canCreate || canUpdate || canDelete;
    }
}
