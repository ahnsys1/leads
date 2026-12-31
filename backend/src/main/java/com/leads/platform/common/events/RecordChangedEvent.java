package com.leads.platform.common.events;

import java.time.Instant;
import java.util.Map;

public record RecordChangedEvent(
        String entityName,
        String triggerEvent,
        String recordId,
        Map<String, Object> recordData,
        String tableName,
        Instant occurredAt
) {
    public static RecordChangedEvent of(String entityName,
                                        String triggerEvent,
                                        String recordId,
                                        Map<String, Object> recordData,
                                        String tableName) {
        return new RecordChangedEvent(entityName, triggerEvent, recordId, recordData, tableName, Instant.now());
    }
}
