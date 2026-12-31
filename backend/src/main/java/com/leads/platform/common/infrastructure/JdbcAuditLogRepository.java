package com.leads.platform.common.infrastructure;

import com.leads.platform.common.domain.AuditLogRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAuditLogRepository implements AuditLogRepository {
    private final JdbcTemplate jdbc;

    public JdbcAuditLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(String username, String action, String entityName, String recordId, String detailsJson) {
        jdbc.update(
                "INSERT INTO app_audit_log (username, action, entity_name, record_id, details_json) VALUES (?, ?, ?, ?, ?::jsonb)",
                username, action, entityName, recordId, detailsJson
        );
    }
}
