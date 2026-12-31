package com.leads.platform.common.domain;

public interface AuditLogRepository {
    void save(String username, String action, String entityName, String recordId, String detailsJson);
}
