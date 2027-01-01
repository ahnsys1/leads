package com.leads.platform.opportunity.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.opportunity.domain.DocumentDownload;
import com.leads.platform.opportunity.domain.OpportunityDocumentMetadata;
import com.leads.platform.opportunity.domain.OpportunityDocumentRepository;
import com.leads.platform.opportunity.domain.UploadDocumentCommand;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class OpportunityDocumentApplicationService {
    private static final String MODULE = "opportunities";
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx", "pptx");
    private static final long MAX_FILE_SIZE_BYTES = 25L * 1024 * 1024;

    private static final Map<String, String> EXTENSION_CONTENT_TYPES = Map.of(
            "pdf", "application/pdf",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    );

    private final OpportunityDocumentRepository documents;
    private final PermissionService perms;
    private final AuditLogService audit;

    public OpportunityDocumentApplicationService(OpportunityDocumentRepository documents,
                                                 PermissionService perms,
                                                 AuditLogService audit) {
        this.documents = documents;
        this.perms = perms;
        this.audit = audit;
    }

    public List<OpportunityDocumentMetadata> listDocuments(String opportunityId) {
        perms.require(MODULE, PermissionService.Action.READ);
        UUID oppId = parseUuid(opportunityId, "opportunityId");
        requireOpportunityExists(oppId);
        perms.requireOpportunityAccess(opportunityId);
        return documents.findDocuments(oppId);
    }

    @Transactional
    public OpportunityDocumentMetadata uploadDocument(String opportunityId, UploadDocumentCommand command) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID oppId = parseUuid(opportunityId, "opportunityId");
        requireOpportunityExists(oppId);
        perms.requireOpportunityAccess(opportunityId);

        if (command == null || command.data() == null || command.data().length == 0 || command.fileSize() <= 0) {
            throw ApiException.badRequest("Vyberte neprázdný soubor (.pdf, .docx nebo .pptx).");
        }
        if (command.fileSize() > MAX_FILE_SIZE_BYTES || command.data().length > MAX_FILE_SIZE_BYTES) {
            throw ApiException.badRequest("Maximální velikost souboru je 25 MB.");
        }

        String originalName = sanitizeFileName(command.fileName());
        String ext = extractExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw ApiException.badRequest("Povoleny jsou pouze soubory typu .pdf, .docx a .pptx.");
        }

        String contentType = EXTENSION_CONTENT_TYPES.getOrDefault(ext, "application/octet-stream");
        String username = AuditLogService.currentUsername();
        String desc = command.description() == null ? "" : command.description().trim();
        byte[] bytes = command.data();

        UUID docId = documents.insertDocument(oppId, originalName, contentType, ext, bytes.length, desc, bytes, username);
        audit.log("UPLOAD_OPPORTUNITY_DOCUMENT", "opportunity_documents", String.valueOf(docId),
                Map.of("opportunityId", opportunityId, "fileName", originalName, "size", bytes.length));
        return documents.findDocumentMetadata(docId);
    }

    public DocumentDownload downloadDocument(String opportunityId, String documentId) {
        perms.require(MODULE, PermissionService.Action.READ);
        UUID oppId = parseUuid(opportunityId, "opportunityId");
        UUID docId = parseUuid(documentId, "documentId");
        perms.requireOpportunityAccess(opportunityId);
        return documents.findDocumentDownload(oppId, docId)
                .orElseThrow(() -> ApiException.notFound("Dokument nebyl nalezen."));
    }

    @Transactional
    public Map<String, Object> deleteDocument(String opportunityId, String documentId) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        UUID oppId = parseUuid(opportunityId, "opportunityId");
        UUID docId = parseUuid(documentId, "documentId");
        perms.requireOpportunityAccess(opportunityId);
        if (documents.deleteDocument(oppId, docId) == 0) {
            throw ApiException.notFound("Dokument nebyl nalezen.");
        }
        audit.log("DELETE_OPPORTUNITY_DOCUMENT", "opportunity_documents", documentId,
                Map.of("opportunityId", opportunityId));
        return Map.of("deleted", true, "id", documentId);
    }

    private void requireOpportunityExists(UUID opportunityId) {
        if (!documents.opportunityExists(opportunityId)) {
            throw ApiException.notFound("Příležitost nebyla nalezena.");
        }
    }

    private static String sanitizeFileName(String raw) {
        if (raw == null || raw.isBlank()) return "dokument";
        String base = raw.replace("\\", "/");
        int idx = base.lastIndexOf('/');
        if (idx >= 0) base = base.substring(idx + 1);
        return base.trim();
    }

    private static String extractExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) return "";
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static UUID parseUuid(String raw, String label) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Neplatné UUID pro parametr '" + label + "'.");
        }
    }
}
