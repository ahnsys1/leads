package com.leads.platform.reporting;

import com.leads.platform.auth.PermissionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportService reports;
    private final PermissionService perms;

    public ReportController(ReportService reports, PermissionService perms) {
        this.reports = reports;
        this.perms = perms;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        perms.require("dashboard", PermissionService.Action.READ);
        return reports.dashboardSummary();
    }

    @GetMapping("/run/{reportCode}")
    public Map<String, Object> run(@PathVariable String reportCode) {
        perms.require("reports", PermissionService.Action.READ);
        return reports.runReport(reportCode);
    }
}
