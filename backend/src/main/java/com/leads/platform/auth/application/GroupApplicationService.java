package com.leads.platform.auth.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.auth.domain.CrmGroup;
import com.leads.platform.auth.domain.GroupRepository;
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
public class GroupApplicationService {
    private static final String MODULE = "groups";

    private final GroupRepository groups;
    private final UserRepository users;
    private final PermissionService perms;
    private final AuditLogService audit;

    public GroupApplicationService(GroupRepository groups,
                                   UserRepository users,
                                   PermissionService perms,
                                   AuditLogService audit) {
        this.groups = groups;
        this.users = users;
        this.perms = perms;
        this.audit = audit;
    }

    public List<Map<String, Object>> listGroups() {
        if (!perms.hasPermission(MODULE, PermissionService.Action.LIST)
                && !perms.hasPermission("leads", PermissionService.Action.READ)) {
            throw ApiException.forbidden("Nemáte oprávnění zobrazit skupiny.");
        }
        String username = AuditLogService.currentUsername();
        List<Map<String, Object>> list = groups.findAllWithLeadCount(
                perms.canSeeAllLeads(), perms.leadVisibilitySql("l"), username
        );
        for (Map<String, Object> g : list) {
            UUID gid = parseUuid(String.valueOf(g.get("id")), "groupId");
            g.put("members", groups.findMembers(gid));
        }
        return list;
    }

    public List<Map<String, Object>> listAssignableUsers() {
        return listAssignableUsers(null);
    }

    public List<Map<String, Object>> listAssignableUsers(String search) {
        perms.require(MODULE, PermissionService.Action.READ);
        return users.findAllActive(search).stream().map(this::toMemberOption).toList();
    }

    public Map<String, Object> getGroup(String groupId) {
        perms.require(MODULE, PermissionService.Action.READ);
        UUID gid = parseUuid(groupId, "groupId");
        CrmGroup group = groups.findById(gid).orElseThrow(() -> ApiException.notFound("Skupina nebyla nalezena."));
        String username = AuditLogService.currentUsername();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("id", group.getId().toString());
        res.put("name", group.getName());
        res.put("description", group.getDescription());
        res.put("createdAt", group.getCreatedAt());
        res.put("updatedAt", group.getUpdatedAt());
        res.put("members", groups.findMembers(gid));
        res.put("leads", groups.findGroupLeads(gid, perms.canSeeAllLeads(), perms.leadVisibilitySql("l"), username));
        return res;
    }

