package com.leads.platform.opportunity.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface DiscussionRepository {
    boolean entityExists(DiscussionEntityType type, UUID id);
    boolean discussionExists(UUID discussionId);
    Optional<UUID> findSourceLeadId(UUID opportunityId);
    Optional<UUID> findFirstOpportunityIdByLead(UUID leadId);
    List<Map<String, Object>> findDiscussionsForEntity(DiscussionEntityType type, UUID entityId, String username);
    Map<String, Object> findDiscussionSummary(UUID discussionId, String username);
    Map<String, Object> findDiscussionRefs(UUID discussionId);
    UUID insertDiscussion(String title, UUID leadId, UUID opportunityId, String createdBy);
    List<Map<String, Object>> findMessages(UUID discussionId);
    UUID insertMessage(UUID discussionId, String authorUsername, String authorFullName, String message);
    Map<String, Object> findMessageById(UUID messageId);
    void touchDiscussion(UUID discussionId);
    void upsertReadMarker(UUID discussionId, String username);
}
