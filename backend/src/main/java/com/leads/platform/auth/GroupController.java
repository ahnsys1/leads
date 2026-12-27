package com.leads.platform.auth;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
public class GroupController {
    private static final String MODULE = "groups";

    private final JdbcTemplate jdbc;
    private final PermissionService perms;
    private final AuditLogService audit;

    public GroupController(JdbcTemplate jdbc, PermissionService perms, AuditLogService audit) {
        this.jdbc = jdbc;
        this.perms = perms;
        this.audit = audit;
    }

    @GetMapping("/groups")
    public List<Map<String, Object>> listGroups() {
        if (!perms.hasPermission(MODULE, PermissionService.Action.LIST)
                && !perms.hasPermission("leads", PermissionService.Action.READ)) {
            throw ApiException.forbidden("Nemáte oprávnění zobrazit skupiny.");
        }
        List<Map<String, Object>> groups;
        if (perms.canSeeAllLeads()) {
            groups = jdbc.queryForList(
                    "SELECT g.id::text, g.name, g.description, g.created_at AS \"createdAt\", g.updated_at AS \"updatedAt\", " +
                            "       (SELECT COUNT(*) FROM lead_groups lg WHERE lg.group_id = g.id) AS \"leadCount\" " +
                            "FROM crm_groups g ORDER BY g.name"
            );
        } else {
            String username = AuditLogService.currentUsername();
            groups = jdbc.queryForList(
                    "SELECT g.id::text, g.name, g.description, g.created_at AS \"createdAt\", g.updated_at AS \"updatedAt\", " +
                            "       (SELECT COUNT(*) FROM lead_groups lg JOIN leads l ON l.id = lg.lead_id " +
                            "        WHERE lg.group_id = g.id AND " + perms.leadVisibilitySql("l") + ") AS \"leadCount\" " +
                            "FROM crm_groups g ORDER BY g.name",
                    username, username
            );
        }
        for (Map<String, Object> g : groups) {
            String groupId = String.valueOf(g.get("id"));
            g.put("members", fetchMembers(groupId));
        }
        return groups;
    }

    @GetMapping("/groups/users")
    public List<Map<String, Object>> listAssignableUsers() {
        perms.require(MODULE, PermissionService.Action.READ);
        return jdbc.queryForList(
                "SELECT id::text, username, full_name AS \"fullName\", email, active " +
                        "FROM app_users WHERE active = TRUE ORDER BY full_name, username"
        );
    }

