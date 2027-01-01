package com.leads.platform.opportunity.web;

import com.leads.platform.common.ApiException;
import com.leads.platform.opportunity.application.OpportunityDocumentApplicationService;
import com.leads.platform.opportunity.domain.DocumentDownload;
import com.leads.platform.opportunity.domain.OpportunityDocumentMetadata;
import com.leads.platform.opportunity.domain.UploadDocumentCommand;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/opportunities")
public class OpportunityDocumentController {
    private final OpportunityDocumentApplicationService service;

    public OpportunityDocumentController(OpportunityDocumentApplicationService service) {
        this.service = service;
    }

    @GetMapping("/{opportunityId}/documents")
    public List<OpportunityDocumentMetadata> listDocuments(@PathVariable String opportunityId) {
        return service.listDocuments(opportunityId);
    }

    @PostMapping(value = "/{opportunityId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public OpportunityDocumentMetadata uploadDocument(@PathVariable String opportunityId,
                                                      @RequestParam("file") MultipartFile file,
                                                      @RequestParam(value = "description", required = false) String description) {
        if (file == null) {
            throw ApiException.badRequest("Vyberte neprázdný soubor (.pdf, .docx nebo .pptx).");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw ApiException.badRequest("Nepodařilo se načíst obsah nahraného souboru.");
        }
        UploadDocumentCommand command = new UploadDocumentCommand(
                file.getOriginalFilename(), file.getSize(), bytes, description
        );
        return service.uploadDocument(opportunityId, command);
    }

    @GetMapping("/{opportunityId}/documents/{documentId}/download")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable String opportunityId,
                                                   @PathVariable String documentId) {
        DocumentDownload doc = service.downloadDocument(opportunityId, documentId);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(doc.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(doc.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(doc.data());
    }

    @DeleteMapping("/{opportunityId}/documents/{documentId}")
    public Map<String, Object> deleteDocument(@PathVariable String opportunityId,
                                              @PathVariable String documentId) {
        return service.deleteDocument(opportunityId, documentId);
    }
}
