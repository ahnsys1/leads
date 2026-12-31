package com.leads.platform.workflow.domain;

public record WorkflowDefinition(
        String id,
        String code,
        String conditionsJson,
        String actionsJson
) {
}
