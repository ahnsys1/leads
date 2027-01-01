package com.leads.platform.auth.infrastructure;

import com.leads.platform.auth.domain.PermissionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public class JdbcPermissionRepository implements PermissionRepository {
    private final JdbcTemplate jdbc;

    public JdbcPermissionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean hasModulePermission(String username, String moduleCode, String permissionColumn) {
        Boolean allowed = jdbc.queryForObject(
                "SELECT EXISTS (" +
                        "  SELECT 1 FROM app_users u " +
                        "  JOIN app_user_roles ur ON ur.user_id = u.id " +
                        "  JOIN app_role_module_permissions p ON p.role_id = ur.role_id " +
                        "  JOIN app_modules m ON m.id = p.module_id " +
                        "  WHERE u.username = ? AND u.active = TRUE AND m.active = TRUE " +
                        "    AND m.code = ? AND " + permissionColumn + " = TRUE" +
                        ")",
                Boolean.class, username, moduleCode
        );
        return Boolean.TRUE.equals(allowed);
    }

    @Override
    public boolean canAccessLead(String leadId, String username, String visibilitySql) {
        Boolean allowed = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM leads l WHERE l.id = ?::uuid AND " + visibilitySql + ")",
                Boolean.class, leadId, username, username
        );
        return Boolean.TRUE.equals(allowed);
    }

    @Override
    public boolean canAccessOpportunity(String opportunityId, String username, String visibilitySql) {
        Boolean allowed = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM opportunities o WHERE o.id = ?::uuid AND " + visibilitySql + ")",
                Boolean.class, opportunityId, username, username, username
        );
        return Boolean.TRUE.equals(allowed);
    }

    @Override
    public List<Map<String, Object>> findUserModulesWithPermissions(String username) {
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

    @Override
    public List<String> findUserRoles(String username) {
        return jdbc.queryForList(
                "SELECT r.code FROM app_roles r " +
                        "JOIN app_user_roles ur ON ur.role_id = r.id " +
                        "JOIN app_users u ON u.id = ur.user_id " +
                        "WHERE u.username = ? ORDER BY r.code",
                String.class, username
        );
    }
}
