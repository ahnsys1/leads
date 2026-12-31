package com.leads.platform.workflow.application;

import com.leads.platform.common.JsonHelper;
import com.leads.platform.workflow.domain.WorkflowDefinition;
import com.leads.platform.workflow.domain.WorkflowRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkflowApplicationServiceTest {
    @Mock
    private WorkflowRepository workflows;

    private final JsonHelper json = new JsonHelper(new ObjectMapper());

    @Test
    void skipsWorkflowWhenConditionDoesNotMatch() {
        WorkflowDefinition def = new WorkflowDefinition(
                "wf-1",
                "high_value_lead",
                "[{\"field\":\"estimated_value\",\"operator\":\"GT\",\"value\":\"1000\"}]",
                "[{\"type\":\"SET_FIELD\",\"field\":\"priority\",\"value\":\"HIGH\"}]"
        );
        when(workflows.findActive("lead", "ON_CREATE")).thenReturn(List.of(def));

        WorkflowApplicationService service = new WorkflowApplicationService(workflows, json);
        Map<String, Object> record = new LinkedHashMap<>(Map.of("estimated_value", 500));

        service.execute("lead", "ON_CREATE", UUID.randomUUID().toString(), record, "leads");

        verify(workflows, never()).updateField(anyString(), anyString(), any(), anyString());
        verify(workflows).saveExecution(
                eq("wf-1"), eq("high_value_lead"), eq("lead"), anyString(),
                eq("ON_CREATE"), eq("SKIPPED"), eq("Podmínky nebyly splněny"), eq(Map.of())
        );
    }

    @Test
    void executesSetFieldAndCreateActivityWhenConditionsMatch() {
        UUID leadId = UUID.randomUUID();
        WorkflowDefinition def = new WorkflowDefinition(
                "wf-2",
                "qualify_lead",
                "[{\"field\":\"status\",\"operator\":\"EQUALS\",\"value\":\"NEW\"}]",
                "[{\"type\":\"SET_FIELD\",\"field\":\"score\",\"value\":\"90\"}," +
                        "{\"type\":\"CREATE_ACTIVITY\",\"subject\":\"Call {{title}}\",\"daysOffset\":2}]"
        );
        when(workflows.findActive("lead", "ON_CREATE")).thenReturn(List.of(def));
        when(workflows.coerceFieldValue("lead", "score", "90")).thenReturn(90);

        WorkflowApplicationService service = new WorkflowApplicationService(workflows, json);
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("status", "NEW");
        record.put("title", "Acme");
        record.put("owner_username", "petr");

        service.execute("lead", "ON_CREATE", leadId.toString(), record, "leads");

        assertEquals(90, record.get("score"));
        verify(workflows).updateField("leads", "score", 90, leadId.toString());
        verify(workflows).createActivity(
                "Call Acme", "TASK", "PLANNED", LocalDate.now().plusDays(2),
                leadId, null, null, "petr", "Vytvořeno automaticky workflow: qualify_lead"
        );
        verify(workflows).saveExecution(
                eq("wf-2"), eq("qualify_lead"), eq("lead"), eq(leadId.toString()),
                eq("ON_CREATE"), eq("SUCCESS"), contains("SET_FIELD score=90"), anyMap()
        );
    }

    @Test
    void logsFailedExecutionWhenActionThrows() {
        WorkflowDefinition def = new WorkflowDefinition(
                "wf-3",
                "broken_wf",
                "[]",
                "[{\"type\":\"SET_FIELD\",\"field\":\"score\",\"value\":\"not-a-number\"}]"
        );
        when(workflows.findActive("lead", "ON_UPDATE")).thenReturn(List.of(def));
        when(workflows.coerceFieldValue("lead", "score", "not-a-number"))
                .thenThrow(new NumberFormatException("Invalid integer"));

        WorkflowApplicationService service = new WorkflowApplicationService(workflows, json);
        service.execute("lead", "ON_UPDATE", UUID.randomUUID().toString(), new LinkedHashMap<>(), "leads");

        verify(workflows).saveExecution(
                eq("wf-3"), eq("broken_wf"), eq("lead"), anyString(),
                eq("ON_UPDATE"), eq("FAILED"), eq("Invalid integer"), eq(Map.of())
        );
    }
}
