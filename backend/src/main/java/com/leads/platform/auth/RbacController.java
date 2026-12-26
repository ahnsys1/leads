package com.leads.platform.auth;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/rbac")
public class RbacController {
    private static final String MODULE = "rbac_admin";

    private final JdbcTemplate jdbc;
    private final PermissionService perms;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService audit;

    public RbacController(JdbcTemplate jdbc, PermissionService perms, PasswordEncoder passwordEncoder, AuditLogService audit) {
        this.jdbc = jdbc;
        this.perms = perms;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    // ---- Roles ----
    @GetMapping("/roles")
    public List<Map<String, Object>> listRoles() {
        perms.require(MODULE, PermissionService.Action.LIST);
        return jdbc.queryForList(
                "SELECT id::text, code, name, description, system_role AS \"systemRole\", created_at AS \"createdAt\" " +
                        "FROM app_roles ORDER BY system_role DESC, name"
        );
    }

    @PostMapping("/roles")
    @Transactional
    public Map<String, Object> createRole(@RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        String code = requireStr(body, "code").toUpperCase().replaceAll("[^A-Z0-9_]", "_");
        String name = requireStr(body, "name");
        String desc = str(body, "description");
        UUID id = jdbc.queryForObject(
                "INSERT INTO app_roles (code, name, description, system_role) VALUES (?, ?, ?, FALSE) RETURNING id",
                UUID.class, code, name, desc
        );
        audit.log("CREATE_ROLE", "app_roles", id.toString(), Map.of("code", code, "name", name));
        return Map.of("id", id.toString(), "code", code, "name", name, "description", desc, "systemRole", false);
    }

    @PutMapping("/roles/{roleId}")
    public Map<String, Object> updateRole(@PathVariable String roleId, @RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        String name = requireStr(body, "name");
        String desc = str(body, "description");
        int updated = jdbc.update(
                "UPDATE app_roles SET name = ?, description = ?, updated_at = NOW() WHERE id = ?::uuid",
                name, desc, roleId
        );
        if (updated == 0) throw ApiException.notFound("Role nenalezena.");
        audit.log("UPDATE_ROLE", "app_roles", roleId, Map.of("name", name));
        return Map.of("id", roleId, "name", name, "description", desc);
    }

    @DeleteMapping("/roles/{roleId}")
    public Map<String, Object> deleteRole(@PathVariable String roleId) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        Boolean system = jdbc.queryForObject(
                "SELECT system_role FROM app_roles WHERE id = ?::uuid", Boolean.class, roleId
        );
        if (Boolean.TRUE.equals(system)) {
            throw ApiException.badRequest("Systémovou roli nelze smazat.");
        }
        jdbc.update("DELETE FROM app_roles WHERE id = ?::uuid", roleId);
        audit.log("DELETE_ROLE", "app_roles", roleId, Map.of());
        return Map.of("deleted", true);
    }

    // ---- Modules ----
    @GetMapping("/modules")
    public List<Map<String, Object>> listModules() {
        perms.require(MODULE, PermissionService.Action.LIST);
        return jdbc.queryForList(
                "SELECT id::text, code, name, description, category, icon, route, entity_name AS \"entityName\", " +
                        "       sort_order AS \"sortOrder\", active, system_module AS \"systemModule\" " +
                        "FROM app_modules ORDER BY sort_order, name"
        );
    }

    @PostMapping("/modules")
    @Transactional
    public Map<String, Object> createModule(@RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        String code = requireStr(body, "code").toLowerCase().replaceAll("[^a-z0-9_]", "_");
        String name = requireStr(body, "name");
        String desc = str(body, "description");
        String category = body.get("category") != null ? String.valueOf(body.get("category")) : "CUSTOM";
        String icon = body.get("icon") != null ? String.valueOf(body.get("icon")) : "layers";
        String route = body.get("route") != null ? String.valueOf(body.get("route")) : "/data/" + code;
        String entityName = str(body, "entityName");
        int sortOrder = body.get("sortOrder") instanceof Number n ? n.intValue() : 200;

        UUID id = jdbc.queryForObject(
                "INSERT INTO app_modules (code, name, description, category, icon, route, entity_name, sort_order, active, system_module) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, FALSE) RETURNING id",
                UUID.class, code, name, desc, category, icon, route, entityName, sortOrder
        );
        // Grant full access to ADMIN role automatically
        jdbc.update(
                "INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete) " +
                        "SELECT id, ?, TRUE, TRUE, TRUE, TRUE, TRUE FROM app_roles WHERE code = 'ADMIN' ON CONFLICT DO NOTHING",
                id
        );
        audit.log("CREATE_MODULE", "app_modules", id.toString(), Map.of("code", code, "name", name));
        return Map.of("id", id.toString(), "code", code, "name", name, "category", category, "route", route);
    }

