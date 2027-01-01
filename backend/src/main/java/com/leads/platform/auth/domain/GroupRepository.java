package com.leads.platform.auth.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface GroupRepository {
    List<Map<String, Object>> findAllWithLeadCount(boolean canSeeAllLeads, String leadVisibilitySql, String username);
    Optional<CrmGroup> findById(UUID id);
    boolean existsById(UUID id);
    UUID insert(CrmGroup group);
    void update(CrmGroup group);
    void deleteById(UUID id);
    void replaceMembers(UUID groupId, List<UUID> userIds);
    void addMember(UUID groupId, UUID userId);
    void removeMember(UUID groupId, UUID userId);
    List<Map<String, Object>> findMembers(UUID groupId);
    List<Map<String, Object>> findGroupLeads(UUID groupId, boolean canSeeAllLeads, String leadVisibilitySql, String username);
    void replaceGroupLeads(UUID groupId, List<UUID> leadIds, boolean canSeeAllLeads, String leadVisibilitySql, String username);
    List<Map<String, Object>> findLeadGroups(UUID leadId);
    boolean leadExists(UUID leadId);
    void replaceLeadGroups(UUID leadId, List<UUID> groupIds);
    List<Map<String, Object>> findOpportunityGroups(UUID opportunityId);
    boolean opportunityExists(UUID opportunityId);
    void replaceOpportunityGroups(UUID opportunityId, List<UUID> groupIds);
}
