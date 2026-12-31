package com.leads.platform.auth.application;

import com.leads.platform.auth.infrastructure.JwtService;
import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.auth.domain.PasswordHasher;
import com.leads.platform.auth.domain.UserAccount;
import com.leads.platform.auth.domain.UserRepository;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuthApplicationService {
    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final JwtService jwtService;
    private final PermissionService permissionService;
    private final AuditLogService audit;

    public AuthApplicationService(UserRepository users,
                                  PasswordHasher passwordHasher,
                                  JwtService jwtService,
                                  PermissionService permissionService,
                                  AuditLogService audit) {
        this.users = users;
        this.passwordHasher = passwordHasher;
        this.jwtService = jwtService;
        this.permissionService = permissionService;
        this.audit = audit;
    }

    public Map<String, Object> login(String rawUsername, String rawPassword) {
        String username = rawUsername != null ? rawUsername.trim() : "";
        String password = rawPassword != null ? rawPassword : "";
        if (username.isEmpty() || password.isEmpty()) {
            throw ApiException.badRequest("Zadejte uživatelské jméno a heslo.");
        }

        UserAccount user = users.findByUsername(username)
                .orElseThrow(() -> ApiException.forbidden("Neplatné přihlašovací údaje."));
        user.ensureCanLogin();
        if (!passwordHasher.matches(password, user.getPasswordHash())) {
            throw ApiException.forbidden("Neplatné přihlašovací údaje.");
        }

        List<String> roles = user.getRoles();
        String token = jwtService.generateToken(user.getId().toString(), user.getUsername(), roles);
        audit.log("LOGIN", "app_users", user.getId().toString(), Map.of("username", user.getUsername()));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("token", token);
        response.put("user", buildUserInfo(user, roles));
        response.put("modules", permissionService.getUserModulesWithPermissions(user.getUsername()));
        response.put("permissions", permissionService.getPermissionMap(user.getUsername()));
        return response;
    }

    public Map<String, Object> currentUserProfile() {
        String username = AuditLogService.currentUsername();
        UserAccount user = users.findByUsername(username)
                .orElseThrow(() -> ApiException.notFound("Uživatel nenalezen."));
        List<String> roles = user.getRoles();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("user", buildUserInfo(user, roles));
        response.put("modules", permissionService.getUserModulesWithPermissions(username));
        response.put("permissions", permissionService.getPermissionMap(username));
        return response;
    }

    private Map<String, Object> buildUserInfo(UserAccount user, List<String> roles) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("id", user.getId().toString());
        info.put("username", user.getUsername());
        info.put("email", user.getEmail());
        info.put("fullName", user.getFullName());
        info.put("roles", roles);
        return info;
    }
}
