package com.leads.platform.common;

import com.leads.platform.common.domain.AuditLogRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class AuditLogService {
    private final AuditLogRepository repository;
    private final JsonHelper json;

    public AuditLogService(AuditLogRepository repository, JsonHelper json) {
        this.repository = repository;
        this.json = json;
    }

    public void log(String action, String entityName, String recordId, Map<String, Object> details) {
        repository.save(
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
