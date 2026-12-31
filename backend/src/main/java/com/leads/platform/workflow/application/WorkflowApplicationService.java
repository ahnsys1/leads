package com.leads.platform.workflow.application;

import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.JsonHelper;
import com.leads.platform.workflow.domain.WorkflowDefinition;
import com.leads.platform.workflow.domain.WorkflowRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

@Service
public class WorkflowApplicationService {
    private static final Logger log = LoggerFactory.getLogger(WorkflowApplicationService.class);

    private final WorkflowRepository workflows;
    private final JsonHelper json;

    public WorkflowApplicationService(WorkflowRepository workflows, JsonHelper json) {
        this.workflows = workflows;
        this.json = json;
    }

    public void execute(String entityName,
                        String triggerEvent,
                        String recordId,
                        Map<String, Object> recordData,
                        String tableName) {
        for (WorkflowDefinition workflow : workflows.findActive(entityName, triggerEvent)) {
            String wfId = workflow.id();
            String wfCode = workflow.code();
            try {
                List<Map<String, Object>> conditions = json.toMapList(workflow.conditionsJson());
                if (!matchesAll(conditions, recordData)) {
                    logExecution(wfId, wfCode, entityName, recordId, triggerEvent, "SKIPPED", "Podmínky nebyly splněny", Map.of());
                    continue;
                }

                List<Map<String, Object>> actions = json.toMapList(workflow.actionsJson());
                List<String> executed = new ArrayList<>();
                for (Map<String, Object> action : actions) {
                    String type = String.valueOf(action.getOrDefault("type", "")).toUpperCase();
                    switch (type) {
                        case "SET_FIELD" -> {
                            String field = String.valueOf(action.get("field")).replaceAll("[^a-z0-9_]", "");
                            String rawValue = renderTemplate(String.valueOf(action.getOrDefault("value", "")), recordData);
                            if (!field.isBlank() && recordId != null) {
                                Object typedValue = workflows.coerceFieldValue(entityName, field, rawValue);
                                workflows.updateField(tableName, field, typedValue, recordId);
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
                            workflows.createActivity(subject, actType, status, due, leadId, oppId, accId, owner,
                                    "Vytvořeno automaticky workflow: " + wfCode);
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
        return workflows.listExecutions(limit);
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

    private void logExecution(String wfId, String wfCode, String entityName, String recordId,
                              String trigger, String status, String msg, Map<String, Object> details) {
        workflows.saveExecution(wfId, wfCode, entityName, recordId, trigger, status, msg, details);
    }
}
