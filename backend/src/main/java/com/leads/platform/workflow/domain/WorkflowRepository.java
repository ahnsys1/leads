package com.leads.platform.workflow.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface WorkflowRepository {
    List<WorkflowDefinition> findActive(String entityName, String triggerEvent);

    Object coerceFieldValue(String entityName, String fieldName, String rawValue);

    void updateField(String tableName, String fieldName, Object value, String recordId);

    void createActivity(String subject, String activityType, String status, LocalDate dueDate,
                        UUID leadId, UUID opportunityId, UUID accountId, String owner, String description);

    void saveExecution(String workflowId, String workflowCode, String entityName, String recordId,
                       String trigger, String status, String message, Map<String, Object> details);

    List<Map<String, Object>> listExecutions(int limit);
}
