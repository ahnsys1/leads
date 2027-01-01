package com.leads.platform.opportunity.domain;

import java.time.Instant;

public record DiscussionEntityStatus(
        String entityId,
        long discussionCount,
        long messageCount,
        long unreadCount,
        boolean hasUnread,
        Instant lastMessageAt
) {}
