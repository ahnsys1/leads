package com.leads.platform.opportunity.domain;

import java.time.Instant;

public record OpportunityDocumentMetadata(
        String id,
        String opportunityId,
        String fileName,
        String contentType,
        String fileExtension,
        long fileSize,
        String description,
        String uploadedBy,
        Instant uploadedAt
) {}
