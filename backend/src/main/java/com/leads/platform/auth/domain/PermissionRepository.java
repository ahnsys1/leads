package com.leads.platform.auth.domain;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface PermissionRepository {
    boolean hasModulePermission(String username, String moduleCode, String permissionColumn);

    boolean canAccessLead(String leadId, String username);

    boolean canAccessOpportunity(String opportunityId, String username);

    boolean canAccessDiscussion(UUID leadId, UUID opportunityId, String username);

    List<String> findDiscussionViewers(UUID leadId, UUID opportunityId);

    String leadVisibilitySql(String tableAlias);

    String opportunityVisibilitySql(String tableAlias);

    List<Map<String, Object>> findUserModulesWithPermissions(String username);

    List<String> findUserRoles(String username);
}
