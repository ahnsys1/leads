package com.leads.platform.opportunity.infrastructure;

import com.leads.platform.opportunity.domain.DocumentDownload;
import com.leads.platform.opportunity.domain.OpportunityDocumentRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcOpportunityDocumentRepository implements OpportunityDocumentRepository {
    private final JdbcTemplate jdbc;

    public JdbcOpportunityDocumentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean opportunityExists(UUID opportunityId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM opportunities WHERE id = ?)",
                Boolean.class, opportunityId
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public List<Map<String, Object>> findDocuments(UUID opportunityId) {
        return jdbc.queryForList(
                "SELECT id::text, opportunity_id::text AS \"opportunityId\", file_name AS \"fileName\", " +
                        "       content_type AS \"contentType\", file_extension AS \"fileExtension\", " +
                        "       file_size AS \"fileSize\", description, uploaded_by AS \"uploadedBy\", " +
                        "       uploaded_at AS \"uploadedAt\" " +
                        "FROM opportunity_documents " +
                        "WHERE opportunity_id = ? " +
                        "ORDER BY uploaded_at DESC",
                opportunityId
        );
    }

    @Override
    public UUID insertDocument(UUID opportunityId,
                               String fileName,
                               String contentType,
                               String fileExtension,
                               long fileSize,
                               String description,
                               byte[] fileData,
                               String uploadedBy) {
        return jdbc.queryForObject(
                "INSERT INTO opportunity_documents " +
                        "(opportunity_id, file_name, content_type, file_extension, file_size, description, file_data, uploaded_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                UUID.class,
                opportunityId, fileName, contentType, fileExtension, fileSize, description, fileData, uploadedBy
        );
    }

    @Override
    public Map<String, Object> findDocumentMetadata(UUID documentId) {
        return jdbc.queryForMap(
                "SELECT id::text, opportunity_id::text AS \"opportunityId\", file_name AS \"fileName\", " +
                        "       content_type AS \"contentType\", file_extension AS \"fileExtension\", " +
                        "       file_size AS \"fileSize\", description, uploaded_by AS \"uploadedBy\", " +
                        "       uploaded_at AS \"uploadedAt\" " +
                        "FROM opportunity_documents WHERE id = ?",
                documentId
        );
    }

    @Override
    public Optional<DocumentDownload> findDocumentDownload(UUID opportunityId, UUID documentId) {
        List<DocumentDownload> rows = jdbc.query(
                "SELECT file_name, content_type, file_data FROM opportunity_documents " +
                        "WHERE id = ? AND opportunity_id = ?",
                (rs, rowNum) -> new DocumentDownload(
                        rs.getString("file_name"),
                        rs.getString("content_type"),
                        rs.getBytes("file_data")
                ),
                documentId, opportunityId
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public int deleteDocument(UUID opportunityId, UUID documentId) {
        return jdbc.update(
                "DELETE FROM opportunity_documents WHERE id = ? AND opportunity_id = ?",
                documentId, opportunityId
        );
    }
}
