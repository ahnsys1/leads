package com.leads.platform.auth;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UsersController {
    private static final String MODULE = "users_admin";
    private static final int MIN_PASSWORD_LENGTH = 6;

    private final JdbcTemplate jdbc;
    private final PermissionService perms;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService audit;

    public UsersController(JdbcTemplate jdbc, PermissionService perms, PasswordEncoder passwordEncoder, AuditLogService audit) {
        this.jdbc = jdbc;
        this.perms = perms;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    @GetMapping
    public List<Map<String, Object>> listUsers(@RequestParam(required = false) String search) {
        perms.require(MODULE, PermissionService.Action.LIST);
        List<Map<String, Object>> users;
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim() + "%";
            users = jdbc.queryForList(
                    "SELECT id::text, username, email, full_name AS \"fullName\", active, " +
                            "       created_at AS \"createdAt\", updated_at AS \"updatedAt\" " +
                            "FROM app_users " +
                            "WHERE username ILIKE ? OR email ILIKE ? OR full_name ILIKE ? " +
                            "ORDER BY username",
                    pattern, pattern, pattern
            );
        } else {
            users = jdbc.queryForList(
                    "SELECT id::text, username, email, full_name AS \"fullName\", active, " +
                            "       created_at AS \"createdAt\", updated_at AS \"updatedAt\" " +
                            "FROM app_users ORDER BY username"
            );
        }
        for (Map<String, Object> u : users) {
            List<String> roleCodes = jdbc.queryForList(
                    "SELECT r.code FROM app_roles r JOIN app_user_roles ur ON ur.role_id = r.id " +
                            "WHERE ur.user_id = ?::uuid ORDER BY r.code",
                    String.class, u.get("id")
            );
            u.put("roles", roleCodes);
        }
        return users;
    }

    @GetMapping("/roles")
    public List<Map<String, Object>> listAvailableRoles() {
        perms.require(MODULE, PermissionService.Action.LIST);
        return jdbc.queryForList(
                "SELECT id::text, code, name FROM app_roles ORDER BY system_role DESC, name"
        );
    }

    @PostMapping
    @Transactional
    public Map<String, Object> createUser(@RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        String username = requireStr(body, "username").toLowerCase();
        String email = requireStr(body, "email");
        String fullName = requireStr(body, "fullName");
        String password = requireStr(body, "password");
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw ApiException.badRequest("Heslo musí mít alespoň " + MIN_PASSWORD_LENGTH + " znaků.");
        }
        boolean active = !body.containsKey("active") || bool(body.get("active"));

        UUID id;
        try {
            id = jdbc.queryForObject(
                    "INSERT INTO app_users (username, email, full_name, password_hash, active) " +
                            "VALUES (?, ?, ?, ?, ?) RETURNING id",
                    UUID.class, username, email, fullName, passwordEncoder.encode(password), active
            );
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("Uživatel s tímto uživatelským jménem nebo e-mailem již existuje.");
        }

        List<String> roles = extractRoles(body);
        assignRolesByCode(id.toString(), roles);
        audit.log("CREATE_USER", "app_users", id.toString(), Map.of("username", username));
        return Map.of(
                "id", id.toString(),
                "username", username,
                "email", email,
                "fullName", fullName,
                "active", active,
                "roles", roles
        );
    }

    @PutMapping("/{userId}")
    @Transactional
    public Map<String, Object> updateUser(@PathVariable String userId, @RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID parsedId = parseUuid(userId);
        List<Map<String, Object>> found = jdbc.queryForList(
                "SELECT username, email, full_name, active FROM app_users WHERE id = ?::uuid",
                parsedId.toString()
        );
        if (found.isEmpty()) {
            throw ApiException.notFound("Uživatel nenalezen.");
        }
        String username = String.valueOf(found.get(0).get("username"));
        String email = requireStr(body, "email");
        String fullName = requireStr(body, "fullName");
        boolean active = !body.containsKey("active")
                ? Boolean.TRUE.equals(found.get(0).get("active"))
                : bool(body.get("active"));

        if (!active && username.equalsIgnoreCase(AuditLogService.currentUsername())) {
            throw ApiException.badRequest("Nemůžete deaktivovat svůj vlastní přihlášený účet.");
        }

        try {
            jdbc.update(
                    "UPDATE app_users SET email = ?, full_name = ?, active = ?, updated_at = NOW() WHERE id = ?::uuid",
                    email, fullName, active, parsedId.toString()
            );
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("Uživatel s tímto e-mailem již existuje.");
        }

        if (body.containsKey("roles")) {
            jdbc.update("DELETE FROM app_user_roles WHERE user_id = ?::uuid", parsedId.toString());
            assignRolesByCode(parsedId.toString(), extractRoles(body));
        }

        List<String> assignedRoles = jdbc.queryForList(
                "SELECT r.code FROM app_roles r JOIN app_user_roles ur ON ur.role_id = r.id " +
                        "WHERE ur.user_id = ?::uuid ORDER BY r.code",
                String.class, parsedId.toString()
        );
        audit.log("UPDATE_USER", "app_users", parsedId.toString(), Map.of("username", username, "active", active));
        return Map.of(
                "id", parsedId.toString(),
                "username", username,
                "email", email,
                "fullName", fullName,
                "active", active,
                "roles", assignedRoles
        );
    }

    @PutMapping("/{userId}/password")
    @Transactional
    public Map<String, Object> resetPassword(@PathVariable String userId, @RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID parsedId = parseUuid(userId);
        String password = requireStr(body, "password");
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw ApiException.badRequest("Heslo musí mít alespoň " + MIN_PASSWORD_LENGTH + " znaků.");
        }
        int updated = jdbc.update(
                "UPDATE app_users SET password_hash = ?, updated_at = NOW() WHERE id = ?::uuid",
                passwordEncoder.encode(password), parsedId.toString()
        );
        if (updated == 0) {
            throw ApiException.notFound("Uživatel nenalezen.");
        }
        audit.log("RESET_USER_PASSWORD", "app_users", parsedId.toString(), Map.of());
        return Map.of("updated", true);
    }

    @DeleteMapping("/{userId}")
    @Transactional
    public Map<String, Object> deleteUser(@PathVariable String userId) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        UUID parsedId = parseUuid(userId);
        List<Map<String, Object>> found = jdbc.queryForList(
                "SELECT username FROM app_users WHERE id = ?::uuid", parsedId.toString()
        );
        if (found.isEmpty()) {
            throw ApiException.notFound("Uživatel nenalezen.");
        }
        String username = String.valueOf(found.get(0).get("username"));
        if (username.equalsIgnoreCase(AuditLogService.currentUsername())) {
            throw ApiException.badRequest("Nemůžete smazat svůj vlastní přihlášený účet.");
        }
        jdbc.update("DELETE FROM app_users WHERE id = ?::uuid", parsedId.toString());
        audit.log("DELETE_USER", "app_users", parsedId.toString(), Map.of("username", username));
        return Map.of("deleted", true);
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

    private static List<String> extractRoles(Map<String, Object> body) {
        if (body.get("roles") instanceof List<?> list) {
            return list.stream().map(String::valueOf).map(String::trim).filter(s -> !s.isBlank()).toList();
        }
        return List.of();
    }

    private static UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Neplatný identifikátor uživatele.");
        }
    }

    private static String requireStr(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).trim().isBlank()) {
            throw ApiException.badRequest("Pole '" + key + "' je povinné.");
        }
        return String.valueOf(v).trim();
    }

    private static boolean bool(Object v) {
        return Boolean.TRUE.equals(v) || "true".equalsIgnoreCase(String.valueOf(v));
    }
}
