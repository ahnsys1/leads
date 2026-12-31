package com.leads.platform.reporting.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.common.ApiException;
import com.leads.platform.metadata.application.MetadataApplicationService;
import com.leads.platform.metadata.domain.SchemaDeployer;
import com.leads.platform.reporting.domain.ReportRepository;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ReportApplicationService {
    private final ReportRepository reports;
    private final MetadataApplicationService meta;
    private final SchemaDeployer deployer;
    private final PermissionService perms;

    public ReportApplicationService(ReportRepository reports,
                                    MetadataApplicationService meta,
                                    SchemaDeployer deployer,
                                    PermissionService perms) {
        this.reports = reports;
        this.meta = meta;
        this.deployer = deployer;
        this.perms = perms;
    }

    public Map<String, Object> dashboardSummary() {
        perms.require("dashboard", PermissionService.Action.READ);
        return Map.of(
                "kpis", reports.loadDashboardKpis(),
                "stageBreakdown", reports.loadStageBreakdown(),
                "recentAudit", reports.loadRecentAudit(10)
        );
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> runReport(String reportCode) {
        perms.require("reports", PermissionService.Action.READ);
        Map<String, Object> def = reports.findReportDefinition(reportCode)
                .orElseThrow(() -> ApiException.notFound("Report '" + reportCode + "' nebyl nalezen."));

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

        List<Map<String, Object>> series = reports.executeAggregation(table, groupBy, aggExpr);
        Map<String, Object> out = new LinkedHashMap<>(def);
        out.put("series", series);
        return out;
    }
}
