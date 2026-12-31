package com.leads.platform.workflow.infrastructure;

import com.leads.platform.common.JsonHelper;
import com.leads.platform.workflow.domain.WorkflowDefinition;
import com.leads.platform.workflow.domain.WorkflowRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class JdbcWorkflowRepository implements WorkflowRepository {
    private final JdbcTemplate jdbc;
    private final JsonHelper json;

    public JdbcWorkflowRepository(JdbcTemplate jdbc, JsonHelper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<WorkflowDefinition> findActive(String entityName, String triggerEvent) {
        return jdbc.query(
                "SELECT id::text, workflow_code, conditions_json::text, actions_json::text " +
                        "FROM meta_workflows " +
                        "WHERE entity_name = ? AND trigger_event = ? AND active = TRUE AND status = 'PUBLISHED'",
                (rs, rowNum) -> new WorkflowDefinition(
                        rs.getString("id"),
                        rs.getString("workflow_code"),
                        rs.getString("conditions_json"),
                        rs.getString("actions_json")
                ),
                entityName, triggerEvent
        );
    }

    @Override
    public Object coerceFieldValue(String entityName, String fieldName, String rawValue) {
        if (rawValue == null) return null;
        String trimmed = rawValue.trim();
        List<String> types = jdbc.queryForList(
                "SELECT f.data_type FROM meta_fields f " +
                        "JOIN meta_entities e ON e.id = f.entity_id " +
                        "WHERE e.entity_name = ? AND (f.field_name = ? OR f.column_name = ?) LIMIT 1",
                String.class, entityName, fieldName, fieldName
        );
        String dataType = types.isEmpty() ? "STRING" : String.valueOf(types.get(0)).toUpperCase();
        if (trimmed.isEmpty() && !"STRING".equals(dataType) && !"TEXT".equals(dataType)) {
            return null;
        }
        return switch (dataType) {
            case "INTEGER" -> Integer.parseInt(trimmed);
            case "BIGINT" -> Long.parseLong(trimmed);
            case "DECIMAL" -> new java.math.BigDecimal(trimmed);
            case "BOOLEAN" -> "true".equalsIgnoreCase(trimmed) || "1".equals(trimmed);
            case "DATE" -> java.sql.Date.valueOf(LocalDate.parse(trimmed.length() >= 10 ? trimmed.substring(0, 10) : trimmed));
            case "UUID_REF" -> UUID.fromString(trimmed);
            default -> rawValue;
        };
    }

    @Override
    public void updateField(String tableName, String fieldName, Object value, String recordId) {
        jdbc.update(
                "UPDATE " + tableName + " SET " + fieldName + " = ?, updated_at = NOW() WHERE id = ?::uuid",
                value, recordId
        );
    }

    @Override
    public void createActivity(String subject, String activityType, String status, LocalDate dueDate,
                               UUID leadId, UUID opportunityId, UUID accountId, String owner, String description) {
        jdbc.update(
                "INSERT INTO activities (subject, activity_type, status, due_date, lead_id, opportunity_id, account_id, owner_username, description) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                subject, activityType, status, dueDate, leadId, opportunityId, accountId, owner, description
        );
    }

    @Override
    public void saveExecution(String workflowId, String workflowCode, String entityName, String recordId,
                              String trigger, String status, String message, Map<String, Object> details) {
        jdbc.update(
                "INSERT INTO workflow_executions (workflow_id, workflow_code, entity_name, record_id, trigger_event, status, message, details_json) " +
                        "VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?::jsonb)",
                workflowId, workflowCode, entityName, recordId, trigger, status, message, json.toJson(details)
        );
    }

    @Override
    public List<Map<String, Object>> listExecutions(int limit) {
        return jdbc.queryForList(
                "SELECT id::text, workflow_code AS \"workflowCode\", entity_name AS \"entityName\", " +
                        "       record_id AS \"recordId\", trigger_event AS \"triggerEvent\", " +
                        "       status, message, executed_at AS \"executedAt\" " +
                        "FROM workflow_executions ORDER BY executed_at DESC LIMIT ?",
                Math.min(Math.max(limit, 1), 200)
        );
    }
}
