package com.leads.platform.workflow;

import com.leads.platform.common.events.RecordChangedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;

@Component
public class WorkflowEventListener {
    private final WorkflowEngineService workflowEngine;

    public WorkflowEventListener(WorkflowEngineService workflowEngine) {
        this.workflowEngine = workflowEngine;
    }

    @EventListener
    public void onRecordChanged(RecordChangedEvent event) {
        workflowEngine.execute(
                event.entityName(),
                event.triggerEvent(),
                event.recordId(),
                new LinkedHashMap<>(event.recordData()),
                event.tableName()
        );
    }
}
