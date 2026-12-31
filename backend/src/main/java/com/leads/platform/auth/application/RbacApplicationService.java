package com.leads.platform.auth.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.auth.domain.AppModule;
import com.leads.platform.auth.domain.ModuleRepository;
import com.leads.platform.auth.domain.PasswordHasher;
import com.leads.platform.auth.domain.Role;
import com.leads.platform.auth.domain.RoleModulePermission;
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
public class RbacApplicationService {
    private static final String MODULE = "rbac_admin";

    private final RoleRepository roles;
    private final ModuleRepository modules;
    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final PermissionService perms;
    private final AuditLogService audit;

    public RbacApplicationService(RoleRepository roles,
                                  ModuleRepository modules,
                                  UserRepository users,
                                  PasswordHasher passwordHasher,
                                  PermissionService perms,
                                  AuditLogService audit) {
        this.roles = roles;
        this.modules = modules;
        this.users = users;
        this.passwordHasher = passwordHasher;
        this.perms = perms;
        this.audit = audit;
    }

    public List<Map<String, Object>> listRoles() {
        perms.require(MODULE, PermissionService.Action.LIST);
        return roles.findAll().stream().map(this::toRoleResponse).toList();
    }

    @Transactional
    public Map<String, Object> createRole(String code, String name, String description) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        Role saved = roles.insert(Role.createCustom(code, name, description));
        audit.log("CREATE_ROLE", "app_roles", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()));
        return toRoleResponse(saved);
    }

    @Transactional
    public Map<String, Object> updateRole(String roleId, String name, String description) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID id = parseUuid(roleId, "roleId");
        Role role = roles.findById(id).orElseThrow(() -> ApiException.notFound("Role nenalezena."));
        role.update(name, description);
        roles.update(role);
        audit.log("UPDATE_ROLE", "app_roles", id.toString(), Map.of("name", role.getName()));
        return Map.of("id", id.toString(), "name", role.getName(), "description", role.getDescription() != null ? role.getDescription() : "");
    }

    @Transactional
    public Map<String, Object> deleteRole(String roleId) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        UUID id = parseUuid(roleId, "roleId");
        Role role = roles.findById(id).orElseThrow(() -> ApiException.notFound("Role nenalezena."));
        role.ensureCanDelete();
        roles.deleteById(id);
        audit.log("DELETE_ROLE", "app_roles", id.toString(), Map.of());
        return Map.of("deleted", true);
    }

    public List<Map<String, Object>> listModules() {
        perms.require(MODULE, PermissionService.Action.LIST);
        return modules.findAll().stream().map(this::toModuleResponse).toList();
    }

    @Transactional
    public Map<String, Object> createModule(String code, String name, String description, String category,
                                            String icon, String route, String entityName, int sortOrder) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        AppModule saved = modules.insert(AppModule.createCustom(code, name, description, category, icon, route, entityName, sortOrder));
        modules.grantFullAccessToAdmin(saved.getId());
        audit.log("CREATE_MODULE", "app_modules", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()));
        return Map.of("id", saved.getId().toString(), "code", saved.getCode(),
                "name", saved.getName(), "category", saved.getCategory(), "route", saved.getRoute());
    }

    @Transactional
    public Map<String, Object> deleteModule(String moduleId) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        UUID id = parseUuid(moduleId, "moduleId");
        AppModule module = modules.findById(id).orElseThrow(() -> ApiException.notFound("Modul nenalezen."));
        module.ensureCanDelete();
        modules.deleteById(id);
        audit.log("DELETE_MODULE", "app_modules", id.toString(), Map.of());
        return Map.of("deleted", true);
    }

    public List<Map<String, Object>> getRolePermissions(String roleId) {
        perms.require(MODULE, PermissionService.Action.READ);
        return roles.findPermissionsByRoleId(parseUuid(roleId, "roleId")).stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("moduleId", p.moduleId());
            m.put("moduleCode", p.moduleCode());
            m.put("moduleName", p.moduleName());
            m.put("category", p.category());
            m.put("canList", p.canList());
            m.put("canRead", p.canRead());
            m.put("canCreate", p.canCreate());
            m.put("canUpdate", p.canUpdate());
            m.put("canDelete", p.canDelete());
            return m;
        }).toList();
    }

    @Transactional
    public Map<String, Object> saveRolePermissions(String roleId, List<RoleModulePermission> items) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        roles.savePermissions(parseUuid(roleId, "roleId"), items);
        audit.log("UPDATE_ROLE_PERMISSIONS", "app_role_module_permissions", roleId, Map.of("count", items.size()));
        return Map.of("saved", true, "count", items.size());
    }

    public List<Map<String, Object>> listUsers() {
        perms.require(MODULE, PermissionService.Action.LIST);
        return users.findAll(null).stream().map(this::toUserResponse).toList();
    }

    @Transactional
    public Map<String, Object> createUser(String username, String email, String fullName,
                                          String rawPassword, List<String> roleCodes) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        UserAccount.validateRawPassword(rawPassword);
        UserAccount saved = users.insert(UserAccount.create(
                username, email, fullName, passwordHasher.hash(rawPassword.trim()), true, roleCodes
        ));
        audit.log("CREATE_USER", "app_users", saved.getId().toString(), Map.of("username", saved.getUsername()));
        return Map.of("id", saved.getId().toString(), "username", saved.getUsername(),
                "email", saved.getEmail(), "fullName", saved.getFullName(), "active", saved.isActive());
    }

    @Transactional
    public Map<String, Object> updateUserRoles(String userId, List<String> roleCodes) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID id = parseUuid(userId, "userId");
        users.replaceRoles(id, roleCodes);
        audit.log("UPDATE_USER_ROLES", "app_user_roles", userId, Map.of("roles", roleCodes));
        return Map.of("userId", userId, "roles", roleCodes);
    }

    private Map<String, Object> toRoleResponse(Role r) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", r.getId().toString());
        map.put("code", r.getCode());
        map.put("name", r.getName());
        map.put("description", r.getDescription());
        map.put("systemRole", r.isSystemRole());
        map.put("createdAt", r.getCreatedAt());
        return map;
    }

    private Map<String, Object> toModuleResponse(AppModule m) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", m.getId().toString());
        map.put("code", m.getCode());
        map.put("name", m.getName());
        map.put("description", m.getDescription());
        map.put("category", m.getCategory());
        map.put("icon", m.getIcon());
        map.put("route", m.getRoute());
        map.put("entityName", m.getEntityName());
        map.put("sortOrder", m.getSortOrder());
        map.put("active", m.isActive());
        map.put("systemModule", m.isSystemModule());
        return map;
    }

    private Map<String, Object> toUserResponse(UserAccount u) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", u.getId().toString());
        map.put("username", u.getUsername());
        map.put("email", u.getEmail());
        map.put("fullName", u.getFullName());
        map.put("active", u.isActive());
        map.put("createdAt", u.getCreatedAt());
        map.put("roles", u.getRoles());
        return map;
    }

    private static UUID parseUuid(String raw, String label) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Neplatné UUID pro parametr '" + label + "'.");
        }
    }
}
