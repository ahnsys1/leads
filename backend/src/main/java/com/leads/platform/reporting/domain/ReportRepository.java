package com.leads.platform.reporting.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ReportRepository {
    Map<String, Object> loadDashboardKpis();
    List<Map<String, Object>> loadStageBreakdown();
    List<Map<String, Object>> loadRecentAudit(int limit);
    Optional<Map<String, Object>> findReportDefinition(String reportCode);
    List<Map<String, Object>> executeAggregation(String table, String groupByColumn, String aggExpression);
}
