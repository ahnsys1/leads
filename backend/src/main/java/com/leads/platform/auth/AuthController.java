package com.leads.platform.auth;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PermissionService permissionService;
    private final AuditLogService audit;

    public AuthController(JdbcTemplate jdbc,
                          PasswordEncoder passwordEncoder,
                          JwtService jwtService,
                          PermissionService permissionService,
                          AuditLogService audit) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.permissionService = permissionService;
        this.audit = audit;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "").trim();
        String password = body.getOrDefault("password", "");
        if (username.isEmpty() || password.isEmpty()) {
            throw ApiException.badRequest("Zadejte uživatelské jméno a heslo.");
        }

        List<Map<String, Object>> users = jdbc.queryForList(
                "SELECT id::text, username, email, full_name AS \"fullName\", password_hash AS \"passwordHash\", active " +
                        "FROM app_users WHERE username = ?",
                username
        );
        if (users.isEmpty()) {
            throw ApiException.forbidden("Neplatné přihlašovací údaje.");
        }
        Map<String, Object> user = users.get(0);
        if (!Boolean.TRUE.equals(user.get("active"))) {
            throw ApiException.forbidden("Uživatelský účet je deaktivován.");
        }
        String hash = String.valueOf(user.get("passwordHash"));
        if (!passwordEncoder.matches(password, hash)) {
            throw ApiException.forbidden("Neplatné přihlašovací údaje.");
        }

        List<String> roles = permissionService.getUserRoles(username);
        String token = jwtService.generateToken(String.valueOf(user.get("id")), username, roles);

        audit.log("LOGIN", "app_users", String.valueOf(user.get("id")), Map.of("username", username));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("token", token);
        response.put("user", buildUserInfo(user, roles));
        response.put("modules", permissionService.getUserModulesWithPermissions(username));
        response.put("permissions", permissionService.getPermissionMap(username));
        return response;
    }

    @GetMapping("/me")
    public Map<String, Object> me() {
        String username = AuditLogService.currentUsername();
        List<Map<String, Object>> users = jdbc.queryForList(
                "SELECT id::text, username, email, full_name AS \"fullName\", active " +
                        "FROM app_users WHERE username = ?",
                username
        );
        if (users.isEmpty()) {
            throw ApiException.notFound("Uživatel nenalezen.");
        }
        Map<String, Object> user = users.get(0);
        List<String> roles = permissionService.getUserRoles(username);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("user", buildUserInfo(user, roles));
        response.put("modules", permissionService.getUserModulesWithPermissions(username));
        response.put("permissions", permissionService.getPermissionMap(username));
        return response;
    }

    private Map<String, Object> buildUserInfo(Map<String, Object> user, List<String> roles) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("id", user.get("id"));
        info.put("username", user.get("username"));
        info.put("email", user.get("email"));
        info.put("fullName", user.get("fullName"));
        info.put("roles", roles);
        return info;
    }
}
