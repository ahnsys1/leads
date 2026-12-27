package com.leads.platform.auth;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.jdbc.core.JdbcTemplate;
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

    private final JdbcTemplate jdbc;

    public PermissionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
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
        Boolean allowed = jdbc.queryForObject(
                "SELECT EXISTS (" +
                        "  SELECT 1 FROM app_users u " +
                        "  JOIN app_user_roles ur ON ur.user_id = u.id " +
                        "  JOIN app_role_module_permissions p ON p.role_id = ur.role_id " +
                        "  JOIN app_modules m ON m.id = p.module_id " +
                        "  WHERE u.username = ? AND u.active = TRUE AND m.active = TRUE " +
                        "    AND m.code = ? AND " + col + " = TRUE" +
                        ")",
                Boolean.class, username, moduleCode
        );
        return Boolean.TRUE.equals(allowed);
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
        Boolean allowed = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM leads l WHERE l.id = ?::uuid AND " + leadVisibilitySql("l") + ")",
                Boolean.class, leadId, username, username
        );
        return Boolean.TRUE.equals(allowed);
    }

    public void requireLeadAccess(String leadId) {
        if (!canAccessLead(leadId)) {
            throw ApiException.forbidden(
                    "Nemáte přístup k tomuto leadu (nejste vlastníkem ani členem přiřazené skupiny)."
            );
        }
    }

    public List<Map<String, Object>> getUserModulesWithPermissions(String username) {
        return jdbc.queryForList(
                "SELECT m.code, m.name, m.description, m.category, m.icon, m.route, m.entity_name AS \"entityName\", " +
                        "       m.sort_order AS \"sortOrder\", " +
                        "       BOOL_OR(p.can_list)   AS \"canList\", " +
                        "       BOOL_OR(p.can_read)   AS \"canRead\", " +
                        "       BOOL_OR(p.can_create) AS \"canCreate\", " +
                        "       BOOL_OR(p.can_update) AS \"canUpdate\", " +
                        "       BOOL_OR(p.can_delete) AS \"canDelete\" " +
                        "FROM app_users u " +
                        "JOIN app_user_roles ur ON ur.user_id = u.id " +
                        "JOIN app_role_module_permissions p ON p.role_id = ur.role_id " +
                        "JOIN app_modules m ON m.id = p.module_id " +
                        "WHERE u.username = ? AND u.active = TRUE AND m.active = TRUE " +
                        "GROUP BY m.id, m.code, m.name, m.description, m.category, m.icon, m.route, m.entity_name, m.sort_order " +
                        "HAVING BOOL_OR(p.can_list OR p.can_read OR p.can_create OR p.can_update OR p.can_delete) = TRUE " +
                        "ORDER BY m.sort_order, m.name",
                username
        );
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
        return jdbc.queryForList(
                "SELECT r.code FROM app_roles r " +
                        "JOIN app_user_roles ur ON ur.role_id = r.id " +
                        "JOIN app_users u ON u.id = ur.user_id " +
                        "WHERE u.username = ? ORDER BY r.code",
                String.class, username
        );
    }
}
