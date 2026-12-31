package com.leads.platform.workflow.application;

import com.leads.platform.common.events.RecordChangedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;

@Component
public class WorkflowEventListener {
    private final WorkflowApplicationService workflowEngine;

    public WorkflowEventListener(WorkflowApplicationService workflowEngine) {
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
