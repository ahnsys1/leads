package com.leads.platform.opportunity.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OpportunityDocumentRepository {
    boolean opportunityExists(UUID opportunityId);
    List<OpportunityDocumentMetadata> findDocuments(UUID opportunityId);
    UUID insertDocument(UUID opportunityId,
                        String fileName,
                        String contentType,
                        String fileExtension,
                        long fileSize,
                        String description,
                        byte[] fileData,
                        String uploadedBy);
    OpportunityDocumentMetadata findDocumentMetadata(UUID documentId);
    Optional<DocumentDownload> findDocumentDownload(UUID opportunityId, UUID documentId);
    int deleteDocument(UUID opportunityId, UUID documentId);
}
