package com.leads.platform.opportunity.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DiscussionRepository {
    boolean entityExists(DiscussionEntityType type, UUID id);
    boolean discussionExists(UUID discussionId);
    Optional<UUID> findSourceLeadId(UUID opportunityId);
    Optional<UUID> findFirstOpportunityIdByLead(UUID leadId);
    List<DiscussionSummary> findDiscussionsForEntity(DiscussionEntityType type, UUID entityId, String username);
    DiscussionSummary findDiscussionSummary(UUID discussionId, String username);
    Optional<DiscussionRefs> findDiscussionRefs(UUID discussionId);
    UUID insertDiscussion(String title, UUID leadId, UUID opportunityId, String createdBy);
    List<DiscussionMessage> findMessages(UUID discussionId);
    UUID insertMessage(UUID discussionId, String authorUsername, String authorFullName, String message);
    DiscussionMessage findMessageById(UUID messageId);
    void touchDiscussion(UUID discussionId);
    void upsertReadMarker(UUID discussionId, String username);
}
