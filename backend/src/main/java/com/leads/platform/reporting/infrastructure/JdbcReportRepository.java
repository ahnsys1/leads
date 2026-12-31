package com.leads.platform.reporting.infrastructure;

import com.leads.platform.reporting.domain.ReportRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class JdbcReportRepository implements ReportRepository {
    private final JdbcTemplate jdbc;

    public JdbcReportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, Object> loadDashboardKpis() {
        Integer totalLeads = jdbc.queryForObject("SELECT COUNT(*) FROM leads", Integer.class);
        Integer openLeads = jdbc.queryForObject("SELECT COUNT(*) FROM leads WHERE converted = FALSE AND status <> 'DISQUALIFIED'", Integer.class);
        Integer convertedLeads = jdbc.queryForObject("SELECT COUNT(*) FROM leads WHERE converted = TRUE", Integer.class);
        Integer totalOpps = jdbc.queryForObject("SELECT COUNT(*) FROM opportunities", Integer.class);
        BigDecimal pipelineValue = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM opportunities WHERE stage_code NOT IN ('WON', 'LOST')",
                BigDecimal.class
        );
        BigDecimal weightedPipeline = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount * probability / 100.0), 0) FROM opportunities WHERE stage_code NOT IN ('WON', 'LOST')",
                BigDecimal.class
        );
        BigDecimal wonValue = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM opportunities WHERE stage_code = 'WON'",
                BigDecimal.class
        );
        Integer plannedActivities = jdbc.queryForObject(
                "SELECT COUNT(*) FROM activities WHERE status = 'PLANNED'",
                Integer.class
        );

        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("totalLeads", totalLeads != null ? totalLeads : 0);
        kpis.put("openLeads", openLeads != null ? openLeads : 0);
        kpis.put("convertedLeads", convertedLeads != null ? convertedLeads : 0);
        kpis.put("totalOpportunities", totalOpps != null ? totalOpps : 0);
        kpis.put("pipelineValue", pipelineValue != null ? pipelineValue : BigDecimal.ZERO);
        kpis.put("weightedPipeline", weightedPipeline != null ? weightedPipeline : BigDecimal.ZERO);
        kpis.put("wonValue", wonValue != null ? wonValue : BigDecimal.ZERO);
        kpis.put("plannedActivities", plannedActivities != null ? plannedActivities : 0);
        return kpis;
    }

    @Override
    public List<Map<String, Object>> loadStageBreakdown() {
        return jdbc.queryForList(
                "SELECT ps.code, ps.name, ps.color, ps.probability, ps.sort_order AS \"sortOrder\", " +
                        "       COUNT(o.id) AS count, COALESCE(SUM(o.amount), 0) AS value " +
                        "FROM pipeline_stages ps " +
                        "LEFT JOIN opportunities o ON o.stage_code = ps.code " +
                        "GROUP BY ps.code, ps.name, ps.color, ps.probability, ps.sort_order " +
                        "ORDER BY ps.sort_order"
        );
    }

    @Override
    public List<Map<String, Object>> loadRecentAudit(int limit) {
        return jdbc.queryForList(
                "SELECT username, action, entity_name AS \"entityName\", record_id AS \"recordId\", created_at AS \"createdAt\" " +
                        "FROM app_audit_log ORDER BY created_at DESC LIMIT ?",
                limit
        );
    }

    @Override
    public Optional<Map<String, Object>> findReportDefinition(String reportCode) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT report_code AS \"reportCode\", name, description, entity_name AS \"entityName\", " +
                        "       chart_type AS \"chartType\", group_by_field AS \"groupByField\", " +
                        "       metric_type AS \"metricType\", metric_field AS \"metricField\" " +
                        "FROM meta_reports WHERE report_code = ?",
                reportCode
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public List<Map<String, Object>> executeAggregation(String table, String groupByColumn, String aggExpression) {
        if (groupByColumn == null || groupByColumn.isBlank()) {
            return jdbc.queryForList("SELECT 'Celkem' AS label, " + aggExpression + " AS value FROM " + table);
        }
        return jdbc.queryForList(
                "SELECT COALESCE(CAST(" + groupByColumn + " AS TEXT), '(prázdné)') AS label, " +
                        aggExpression + " AS value " +
                        "FROM " + table + " GROUP BY " + groupByColumn + " ORDER BY value DESC"
        );
    }
}
