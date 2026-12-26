package com.leads.platform.reporting;

import com.leads.platform.common.ApiException;
import com.leads.platform.metadata.service.MetadataService;
import com.leads.platform.metadata.service.SchemaDeployerService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

@Service
public class ReportService {
    private final JdbcTemplate jdbc;
    private final MetadataService meta;
    private final SchemaDeployerService deployer;

    public ReportService(JdbcTemplate jdbc, MetadataService meta, SchemaDeployerService deployer) {
        this.jdbc = jdbc;
        this.meta = meta;
        this.deployer = deployer;
    }

    public Map<String, Object> dashboardSummary() {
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

        List<Map<String, Object>> stageBreakdown = jdbc.queryForList(
                "SELECT ps.code, ps.name, ps.color, ps.probability, ps.sort_order AS \"sortOrder\", " +
                        "       COUNT(o.id) AS count, COALESCE(SUM(o.amount), 0) AS value " +
                        "FROM pipeline_stages ps " +
                        "LEFT JOIN opportunities o ON o.stage_code = ps.code " +
                        "GROUP BY ps.code, ps.name, ps.color, ps.probability, ps.sort_order " +
                        "ORDER BY ps.sort_order"
        );

        List<Map<String, Object>> recentAudit = jdbc.queryForList(
                "SELECT username, action, entity_name AS \"entityName\", record_id AS \"recordId\", created_at AS \"createdAt\" " +
                        "FROM app_audit_log ORDER BY created_at DESC LIMIT 10"
        );

        return Map.of(
                "kpis", kpis,
                "stageBreakdown", stageBreakdown,
                "recentAudit", recentAudit
        );
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> runReport(String reportCode) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT report_code AS \"reportCode\", name, description, entity_name AS \"entityName\", " +
                        "       chart_type AS \"chartType\", group_by_field AS \"groupByField\", " +
                        "       metric_type AS \"metricType\", metric_field AS \"metricField\" " +
                        "FROM meta_reports WHERE report_code = ?",
                reportCode
        );
        if (rows.isEmpty()) throw ApiException.notFound("Report '" + reportCode + "' nebyl nalezen.");
        Map<String, Object> def = rows.get(0);

        String entityName = String.valueOf(def.get("entityName"));
        Map<String, Object> bundle = meta.getEntityBundle(entityName);
        String table = deployer.sanitizeIdent(String.valueOf(bundle.get("tableName")), "tableName");
        Set<String> allowedCols = new HashSet<>();
        for (Map<String, Object> f : (List<Map<String, Object>>) bundle.get("fields")) {
            allowedCols.add(deployer.sanitizeIdent(String.valueOf(f.get("columnName")), "columnName"));
        }

        String groupBy = def.get("groupByField") != null ? String.valueOf(def.get("groupByField")) : "";
        if (!groupBy.isBlank() && !allowedCols.contains(groupBy)) {
            throw ApiException.badRequest("Neplatné pole pro seskupení: " + groupBy);
        }

        String metricType = String.valueOf(def.getOrDefault("metricType", "COUNT")).toUpperCase();
        String metricField = def.get("metricField") != null ? String.valueOf(def.get("metricField")) : "";
        String aggExpr;
        if ("SUM".equals(metricType) && allowedCols.contains(metricField)) {
            aggExpr = "COALESCE(SUM(" + metricField + "), 0)";
        } else if ("AVG".equals(metricType) && allowedCols.contains(metricField)) {
            aggExpr = "COALESCE(AVG(" + metricField + "), 0)";
        } else {
            aggExpr = "COUNT(*)";
        }

        List<Map<String, Object>> series;
        if (groupBy.isBlank()) {
            series = jdbc.queryForList("SELECT 'Celkem' AS label, " + aggExpr + " AS value FROM " + table);
        } else {
            series = jdbc.queryForList(
                    "SELECT COALESCE(CAST(" + groupBy + " AS TEXT), '(prázdné)') AS label, " +
                            aggExpr + " AS value " +
                            "FROM " + table + " GROUP BY " + groupBy + " ORDER BY value DESC"
            );
        }

        Map<String, Object> out = new LinkedHashMap<>(def);
        out.put("series", series);
        return out;
    }
}
