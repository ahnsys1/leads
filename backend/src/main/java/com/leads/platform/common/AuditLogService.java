package com.leads.platform.common;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class AuditLogService {
    private final JdbcTemplate jdbc;
    private final JsonHelper json;

    public AuditLogService(JdbcTemplate jdbc, JsonHelper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void log(String action, String entityName, String recordId, Map<String, Object> details) {
        jdbc.update(
                "INSERT INTO app_audit_log (username, action, entity_name, record_id, details_json) VALUES (?, ?, ?, ?, ?::jsonb)",
                currentUsername(), action, entityName, recordId, json.toJson(details != null ? details : Map.of())
        );
    }

    public static String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return "system";
        }
        return auth.getName();
    }
}