    @GetMapping("/groups/{groupId}")
    public Map<String, Object> getGroup(@PathVariable String groupId) {
        perms.require(MODULE, PermissionService.Action.READ);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, name, description, created_at AS \"createdAt\", updated_at AS \"updatedAt\" " +
                        "FROM crm_groups WHERE id = ?::uuid",
                parseUuid(groupId, "groupId")
        );
        if (rows.isEmpty()) throw ApiException.notFound("Skupina nebyla nalezena.");
        Map<String, Object> group = new LinkedHashMap<>(rows.get(0));
        group.put("members", fetchMembers(groupId));
        group.put("leads", fetchGroupLeads(groupId));
        return group;
    }

    @PostMapping("/groups")
    @Transactional
    public Map<String, Object> createGroup(@RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        String name = requireStr(body, "name");
        String description = str(body, "description");
        UUID id = jdbc.queryForObject(
                "INSERT INTO crm_groups (name, description) VALUES (?, ?) RETURNING id",
                UUID.class, name, description
        );
        if (body.get("userIds") instanceof List<?> userIds) {
            replaceMembers(id, toStringList(userIds));
        }
        audit.log("CREATE_GROUP", "crm_groups", id.toString(), Map.of("name", name));
        return getGroup(id.toString());
    }

    @PutMapping("/groups/{groupId}")
    @Transactional
    public Map<String, Object> updateGroup(@PathVariable String groupId, @RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID gid = parseUuid(groupId, "groupId");
        String name = requireStr(body, "name");
        String description = str(body, "description");
        int updated = jdbc.update(
                "UPDATE crm_groups SET name = ?, description = ?, updated_at = NOW() WHERE id = ?",
                name, description, gid
        );
        if (updated == 0) throw ApiException.notFound("Skupina nebyla nalezena.");
        audit.log("UPDATE_GROUP", "crm_groups", groupId, Map.of("name", name));
        return getGroup(groupId);
    }

    @DeleteMapping("/groups/{groupId}")
    public Map<String, Object> deleteGroup(@PathVariable String groupId) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        UUID gid = parseUuid(groupId, "groupId");
        int deleted = jdbc.update("DELETE FROM crm_groups WHERE id = ?", gid);
        if (deleted == 0) throw ApiException.notFound("Skupina nebyla nalezena.");
        audit.log("DELETE_GROUP", "crm_groups", groupId, Map.of());
        return Map.of("deleted", true, "id", groupId);
    }

    @PutMapping("/groups/{groupId}/members")
    @Transactional
    public Map<String, Object> updateGroupMembers(@PathVariable String groupId, @RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID gid = parseUuid(groupId, "groupId");
        ensureGroupExists(gid);
        List<String> userIds = body.get("userIds") instanceof List<?> list ? toStringList(list) : List.of();
        replaceMembers(gid, userIds);
        audit.log("UPDATE_GROUP_MEMBERS", "group_members", groupId, Map.of("count", userIds.size()));
        return Map.of("groupId", groupId, "members", fetchMembers(groupId));
    }

    @PutMapping("/groups/{groupId}/leads")
    @Transactional
    public Map<String, Object> updateGroupLeads(@PathVariable String groupId, @RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID gid = parseUuid(groupId, "groupId");
        ensureGroupExists(gid);
        List<String> leadIds = body.get("leadIds") instanceof List<?> list ? toStringList(list) : List.of();
        if (perms.canSeeAllLeads()) {
            jdbc.update("DELETE FROM lead_groups WHERE group_id = ?", gid);
        } else {
            for (String lid : leadIds) {
                perms.requireLeadAccess(lid);
            }
            String username = AuditLogService.currentUsername();
            jdbc.update(
                    "DELETE FROM lead_groups lg USING leads l " +
                            "WHERE lg.lead_id = l.id AND lg.group_id = ? AND " + perms.leadVisibilitySql("l"),
                    gid, username, username
            );
        }
        for (String lid : leadIds) {
            jdbc.update(
                    "INSERT INTO lead_groups (lead_id, group_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    parseUuid(lid, "leadId"), gid
            );
        }
        audit.log("UPDATE_GROUP_LEADS", "lead_groups", groupId, Map.of("count", leadIds.size()));
        return Map.of("groupId", groupId, "leads", fetchGroupLeads(groupId));
    }

    @GetMapping("/leads/{leadId}/groups")
    public List<Map<String, Object>> getLeadGroups(@PathVariable String leadId) {
        perms.require("leads", PermissionService.Action.READ);
        UUID lid = parseUuid(leadId, "leadId");
        perms.requireLeadAccess(leadId);
        return fetchLeadGroups(lid);
    }

    @PutMapping("/leads/{leadId}/groups")
    @Transactional
    public Map<String, Object> updateLeadGroups(@PathVariable String leadId, @RequestBody Map<String, Object> body) {
        perms.require("leads", PermissionService.Action.UPDATE);
        UUID lid = parseUuid(leadId, "leadId");
        Boolean leadExists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM leads WHERE id = ?)", Boolean.class, lid
        );
        if (!Boolean.TRUE.equals(leadExists)) throw ApiException.notFound("Lead nebyl nalezen.");
        perms.requireLeadAccess(leadId);

        List<String> groupIds = body.get("groupIds") instanceof List<?> list ? toStringList(list) : List.of();
        jdbc.update("DELETE FROM lead_groups WHERE lead_id = ?", lid);
        for (String gid : groupIds) {
            jdbc.update(
                    "INSERT INTO lead_groups (lead_id, group_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    lid, parseUuid(gid, "groupId")
            );
        }
        audit.log("UPDATE_LEAD_GROUPS", "lead_groups", leadId, Map.of("groupIds", groupIds));
        return Map.of("leadId", leadId, "groups", fetchLeadGroups(lid));
    }

    private List<Map<String, Object>> fetchLeadGroups(UUID lid) {
        List<Map<String, Object>> groups = jdbc.queryForList(
                "SELECT g.id::text, g.name, g.description, lg.assigned_at AS \"assignedAt\" " +
                        "FROM crm_groups g " +
                        "JOIN lead_groups lg ON lg.group_id = g.id " +
                        "WHERE lg.lead_id = ? " +
                        "ORDER BY g.name",
                lid
        );
        for (Map<String, Object> g : groups) {
            g.put("members", fetchMembers(String.valueOf(g.get("id"))));
        }
        return groups;
    }

    private List<Map<String, Object>> fetchMembers(String groupId) {
        return jdbc.queryForList(
                "SELECT u.id::text, u.username, u.full_name AS \"fullName\", u.email " +
                        "FROM app_users u " +
                        "JOIN group_members gm ON gm.user_id = u.id " +
                        "WHERE gm.group_id = ?::uuid " +
                        "ORDER BY u.full_name, u.username",
                parseUuid(groupId, "groupId")
        );
    }

    private List<Map<String, Object>> fetchGroupLeads(String groupId) {
        UUID gid = parseUuid(groupId, "groupId");
        if (perms.canSeeAllLeads()) {
            return jdbc.queryForList(
                    "SELECT l.id::text, l.title, l.company_name AS \"companyName\", l.status, lg.assigned_at AS \"assignedAt\" " +
                            "FROM leads l " +
                            "JOIN lead_groups lg ON lg.lead_id = l.id " +
                            "WHERE lg.group_id = ?::uuid " +
                            "ORDER BY l.title",
                    gid
            );
        }
        String username = AuditLogService.currentUsername();
        return jdbc.queryForList(
                "SELECT l.id::text, l.title, l.company_name AS \"companyName\", l.status, lg.assigned_at AS \"assignedAt\" " +
                        "FROM leads l " +
                        "JOIN lead_groups lg ON lg.lead_id = l.id " +
                        "WHERE lg.group_id = ?::uuid AND " + perms.leadVisibilitySql("l") +
                        " ORDER BY l.title",
                gid, username, username
        );
    }

    private void replaceMembers(UUID groupId, List<String> userIds) {
        jdbc.update("DELETE FROM group_members WHERE group_id = ?", groupId);
        for (String uid : userIds) {
            jdbc.update(
                    "INSERT INTO group_members (group_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    groupId, parseUuid(uid, "userId")
            );
        }
    }

    private void ensureGroupExists(UUID groupId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM crm_groups WHERE id = ?)", Boolean.class, groupId
        );
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Skupina nebyla nalezena.");
    }

    private static UUID parseUuid(String raw, String label) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Neplatné UUID pro parametr '" + label + "'.");
        }
    }

    private static List<String> toStringList(List<?> list) {
        return list.stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    private static String requireStr(Map<String, Object> body, String key) {
        String v = str(body, key);
        if (v == null || v.isBlank()) throw ApiException.badRequest("Pole '" + key + "' je povinné.");
        return v;
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }
}
