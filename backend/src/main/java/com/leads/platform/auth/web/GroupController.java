package com.leads.platform.auth.web;

import com.leads.platform.auth.application.GroupApplicationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping("/api")
public class GroupController {
    private final GroupApplicationService groupService;

    public GroupController(GroupApplicationService groupService) {
        this.groupService = groupService;
    }

    @GetMapping("/groups")
    public List<Map<String, Object>> listGroups() {
        return groupService.listGroups();
    }

    @GetMapping("/groups/users")
    public List<Map<String, Object>> listAssignableUsers(@RequestParam(required = false) String search) {
        return groupService.listAssignableUsers(search);
    }

    @GetMapping("/groups/{groupId}")
    public Map<String, Object> getGroup(@PathVariable String groupId) {
        return groupService.getGroup(groupId);
    }

    @PostMapping("/groups")
    public Map<String, Object> createGroup(@RequestBody Map<String, Object> body) {
        return groupService.createGroup(str(body, "name"), str(body, "description"), toStringList(body.get("userIds")));
    }

    @PutMapping("/groups/{groupId}")
    public Map<String, Object> updateGroup(@PathVariable String groupId, @RequestBody Map<String, Object> body) {
        return groupService.updateGroup(groupId, str(body, "name"), str(body, "description"));
    }

    @DeleteMapping("/groups/{groupId}")
    public Map<String, Object> deleteGroup(@PathVariable String groupId) {
        return groupService.deleteGroup(groupId);
    }

    @PutMapping("/groups/{groupId}/members")
    public Map<String, Object> updateGroupMembers(@PathVariable String groupId, @RequestBody Map<String, Object> body) {
        return groupService.updateGroupMembers(groupId, toStringList(body.get("userIds")));
    }

    @PostMapping("/groups/{groupId}/members/{userId}")
    public Map<String, Object> addGroupMember(@PathVariable String groupId, @PathVariable String userId) {
        return groupService.addGroupMember(groupId, userId);
    }

    @DeleteMapping("/groups/{groupId}/members/{userId}")
    public Map<String, Object> removeGroupMember(@PathVariable String groupId, @PathVariable String userId) {
        return groupService.removeGroupMember(groupId, userId);
    }

    @PutMapping("/groups/{groupId}/leads")
    public Map<String, Object> updateGroupLeads(@PathVariable String groupId, @RequestBody Map<String, Object> body) {
        return groupService.updateGroupLeads(groupId, toStringList(body.get("leadIds")));
    }

    @GetMapping("/leads/{leadId}/groups")
    public List<Map<String, Object>> getLeadGroups(@PathVariable String leadId) {
        return groupService.getLeadGroups(leadId);
    }

    @PutMapping("/leads/{leadId}/groups")
    public Map<String, Object> updateLeadGroups(@PathVariable String leadId, @RequestBody Map<String, Object> body) {
        return groupService.updateLeadGroups(leadId, toStringList(body.get("groupIds")));
    }

    @GetMapping("/opportunities/{opportunityId}/groups")
    public List<Map<String, Object>> getOpportunityGroups(@PathVariable String opportunityId) {
        return groupService.getOpportunityGroups(opportunityId);
    }

    @PutMapping("/opportunities/{opportunityId}/groups")
    public Map<String, Object> updateOpportunityGroups(@PathVariable String opportunityId, @RequestBody Map<String, Object> body) {
        return groupService.updateOpportunityGroups(opportunityId, toStringList(body.get("groupIds")));
    }

    private static List<String> toStringList(Object raw) {
        if (!(raw instanceof List<?> list)) return List.of();
        return list.stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }
}
