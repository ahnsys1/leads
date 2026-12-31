package com.leads.platform.auth.infrastructure;

import com.leads.platform.auth.domain.Role;
import com.leads.platform.auth.domain.RoleModulePermission;
import com.leads.platform.auth.domain.RoleRepository;
import com.leads.platform.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcRoleRepository implements RoleRepository {
    private final JdbcTemplate jdbc;

    public JdbcRoleRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Role> findAll() {
        return jdbc.queryForList(
                "SELECT id::text, code, name, description, system_role, created_at " +
                        "FROM app_roles ORDER BY system_role DESC, name"
        ).stream().map(this::mapRow).toList();
    }

    @Override
    public Optional<Role> findById(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, code, name, description, system_role, created_at " +
                        "FROM app_roles WHERE id = ?",
                id
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(mapRow(rows.get(0)));
    }

    @Override
    public Role insert(Role role) {
        UUID id = jdbc.queryForObject(
                "INSERT INTO app_roles (code, name, description, system_role) VALUES (?, ?, ?, ?) RETURNING id",
                UUID.class, role.getCode(), role.getName(), role.getDescription(), role.isSystemRole()
        );
        return findById(id).orElseThrow();
    }

    @Override
    public void update(Role role) {
        int updated = jdbc.update(
                "UPDATE app_roles SET name = ?, description = ?, updated_at = NOW() WHERE id = ?",
                role.getName(), role.getDescription(), role.getId()
        );
        if (updated == 0) {
            throw ApiException.notFound("Role nenalezena.");
        }
    }

    @Override
    public void deleteById(UUID id) {
        jdbc.update("DELETE FROM app_roles WHERE id = ?", id);
    }

    @Override
    public List<RoleModulePermission> findPermissionsByRoleId(UUID roleId) {
        return jdbc.queryForList(
                "SELECT m.id::text AS \"moduleId\", m.code AS \"moduleCode\", m.name AS \"moduleName\", m.category, " +
                        "       COALESCE(p.can_list, FALSE)   AS \"canList\", " +
                        "       COALESCE(p.can_read, FALSE)   AS \"canRead\", " +
                        "       COALESCE(p.can_create, FALSE) AS \"canCreate\", " +
                        "       COALESCE(p.can_update, FALSE) AS \"canUpdate\", " +
                        "       COALESCE(p.can_delete, FALSE) AS \"canDelete\" " +
                        "FROM app_modules m " +
                        "LEFT JOIN app_role_module_permissions p ON p.module_id = m.id AND p.role_id = ? " +
                        "ORDER BY m.sort_order, m.name",
                roleId
        ).stream().map(r -> new RoleModulePermission(
                String.valueOf(r.get("moduleId")),
                String.valueOf(r.get("moduleCode")),
                String.valueOf(r.get("moduleName")),
                String.valueOf(r.get("category")),
                Boolean.TRUE.equals(r.get("canList")),
                Boolean.TRUE.equals(r.get("canRead")),
                Boolean.TRUE.equals(r.get("canCreate")),
                Boolean.TRUE.equals(r.get("canUpdate")),
                Boolean.TRUE.equals(r.get("canDelete"))
        )).toList();
    }

    @Override
    public void savePermissions(UUID roleId, List<RoleModulePermission> permissions) {
        for (RoleModulePermission perm : permissions) {
            UUID moduleId = UUID.fromString(perm.moduleId());
            if (!perm.hasAnyPermission()) {
                jdbc.update(
                        "DELETE FROM app_role_module_permissions WHERE role_id = ? AND module_id = ?",
                        roleId, moduleId
                );
            } else {
                jdbc.update(
                        "INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete, updated_at) " +
                                "VALUES (?, ?, ?, ?, ?, ?, ?, NOW()) " +
                                "ON CONFLICT (role_id, module_id) DO UPDATE SET " +
                                "  can_list = EXCLUDED.can_list, can_read = EXCLUDED.can_read, " +
                                "  can_create = EXCLUDED.can_create, can_update = EXCLUDED.can_update, " +
                                "  can_delete = EXCLUDED.can_delete, updated_at = NOW()",
                        roleId, moduleId, perm.canList(), perm.canRead(), perm.canCreate(), perm.canUpdate(), perm.canDelete()
                );
            }
        }
    }

    private Role mapRow(Map<String, Object> r) {
        Object ts = r.get("created_at");
        Instant createdAt = ts instanceof Timestamp t ? t.toInstant() : (ts instanceof Instant i ? i : null);
        return new Role(
                UUID.fromString(String.valueOf(r.get("id"))),
                String.valueOf(r.get("code")),
                String.valueOf(r.get("name")),
                r.get("description") != null ? String.valueOf(r.get("description")) : null,
                Boolean.TRUE.equals(r.get("system_role")),
                createdAt
        );
    }
}
