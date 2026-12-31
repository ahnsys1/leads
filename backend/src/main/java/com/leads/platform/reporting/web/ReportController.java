package com.leads.platform.reporting.web;

import com.leads.platform.reporting.application.ReportApplicationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportApplicationService reportService;

    public ReportController(ReportApplicationService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        return reportService.dashboardSummary();
    }

    @GetMapping("/run/{reportCode}")
    public Map<String, Object> run(@PathVariable String reportCode) {
        return reportService.runReport(reportCode);
    }
}
