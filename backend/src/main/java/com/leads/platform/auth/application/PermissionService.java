package com.leads.platform.auth.application;

import com.leads.platform.auth.domain.PermissionRepository;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PermissionService {
    public enum Action {
        LIST, READ, CREATE, UPDATE, DELETE
    }

    private final PermissionRepository permissions;

    public PermissionService(PermissionRepository permissions) {
        this.permissions = permissions;
    }

    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    public boolean hasPermission(String moduleCode, Action action) {
        if (isAdmin()) return true;
        String username = AuditLogService.currentUsername();
        if ("system".equals(username) || moduleCode == null || moduleCode.isBlank()) {
            return false;
        }
        String col = switch (action) {
            case LIST -> "p.can_list";
            case READ -> "p.can_read";
            case CREATE -> "p.can_create";
            case UPDATE -> "p.can_update";
            case DELETE -> "p.can_delete";
        };
        return permissions.hasModulePermission(username, moduleCode, col);
    }

    public void require(String moduleCode, Action action) {
        if (!hasPermission(moduleCode, action)) {
            throw ApiException.forbidden(
                    "Nemáte oprávnění '" + action.name() + "' pro modul '" + moduleCode + "'."
            );
        }
    }

    public boolean canSeeAllLeads() {
        return isAdmin() || "system".equals(AuditLogService.currentUsername());
    }

    /**
     * SQL predicate restricting lead rows to those owned by the current user
     * or assigned to a group the current user belongs to.
     * Binds 2 positional parameters: (username, username).
     */
    public String leadVisibilitySql(String tableAlias) {
        return "(" + tableAlias + ".owner_username = ? OR EXISTS (" +
                "  SELECT 1 FROM lead_groups lg " +
                "  JOIN group_members gm ON gm.group_id = lg.group_id " +
                "  JOIN app_users u ON u.id = gm.user_id " +
                "  WHERE lg.lead_id = " + tableAlias + ".id " +
                "    AND u.username = ? AND u.active = TRUE" +
                "))";
    }

    public boolean canAccessLead(String leadId) {
        if (canSeeAllLeads()) return true;
        String username = AuditLogService.currentUsername();
        return permissions.canAccessLead(leadId, username, leadVisibilitySql("l"));
    }

    public void requireLeadAccess(String leadId) {
        if (!canAccessLead(leadId)) {
            throw ApiException.forbidden(
                    "Nemáte přístup k tomuto leadu (nejste vlastníkem ani členem přiřazené skupiny)."
            );
        }
    }

    public boolean canSeeAllOpportunities() {
        return isAdmin() || "system".equals(AuditLogService.currentUsername());
    }

    /**
     * SQL predicate restricting opportunity rows to:
     * - stage_code = 'NEW' (visible to all groups)
     * - owned by current user
     * - assigned directly to a group the current user belongs to (opportunity_groups)
     * - inherited from source lead's groups (lead_groups)
     * Binds 3 positional parameters: (username, username, username).
     */
    public String opportunityVisibilitySql(String tableAlias) {
        return "(" +
                "UPPER(COALESCE(" + tableAlias + ".stage_code, '')) = 'NEW' " +
                "OR " + tableAlias + ".owner_username = ? " +
                "OR EXISTS (" +
                "  SELECT 1 FROM opportunity_groups og " +
                "  JOIN group_members gm ON gm.group_id = og.group_id " +
                "  JOIN app_users u ON u.id = gm.user_id " +
                "  WHERE og.opportunity_id = " + tableAlias + ".id " +
                "    AND u.username = ? AND u.active = TRUE" +
                ") " +
                "OR (" + tableAlias + ".source_lead_id IS NOT NULL AND EXISTS (" +
                "  SELECT 1 FROM lead_groups lg " +
                "  JOIN group_members gm ON gm.group_id = lg.group_id " +
                "  JOIN app_users u ON u.id = gm.user_id " +
                "  WHERE lg.lead_id = " + tableAlias + ".source_lead_id " +
                "    AND u.username = ? AND u.active = TRUE" +
                "))" +
                ")";
    }

    public boolean canAccessOpportunity(String opportunityId) {
        if (canSeeAllOpportunities()) return true;
        String username = AuditLogService.currentUsername();
        return permissions.canAccessOpportunity(opportunityId, username, opportunityVisibilitySql("o"));
    }

    public void requireOpportunityAccess(String opportunityId) {
        if (!canAccessOpportunity(opportunityId)) {
            throw ApiException.forbidden(
                    "Nemáte přístup k této příležitosti (není ve stavu NEW ani nepatří do vaší skupiny)."
            );
        }
    }

    public List<Map<String, Object>> getUserModulesWithPermissions(String username) {
        return permissions.findUserModulesWithPermissions(username);
    }

    public Map<String, Map<String, Boolean>> getPermissionMap(String username) {
        Map<String, Map<String, Boolean>> map = new LinkedHashMap<>();
        for (Map<String, Object> row : getUserModulesWithPermissions(username)) {
            String code = String.valueOf(row.get("code"));
            Map<String, Boolean> perms = new LinkedHashMap<>();
            perms.put("list", Boolean.TRUE.equals(row.get("canList")));
            perms.put("read", Boolean.TRUE.equals(row.get("canRead")));
            perms.put("create", Boolean.TRUE.equals(row.get("canCreate")));
            perms.put("update", Boolean.TRUE.equals(row.get("canUpdate")));
            perms.put("delete", Boolean.TRUE.equals(row.get("canDelete")));
            map.put(code, perms);
        }
        return map;
    }

    public List<String> getUserRoles(String username) {
        return permissions.findUserRoles(username);
    }
}
