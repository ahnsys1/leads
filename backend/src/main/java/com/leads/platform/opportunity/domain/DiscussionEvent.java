package com.leads.platform.opportunity.domain;

import java.util.UUID;

public record DiscussionEvent(
        String type,
        UUID discussionId,
        UUID leadId,
        UUID opportunityId,
        String authorUsername
) {}
