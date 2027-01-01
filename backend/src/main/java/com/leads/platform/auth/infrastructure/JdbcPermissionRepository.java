package com.leads.platform.auth.infrastructure;

import com.leads.platform.auth.domain.PermissionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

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
    public String leadVisibilitySql(String tableAlias) {
        return "(" +
                "(" +
                "  UPPER(COALESCE(" + tableAlias + ".status, '')) NOT IN ('WON', 'LOST', 'DISQUALIFIED') " +
                "  AND NOT EXISTS (" +
                "    SELECT 1 FROM opportunities lo " +
                "    WHERE lo.source_lead_id = " + tableAlias + ".id " +
                "      AND UPPER(COALESCE(lo.stage_code, '')) IN ('WON', 'LOST')" +
                "  )" +
                ") " +
                "OR " + tableAlias + ".owner_username = ? " +
                "OR EXISTS (" +
                "  SELECT 1 FROM lead_groups lg " +
                "  JOIN group_members gm ON gm.group_id = lg.group_id " +
                "  JOIN app_users u ON u.id = gm.user_id " +
                "  WHERE lg.lead_id = " + tableAlias + ".id " +
                "    AND u.username = ? AND u.active = TRUE" +
                "))";
    }

    @Override
    public String opportunityVisibilitySql(String tableAlias) {
        return "(" +
                "UPPER(COALESCE(" + tableAlias + ".stage_code, '')) NOT IN ('WON', 'LOST') " +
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

    @Override
    public boolean canAccessLead(String leadId, String username) {
        Boolean allowed = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM leads l WHERE l.id = ?::uuid AND " + leadVisibilitySql("l") + ")",
                Boolean.class, leadId, username, username
        );
        return Boolean.TRUE.equals(allowed);
    }

    @Override
    public boolean canAccessOpportunity(String opportunityId, String username) {
        Boolean allowed = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM opportunities o WHERE o.id = ?::uuid AND " + opportunityVisibilitySql("o") + ")",
                Boolean.class, opportunityId, username, username, username
        );
        return Boolean.TRUE.equals(allowed);
    }

    @Override
    public boolean canAccessDiscussion(UUID leadId, UUID opportunityId, String username) {
        Boolean allowed = jdbc.queryForObject(
                "WITH discussion_context AS (" +
                        "  SELECT ?::uuid AS lead_id, ?::uuid AS opportunity_id" +
                        "), resolved AS (" +
                        "  SELECT COALESCE(c.lead_id, o.source_lead_id) AS lead_id, o.id AS opportunity_id " +
                        "  FROM discussion_context c " +
                        "  LEFT JOIN opportunities o ON o.id = c.opportunity_id" +
                        ") " +
                        "SELECT EXISTS (" +
                        "  SELECT 1 FROM resolved r " +
                        "  JOIN leads l ON l.id = r.lead_id " +
                        "  WHERE l.owner_username = ? " +
                        "     OR EXISTS (" +
                        "       SELECT 1 FROM lead_groups lg " +
                        "       JOIN group_members gm ON gm.group_id = lg.group_id " +
                        "       JOIN app_users u ON u.id = gm.user_id " +
                        "       WHERE lg.lead_id = l.id AND u.username = ? AND u.active = TRUE" +
                        "     )" +
                        ") OR EXISTS (" +
                        "  SELECT 1 FROM resolved r " +
                        "  JOIN opportunities o ON o.id = r.opportunity_id " +
                        "  WHERE r.lead_id IS NULL " +
                        "    AND (o.owner_username = ? OR EXISTS (" +
                        "      SELECT 1 FROM opportunity_groups og " +
                        "      JOIN group_members gm ON gm.group_id = og.group_id " +
                        "      JOIN app_users u ON u.id = gm.user_id " +
                        "      WHERE og.opportunity_id = o.id AND u.username = ? AND u.active = TRUE" +
                        "    ))" +
                        ")",
                Boolean.class, leadId, opportunityId, username, username, username, username
        );
        return Boolean.TRUE.equals(allowed);
    }

    @Override
    public List<String> findDiscussionViewers(UUID leadId, UUID opportunityId) {
        return jdbc.queryForList(
                "WITH discussion_context AS (" +
                        "  SELECT ?::uuid AS lead_id, ?::uuid AS opportunity_id" +
                        "), resolved AS (" +
                        "  SELECT COALESCE(c.lead_id, o.source_lead_id) AS lead_id, o.id AS opportunity_id " +
                        "  FROM discussion_context c " +
                        "  LEFT JOIN opportunities o ON o.id = c.opportunity_id" +
                        ") " +
                        "SELECT DISTINCT u.username FROM app_users u " +
                        "WHERE u.active = TRUE AND (" +
                        "  EXISTS (" +
                        "    SELECT 1 FROM app_user_roles ur " +
                        "    JOIN app_roles r ON r.id = ur.role_id " +
                        "    WHERE ur.user_id = u.id AND r.code = 'ADMIN'" +
                        "  ) " +
                        "  OR EXISTS (" +
                        "    SELECT 1 FROM resolved c JOIN leads l ON l.id = c.lead_id " +
                        "    WHERE l.owner_username = u.username" +
                        "  ) " +
                        "  OR EXISTS (" +
                        "    SELECT 1 FROM resolved c " +
                        "    JOIN lead_groups lg ON lg.lead_id = c.lead_id " +
                        "    JOIN group_members gm ON gm.group_id = lg.group_id " +
                        "    WHERE c.lead_id IS NOT NULL AND gm.user_id = u.id" +
                        "  ) " +
                        "  OR EXISTS (" +
                        "    SELECT 1 FROM resolved c JOIN opportunities o ON o.id = c.opportunity_id " +
                        "    WHERE c.lead_id IS NULL AND o.owner_username = u.username" +
                        "  ) " +
                        "  OR EXISTS (" +
                        "    SELECT 1 FROM resolved c " +
                        "    JOIN opportunity_groups og ON og.opportunity_id = c.opportunity_id " +
                        "    JOIN group_members gm ON gm.group_id = og.group_id " +
                        "    WHERE c.lead_id IS NULL AND gm.user_id = u.id" +
                        "  )" +
                        ")",
                String.class, leadId, opportunityId
        );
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