    @Transactional
    public Map<String, Object> createGroup(String name, String description, List<String> userIds) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        UUID id = groups.insert(CrmGroup.create(name, description));
        if (userIds != null && !userIds.isEmpty()) {
            groups.replaceMembers(id, userIds.stream().map(u -> parseUuid(u, "userId")).toList());
        }
        audit.log("CREATE_GROUP", "crm_groups", id.toString(), Map.of("name", name));
        return getGroup(id.toString());
    }

    @Transactional
    public Map<String, Object> updateGroup(String groupId, String name, String description) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID gid = parseUuid(groupId, "groupId");
        CrmGroup group = groups.findById(gid).orElseThrow(() -> ApiException.notFound("Skupina nebyla nalezena."));
        group.update(name, description);
        groups.update(group);
        audit.log("UPDATE_GROUP", "crm_groups", groupId, Map.of("name", group.getName()));
        return getGroup(groupId);
    }

    @Transactional
    public Map<String, Object> deleteGroup(String groupId) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        UUID gid = parseUuid(groupId, "groupId");
        if (!groups.existsById(gid)) throw ApiException.notFound("Skupina nebyla nalezena.");
        groups.deleteById(gid);
        audit.log("DELETE_GROUP", "crm_groups", groupId, Map.of());
        return Map.of("deleted", true, "id", groupId);
    }

    @Transactional
    public Map<String, Object> updateGroupMembers(String groupId, List<String> userIds) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID gid = parseUuid(groupId, "groupId");
        if (!groups.existsById(gid)) throw ApiException.notFound("Skupina nebyla nalezena.");
        List<UUID> parsed = userIds.stream().map(u -> parseUuid(u, "userId")).toList();
        groups.replaceMembers(gid, parsed);
        audit.log("UPDATE_GROUP_MEMBERS", "group_members", groupId, Map.of("count", parsed.size()));
        return Map.of("groupId", groupId, "members", groups.findMembers(gid));
    }

    @Transactional
    public Map<String, Object> addGroupMember(String groupId, String userId) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID gid = parseUuid(groupId, "groupId");
        UUID uid = parseUuid(userId, "userId");
        if (!groups.existsById(gid)) throw ApiException.notFound("Skupina nebyla nalezena.");
        UserAccount user = users.findById(uid).orElseThrow(() -> ApiException.notFound("Uživatel nebyl nalezen."));
        if (!user.isActive()) throw ApiException.badRequest("Do skupiny lze přiřadit pouze aktivního uživatele.");
        groups.addMember(gid, uid);
        audit.log("ADD_GROUP_MEMBER", "group_members", groupId, Map.of("userId", userId));
        return Map.of("groupId", groupId, "members", groups.findMembers(gid));
    }

    @Transactional
    public Map<String, Object> removeGroupMember(String groupId, String userId) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID gid = parseUuid(groupId, "groupId");
        UUID uid = parseUuid(userId, "userId");
        if (!groups.existsById(gid)) throw ApiException.notFound("Skupina nebyla nalezena.");
        groups.removeMember(gid, uid);
        audit.log("REMOVE_GROUP_MEMBER", "group_members", groupId, Map.of("userId", userId));
        return Map.of("groupId", groupId, "members", groups.findMembers(gid));
    }

    @Transactional
    public Map<String, Object> updateGroupLeads(String groupId, List<String> leadIds) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID gid = parseUuid(groupId, "groupId");
        if (!groups.existsById(gid)) throw ApiException.notFound("Skupina nebyla nalezena.");
        boolean canSeeAll = perms.canSeeAllLeads();
        if (!canSeeAll) {
            for (String lid : leadIds) {
                perms.requireLeadAccess(lid);
            }
        }
        List<UUID> parsed = leadIds.stream().map(l -> parseUuid(l, "leadId")).toList();
        String username = AuditLogService.currentUsername();
        groups.replaceGroupLeads(gid, parsed, canSeeAll, perms.leadVisibilitySql("l"), username);
        audit.log("UPDATE_GROUP_LEADS", "lead_groups", groupId, Map.of("count", parsed.size()));
        return Map.of("groupId", groupId,
                "leads", groups.findGroupLeads(gid, canSeeAll, perms.leadVisibilitySql("l"), username));
    }

    public List<Map<String, Object>> getLeadGroups(String leadId) {
        perms.require("leads", PermissionService.Action.READ);
        UUID lid = parseUuid(leadId, "leadId");
        perms.requireLeadAccess(leadId);
        return enrichLeadGroups(lid);
    }

    @Transactional
    public Map<String, Object> updateLeadGroups(String leadId, List<String> groupIds) {
        perms.require("leads", PermissionService.Action.UPDATE);
        UUID lid = parseUuid(leadId, "leadId");
        if (!groups.leadExists(lid)) throw ApiException.notFound("Lead nebyl nalezen.");
        perms.requireLeadAccess(leadId);
        List<UUID> parsed = groupIds.stream().map(g -> parseUuid(g, "groupId")).toList();
        groups.replaceLeadGroups(lid, parsed);
        audit.log("UPDATE_LEAD_GROUPS", "lead_groups", leadId, Map.of("groupIds", groupIds));
        return Map.of("leadId", leadId, "groups", enrichLeadGroups(lid));
    }

    public List<Map<String, Object>> getOpportunityGroups(String opportunityId) {
        perms.require("opportunities", PermissionService.Action.READ);
        UUID oid = parseUuid(opportunityId, "opportunityId");
        perms.requireOpportunityAccess(opportunityId);
        return enrichOpportunityGroups(oid);
    }

    @Transactional
    public Map<String, Object> updateOpportunityGroups(String opportunityId, List<String> groupIds) {
        perms.require("opportunities", PermissionService.Action.UPDATE);
        UUID oid = parseUuid(opportunityId, "opportunityId");
        if (!groups.opportunityExists(oid)) throw ApiException.notFound("Příležitost nebyla nalezena.");
        perms.requireOpportunityAccess(opportunityId);
        List<UUID> parsed = groupIds.stream().map(g -> parseUuid(g, "groupId")).toList();
        groups.replaceOpportunityGroups(oid, parsed);
        audit.log("UPDATE_OPPORTUNITY_GROUPS", "opportunity_groups", opportunityId, Map.of("groupIds", groupIds));
        return Map.of("opportunityId", opportunityId, "groups", enrichOpportunityGroups(oid));
    }

    private List<Map<String, Object>> enrichOpportunityGroups(UUID oid) {
        List<Map<String, Object>> list = groups.findOpportunityGroups(oid);
        for (Map<String, Object> g : list) {
            g.put("members", groups.findMembers(parseUuid(String.valueOf(g.get("id")), "groupId")));
        }
        return list;
    }

    private List<Map<String, Object>> enrichLeadGroups(UUID lid) {
        List<Map<String, Object>> list = groups.findLeadGroups(lid);
        for (Map<String, Object> g : list) {
            g.put("members", groups.findMembers(parseUuid(String.valueOf(g.get("id")), "groupId")));
        }
        return list;
    }

    private Map<String, Object> toMemberOption(UserAccount u) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", u.getId().toString());
        map.put("username", u.getUsername());
        map.put("fullName", u.getFullName());
        map.put("email", u.getEmail());
        map.put("active", u.isActive());
        return map;
    }

    private static UUID parseUuid(String raw, String label) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Neplatné UUID pro parametr '" + label + "'.");
        }
    }
}
