package com.leads.platform.workflow;

import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.JsonHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

@Service
public class WorkflowEngineService {
    private static final Logger log = LoggerFactory.getLogger(WorkflowEngineService.class);

    private final JdbcTemplate jdbc;
    private final JsonHelper json;

    public WorkflowEngineService(JdbcTemplate jdbc, JsonHelper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void execute(String entityName,
                        String triggerEvent,
                        String recordId,
                        Map<String, Object> recordData,
                        String tableName) {
        List<Map<String, Object>> workflows = jdbc.queryForList(
                "SELECT id::text, workflow_code AS \"workflowCode\", name, conditions_json::text AS \"conditionsJson\", " +
                        "       actions_json::text AS \"actionsJson\" " +
                        "FROM meta_workflows " +
                        "WHERE entity_name = ? AND trigger_event = ? AND active = TRUE AND status = 'PUBLISHED'",
                entityName, triggerEvent
        );

        for (Map<String, Object> wf : workflows) {
            String wfId = String.valueOf(wf.get("id"));
            String wfCode = String.valueOf(wf.get("workflowCode"));
            try {
                List<Map<String, Object>> conditions = json.toMapList(String.valueOf(wf.get("conditionsJson")));
                if (!matchesAll(conditions, recordData)) {
                    logExecution(wfId, wfCode, entityName, recordId, triggerEvent, "SKIPPED", "Podmínky nebyly splněny", Map.of());
                    continue;
                }

                List<Map<String, Object>> actions = json.toMapList(String.valueOf(wf.get("actionsJson")));
                List<String> executed = new ArrayList<>();
                for (Map<String, Object> action : actions) {
                    String type = String.valueOf(action.getOrDefault("type", "")).toUpperCase();
                    switch (type) {
                        case "SET_FIELD" -> {
                            String field = String.valueOf(action.get("field")).replaceAll("[^a-z0-9_]", "");
                            String rawValue = renderTemplate(String.valueOf(action.getOrDefault("value", "")), recordData);
                            if (!field.isBlank() && recordId != null) {
                                Object typedValue = coerceFieldValue(entityName, field, rawValue);
                                jdbc.update(
                                        "UPDATE " + tableName + " SET " + field + " = ?, updated_at = NOW() WHERE id = ?::uuid",
                                        typedValue, recordId
                                );
                                recordData.put(field, typedValue);
                                executed.add("SET_FIELD " + field + "=" + rawValue);
                            }
                        }
                        case "CREATE_ACTIVITY" -> {
                            String subject = renderTemplate(String.valueOf(action.getOrDefault("subject", "Následný úkol")), recordData);
                            String actType = String.valueOf(action.getOrDefault("activityType", "TASK"));
                            String status = String.valueOf(action.getOrDefault("status", "PLANNED"));
                            int offset = action.get("daysOffset") instanceof Number n ? n.intValue() : 1;
                            LocalDate due = LocalDate.now().plusDays(offset);
                            String owner = recordData.get("owner_username") != null
                                    ? String.valueOf(recordData.get("owner_username"))
                                    : AuditLogService.currentUsername();
                            UUID leadId = "lead".equals(entityName) && recordId != null ? UUID.fromString(recordId) : null;
                            UUID oppId = "opportunity".equals(entityName) && recordId != null ? UUID.fromString(recordId) : null;
                            UUID accId = "account".equals(entityName) && recordId != null ? UUID.fromString(recordId) : null;
                            jdbc.update(
                                    "INSERT INTO activities (subject, activity_type, status, due_date, lead_id, opportunity_id, account_id, owner_username, description) " +
                                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                    subject, actType, status, due, leadId, oppId, accId, owner,
                                    "Vytvořeno automaticky workflow: " + wfCode
                            );
                            executed.add("CREATE_ACTIVITY '" + subject + "'");
                        }
                        case "LOG_EVENT" -> {
                            String msg = renderTemplate(String.valueOf(action.getOrDefault("message", "Workflow event")), recordData);
                            executed.add("LOG_EVENT: " + msg);
                        }
                        default -> executed.add("IGNORED_ACTION: " + type);
                    }
                }
                logExecution(wfId, wfCode, entityName, recordId, triggerEvent, "SUCCESS",
                        String.join("; ", executed), Map.of("actions", executed));
            } catch (Exception e) {
                log.warn("Workflow {} failed: {}", wfCode, e.getMessage());
                logExecution(wfId, wfCode, entityName, recordId, triggerEvent, "FAILED", e.getMessage(), Map.of());
            }
        }
    }

    public List<Map<String, Object>> listExecutions(int limit) {
        return jdbc.queryForList(
                "SELECT id::text, workflow_code AS \"workflowCode\", entity_name AS \"entityName\", " +
                        "       record_id AS \"recordId\", trigger_event AS \"triggerEvent\", " +
                        "       status, message, executed_at AS \"executedAt\" " +
                        "FROM workflow_executions ORDER BY executed_at DESC LIMIT ?",
                Math.min(Math.max(limit, 1), 200)
        );
    }

    private boolean matchesAll(List<Map<String, Object>> conditions, Map<String, Object> data) {
        if (conditions == null || conditions.isEmpty()) return true;
        for (Map<String, Object> c : conditions) {
            String field = String.valueOf(c.getOrDefault("field", ""));
            String op = String.valueOf(c.getOrDefault("operator", "EQUALS")).toUpperCase();
            String expected = c.get("value") != null ? String.valueOf(c.get("value")) : "";
            Object actualObj = data.get(field);
            String actual = actualObj != null ? String.valueOf(actualObj) : "";

            boolean ok = switch (op) {
                case "EQUALS" -> actual.equalsIgnoreCase(expected);
                case "NOT_EQUALS" -> !actual.equalsIgnoreCase(expected);
                case "CONTAINS" -> actual.toLowerCase().contains(expected.toLowerCase());
                case "IS_EMPTY" -> actual.isBlank();
                case "NOT_EMPTY" -> !actual.isBlank();
                case "GT" -> compareNum(actual, expected) > 0;
                case "GTE" -> compareNum(actual, expected) >= 0;
                case "LT" -> compareNum(actual, expected) < 0;
                case "LTE" -> compareNum(actual, expected) <= 0;
                default -> true;
            };
            if (!ok) return false;
        }
        return true;
    }

    private int compareNum(String a, String b) {
        try {
            return Double.compare(Double.parseDouble(a), Double.parseDouble(b));
        } catch (NumberFormatException e) {
            return a.compareToIgnoreCase(b);
        }
    }

    private String renderTemplate(String tpl, Map<String, Object> data) {
        if (tpl == null) return "";
        String res = tpl;
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            String val = entry.getValue() != null ? String.valueOf(entry.getValue()) : "";
            res = res.replace("{{" + entry.getKey() + "}}", val);
        }
        return res;
    }

    private Object coerceFieldValue(String entityName, String fieldName, String rawValue) {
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

    private void logExecution(String wfId, String wfCode, String entityName, String recordId,
                              String trigger, String status, String msg, Map<String, Object> details) {
        jdbc.update(
                "INSERT INTO workflow_executions (workflow_id, workflow_code, entity_name, record_id, trigger_event, status, message, details_json) " +
                        "VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?::jsonb)",
                wfId, wfCode, entityName, recordId, trigger, status, msg, json.toJson(details)
        );
    }
}
