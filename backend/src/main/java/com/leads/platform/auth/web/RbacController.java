package com.leads.platform.auth.web;

import com.leads.platform.auth.application.RbacApplicationService;
import com.leads.platform.auth.domain.RoleModulePermission;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/rbac")
public class RbacController {
    private final RbacApplicationService rbacService;

    public RbacController(RbacApplicationService rbacService) {
        this.rbacService = rbacService;
    }

    @GetMapping("/roles")
    public List<Map<String, Object>> listRoles() {
        return rbacService.listRoles();
    }

    @PostMapping("/roles")
    public Map<String, Object> createRole(@RequestBody Map<String, Object> body) {
        return rbacService.createRole(str(body, "code"), str(body, "name"), str(body, "description"));
    }

    @PutMapping("/roles/{roleId}")
    public Map<String, Object> updateRole(@PathVariable String roleId, @RequestBody Map<String, Object> body) {
        return rbacService.updateRole(roleId, str(body, "name"), str(body, "description"));
    }

    @DeleteMapping("/roles/{roleId}")
    public Map<String, Object> deleteRole(@PathVariable String roleId) {
        return rbacService.deleteRole(roleId);
    }

    @GetMapping("/modules")
    public List<Map<String, Object>> listModules() {
        return rbacService.listModules();
    }

    @PostMapping("/modules")
    public Map<String, Object> createModule(@RequestBody Map<String, Object> body) {
        int sortOrder = body.get("sortOrder") instanceof Number n ? n.intValue() : 200;
        return rbacService.createModule(
                str(body, "code"),
                str(body, "name"),
                str(body, "description"),
                str(body, "category"),
                str(body, "icon"),
                str(body, "route"),
                str(body, "entityName"),
                sortOrder
        );
    }

    @DeleteMapping("/modules/{moduleId}")
    public Map<String, Object> deleteModule(@PathVariable String moduleId) {
        return rbacService.deleteModule(moduleId);
    }

    @GetMapping("/roles/{roleId}/permissions")
    public List<Map<String, Object>> getRolePermissions(@PathVariable String roleId) {
        return rbacService.getRolePermissions(roleId);
    }

    @PutMapping("/roles/{roleId}/permissions")
    public Map<String, Object> saveRolePermissions(@PathVariable String roleId,
                                                   @RequestBody List<Map<String, Object>> items) {
        List<RoleModulePermission> permissions = items.stream()
                .map(item -> new RoleModulePermission(
                        String.valueOf(item.get("moduleId")),
                        str(item, "moduleCode"),
                        str(item, "moduleName"),
                        str(item, "category"),
                        bool(item.get("canList")),
                        bool(item.get("canRead")),
                        bool(item.get("canCreate")),
                        bool(item.get("canUpdate")),
                        bool(item.get("canDelete"))
                ))
                .toList();
        return rbacService.saveRolePermissions(roleId, permissions);
    }

    @GetMapping("/users")
    public List<Map<String, Object>> listUsers() {
        return rbacService.listUsers();
    }

    @PostMapping("/users")
    public Map<String, Object> createUser(@RequestBody Map<String, Object> body) {
        List<String> roles = body.get("roles") instanceof List<?> list
                ? list.stream().map(String::valueOf).toList()
                : List.of();
        return rbacService.createUser(
                str(body, "username"),
                str(body, "email"),
                str(body, "fullName"),
                str(body, "password"),
                roles
        );
    }

    @PutMapping("/users/{userId}/roles")
    public Map<String, Object> updateUserRoles(@PathVariable String userId, @RequestBody Map<String, Object> body) {
        List<String> roles = body.get("roles") instanceof List<?> list
                ? list.stream().map(String::valueOf).toList()
                : List.of();
        return rbacService.updateUserRoles(userId, roles);
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }

    private static boolean bool(Object v) {
        return Boolean.TRUE.equals(v) || "true".equalsIgnoreCase(String.valueOf(v));
    }
}
