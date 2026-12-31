package com.leads.platform.metadata.domain;

import java.util.List;
import java.util.Map;

public interface SchemaDeployer {
    String sanitizeIdent(String raw, String label);

    List<String> deployEntity(Map<String, Object> entity,
                              List<Map<String, Object>> fields,
                              List<Map<String, Object>> relations);
}
