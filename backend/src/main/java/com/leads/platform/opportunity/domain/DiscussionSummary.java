package com.leads.platform.opportunity.domain;

import java.time.Instant;

public record DiscussionSummary(
        String id,
        String title,
        String leadId,
        String opportunityId,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        long messageCount,
        long unreadCount,
        boolean hasUnread,
        Instant lastMessageAt
) {}
