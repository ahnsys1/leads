package com.leads.platform.auth.domain;

import java.util.List;
import java.util.Map;

public interface PermissionRepository {
    boolean hasModulePermission(String username, String moduleCode, String permissionColumn);

    boolean canAccessLead(String leadId, String username, String visibilitySql);

    boolean canAccessOpportunity(String opportunityId, String username, String visibilitySql);

    List<Map<String, Object>> findUserModulesWithPermissions(String username);

    List<String> findUserRoles(String username);
}
