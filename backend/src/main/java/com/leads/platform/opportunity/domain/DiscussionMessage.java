package com.leads.platform.opportunity.domain;

import java.time.Instant;

public record DiscussionMessage(
        String id,
        String discussionId,
        String authorUsername,
        String authorFullName,
        String message,
        Instant createdAt
) {}
