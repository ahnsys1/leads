package com.leads.platform.auth.web;

import com.leads.platform.auth.application.UserApplicationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UsersController {
    private final UserApplicationService userService;

    public UsersController(UserApplicationService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<Map<String, Object>> listUsers(@RequestParam(required = false) String search) {
        return userService.listUsers(search);
    }

    @GetMapping("/roles")
    public List<Map<String, Object>> listAvailableRoles() {
        return userService.listAvailableRoles();
    }

    @PostMapping
    public Map<String, Object> createUser(@RequestBody Map<String, Object> body) {
        return userService.createUser(
                str(body, "username"),
                str(body, "email"),
                str(body, "fullName"),
                str(body, "password"),
                body.containsKey("active") ? bool(body.get("active")) : null,
                extractStrings(body, "roles")
        );
    }

    @PutMapping("/{userId}")
    public Map<String, Object> updateUser(@PathVariable String userId, @RequestBody Map<String, Object> body) {
        return userService.updateUser(
                userId,
                str(body, "email"),
                str(body, "fullName"),
                body.containsKey("active") ? bool(body.get("active")) : null,
                extractStrings(body, "roles"),
                body.containsKey("roles")
        );
    }

    @PutMapping("/{userId}/password")
    public Map<String, Object> resetPassword(@PathVariable String userId, @RequestBody Map<String, Object> body) {
        return userService.resetPassword(userId, str(body, "password"));
    }

    @DeleteMapping("/{userId}")
    public Map<String, Object> deleteUser(@PathVariable String userId) {
        return userService.deleteUser(userId);
    }

    private static List<String> extractStrings(Map<String, Object> body, String key) {
        if (body.get(key) instanceof List<?> list) {
            return list.stream().map(String::valueOf).map(String::trim).filter(s -> !s.isBlank()).toList();
        }
        return List.of();
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v);
    }

    private static boolean bool(Object v) {
        return Boolean.TRUE.equals(v) || "true".equalsIgnoreCase(String.valueOf(v));
    }
}