    @DeleteMapping("/modules/{moduleId}")
    public Map<String, Object> deleteModule(@PathVariable String moduleId) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        Boolean system = jdbc.queryForObject(
                "SELECT system_module FROM app_modules WHERE id = ?::uuid", Boolean.class, moduleId
        );
        if (Boolean.TRUE.equals(system)) {
            throw ApiException.badRequest("Systémový modul nelze smazat.");
        }
        jdbc.update("DELETE FROM app_modules WHERE id = ?::uuid", moduleId);
        audit.log("DELETE_MODULE", "app_modules", moduleId, Map.of());
        return Map.of("deleted", true);
    }

    // ---- Role <-> Module Permission Matrix ----
    @GetMapping("/roles/{roleId}/permissions")
    public List<Map<String, Object>> getRolePermissions(@PathVariable String roleId) {
        perms.require(MODULE, PermissionService.Action.READ);
        return jdbc.queryForList(
                "SELECT m.id::text AS \"moduleId\", m.code AS \"moduleCode\", m.name AS \"moduleName\", m.category, " +
                        "       COALESCE(p.can_list, FALSE)   AS \"canList\", " +
                        "       COALESCE(p.can_read, FALSE)   AS \"canRead\", " +
                        "       COALESCE(p.can_create, FALSE) AS \"canCreate\", " +
                        "       COALESCE(p.can_update, FALSE) AS \"canUpdate\", " +
                        "       COALESCE(p.can_delete, FALSE) AS \"canDelete\" " +
                        "FROM app_modules m " +
                        "LEFT JOIN app_role_module_permissions p ON p.module_id = m.id AND p.role_id = ?::uuid " +
                        "ORDER BY m.sort_order, m.name",
                roleId
        );
    }

    @PutMapping("/roles/{roleId}/permissions")
    @Transactional
    public Map<String, Object> saveRolePermissions(@PathVariable String roleId,
                                                   @RequestBody List<Map<String, Object>> items) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        for (Map<String, Object> item : items) {
            String moduleId = String.valueOf(item.get("moduleId"));
            boolean canList = bool(item.get("canList"));
            boolean canRead = bool(item.get("canRead"));
            boolean canCreate = bool(item.get("canCreate"));
            boolean canUpdate = bool(item.get("canUpdate"));
            boolean canDelete = bool(item.get("canDelete"));

            if (!canList && !canRead && !canCreate && !canUpdate && !canDelete) {
                jdbc.update(
                        "DELETE FROM app_role_module_permissions WHERE role_id = ?::uuid AND module_id = ?::uuid",
                        roleId, moduleId
                );
            } else {
                jdbc.update(
                        "INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete, updated_at) " +
                                "VALUES (?::uuid, ?::uuid, ?, ?, ?, ?, ?, NOW()) " +
                                "ON CONFLICT (role_id, module_id) DO UPDATE SET " +
                                "  can_list = EXCLUDED.can_list, can_read = EXCLUDED.can_read, " +
                                "  can_create = EXCLUDED.can_create, can_update = EXCLUDED.can_update, " +
                                "  can_delete = EXCLUDED.can_delete, updated_at = NOW()",
                        roleId, moduleId, canList, canRead, canCreate, canUpdate, canDelete
                );
            }
        }
        audit.log("UPDATE_ROLE_PERMISSIONS", "app_role_module_permissions", roleId, Map.of("count", items.size()));
        return Map.of("saved", true, "count", items.size());
    }

    // ---- Users & User-Role Assignments ----
    @GetMapping("/users")
    public List<Map<String, Object>> listUsers() {
        perms.require(MODULE, PermissionService.Action.LIST);
        List<Map<String, Object>> users = jdbc.queryForList(
                "SELECT id::text, username, email, full_name AS \"fullName\", active, created_at AS \"createdAt\" " +
                        "FROM app_users ORDER BY username"
        );
        for (Map<String, Object> u : users) {
            List<String> roleCodes = jdbc.queryForList(
                    "SELECT r.code FROM app_roles r JOIN app_user_roles ur ON ur.role_id = r.id WHERE ur.user_id = ?::uuid ORDER BY r.code",
                    String.class, u.get("id")
            );
            u.put("roles", roleCodes);
        }
        return users;
    }

    @PostMapping("/users")
    @Transactional
    public Map<String, Object> createUser(@RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        String username = requireStr(body, "username").toLowerCase();
        String email = requireStr(body, "email");
        String fullName = requireStr(body, "fullName");
        String password = requireStr(body, "password");
        UUID id = jdbc.queryForObject(
                "INSERT INTO app_users (username, email, full_name, password_hash, active) " +
                        "VALUES (?, ?, ?, ?, TRUE) RETURNING id",
                UUID.class, username, email, fullName, passwordEncoder.encode(password)
        );
        if (body.get("roles") instanceof List<?> roles) {
            assignRolesByCode(id.toString(), roles.stream().map(String::valueOf).toList());
        }
        audit.log("CREATE_USER", "app_users", id.toString(), Map.of("username", username));
        return Map.of("id", id.toString(), "username", username, "email", email, "fullName", fullName, "active", true);
    }

    @PutMapping("/users/{userId}/roles")
    @Transactional
    public Map<String, Object> updateUserRoles(@PathVariable String userId, @RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        jdbc.update("DELETE FROM app_user_roles WHERE user_id = ?::uuid", userId);
        List<String> roles = body.get("roles") instanceof List<?> list
                ? list.stream().map(String::valueOf).toList()
                : List.of();
        assignRolesByCode(userId, roles);
        audit.log("UPDATE_USER_ROLES", "app_user_roles", userId, Map.of("roles", roles));
        return Map.of("userId", userId, "roles", roles);
    }

    private void assignRolesByCode(String userId, List<String> roleCodes) {
        for (String code : roleCodes) {
            jdbc.update(
                    "INSERT INTO app_user_roles (user_id, role_id) " +
                            "SELECT ?::uuid, id FROM app_roles WHERE code = ? ON CONFLICT DO NOTHING",
                    userId, code
            );
        }
    }

    private static String requireStr(Map<String, Object> body, String key) {
        String v = str(body, key);
        if (v == null || v.isBlank()) throw ApiException.badRequest("Pole '" + key + "' je povinné.");
        return v.trim();
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }

    private static boolean bool(Object v) {
        return Boolean.TRUE.equals(v) || "true".equalsIgnoreCase(String.valueOf(v));
    }
}
