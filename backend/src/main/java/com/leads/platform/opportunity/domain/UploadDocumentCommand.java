package com.leads.platform.opportunity.domain;

public record UploadDocumentCommand(
        String fileName,
        long fileSize,
        byte[] data,
        String description
) {}
