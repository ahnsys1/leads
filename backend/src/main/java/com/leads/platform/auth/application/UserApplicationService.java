package com.leads.platform.auth.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.auth.domain.PasswordHasher;
import com.leads.platform.auth.domain.Role;
import com.leads.platform.auth.domain.RoleRepository;
import com.leads.platform.auth.domain.UserAccount;
import com.leads.platform.auth.domain.UserRepository;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class UserApplicationService {
    private static final String MODULE = "users_admin";

    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordHasher passwordHasher;
    private final PermissionService perms;
    private final AuditLogService audit;

    public UserApplicationService(UserRepository users,
                                  RoleRepository roles,
                                  PasswordHasher passwordHasher,
                                  PermissionService perms,
                                  AuditLogService audit) {
        this.users = users;
        this.roles = roles;
        this.passwordHasher = passwordHasher;
        this.perms = perms;
        this.audit = audit;
    }

    public List<Map<String, Object>> listUsers(String search) {
        perms.require(MODULE, PermissionService.Action.LIST);
        return users.findAll(search).stream().map(this::toResponse).toList();
    }

    public List<Map<String, Object>> listAvailableRoles() {
        perms.require(MODULE, PermissionService.Action.LIST);
        return roles.findAll().stream().map(this::toRoleOption).toList();
    }

    @Transactional
    public Map<String, Object> createUser(String username, String email, String fullName,
                                          String rawPassword, Boolean active, List<String> roleCodes) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        UserAccount.validateRawPassword(rawPassword);
        UserAccount candidate = UserAccount.create(
                username,
                email,
                fullName,
                passwordHasher.hash(rawPassword.trim()),
                active == null || active,
                roleCodes
        );
        UserAccount saved = users.insert(candidate);
        audit.log("CREATE_USER", "app_users", saved.getId().toString(), Map.of("username", saved.getUsername()));
        return toResponse(saved);
    }

    @Transactional
    public Map<String, Object> updateUser(String userId, String email, String fullName,
                                          Boolean active, List<String> roleCodes, boolean updateRoles) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID parsedId = parseUuid(userId);
        UserAccount user = users.findById(parsedId)
                .orElseThrow(() -> ApiException.notFound("Uživatel nenalezen."));
        boolean targetActive = active != null ? active : user.isActive();
        user.updateProfile(email, fullName, targetActive, AuditLogService.currentUsername());
        users.update(user);
        if (updateRoles) {
            user.assignRoles(roleCodes);
            users.replaceRoles(parsedId, user.getRoles());
        }
        UserAccount reloaded = users.findById(parsedId).orElseThrow();
        audit.log("UPDATE_USER", "app_users", parsedId.toString(),
                Map.of("username", reloaded.getUsername(), "active", reloaded.isActive()));
        return toResponse(reloaded);
    }

    @Transactional
    public Map<String, Object> resetPassword(String userId, String rawPassword) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID parsedId = parseUuid(userId);
        UserAccount.validateRawPassword(rawPassword);
        users.updatePasswordHash(parsedId, passwordHasher.hash(rawPassword.trim()));
        audit.log("RESET_USER_PASSWORD", "app_users", parsedId.toString(), Map.of());
        return Map.of("updated", true);
    }

    @Transactional
    public Map<String, Object> deleteUser(String userId) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        UUID parsedId = parseUuid(userId);
        UserAccount user = users.findById(parsedId)
                .orElseThrow(() -> ApiException.notFound("Uživatel nenalezen."));
        user.ensureCanDelete(AuditLogService.currentUsername());
        users.deleteById(parsedId);
        audit.log("DELETE_USER", "app_users", parsedId.toString(), Map.of("username", user.getUsername()));
        return Map.of("deleted", true);
    }

    private Map<String, Object> toResponse(UserAccount u) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", u.getId().toString());
        map.put("username", u.getUsername());
        map.put("email", u.getEmail());
        map.put("fullName", u.getFullName());
        map.put("active", u.isActive());
        map.put("roles", u.getRoles());
        map.put("createdAt", u.getCreatedAt());
        map.put("updatedAt", u.getUpdatedAt());
        return map;
    }

    private Map<String, Object> toRoleOption(Role r) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", r.getId().toString());
        map.put("code", r.getCode());
        map.put("name", r.getName());
        return map;
    }

    private static UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Neplatný identifikátor uživatele.");
        }
    }
}
