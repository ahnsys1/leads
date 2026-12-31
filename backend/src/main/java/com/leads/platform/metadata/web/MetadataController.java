package com.leads.platform.metadata.web;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.metadata.application.MetadataApplicationService;
import com.leads.platform.metadata.application.VersionService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/metadata")
public class MetadataController {
    private final MetadataApplicationService meta;
    private final VersionService versions;
    private final PermissionService perms;

    public MetadataController(MetadataApplicationService meta, VersionService versions, PermissionService perms) {
        this.meta = meta;
        this.versions = versions;
        this.perms = perms;
    }

    // ---- Entities ----
    @GetMapping("/entities")
    public List<Map<String, Object>> listEntities() {
        return meta.listEntities();
    }

    @GetMapping("/entities/{entityName}")
    public Map<String, Object> getEntity(@PathVariable String entityName) {
        return meta.getEntityBundle(entityName);
    }

    @PostMapping("/entities")
    public Map<String, Object> createEntity(@RequestBody Map<String, Object> body) {
        perms.require("schema_designer", PermissionService.Action.CREATE);
        return meta.createEntity(body);
    }

    @PutMapping("/entities/{entityName}")
    public Map<String, Object> updateEntity(@PathVariable String entityName, @RequestBody Map<String, Object> body) {
        perms.require("schema_designer", PermissionService.Action.UPDATE);
        return meta.updateEntity(entityName, body);
    }

    @DeleteMapping("/entities/{entityName}")
    public Map<String, Object> deleteEntity(@PathVariable String entityName,
                                            @RequestParam(defaultValue = "false") boolean dropTable) {
        perms.require("schema_designer", PermissionService.Action.DELETE);
        return meta.deleteEntity(entityName, dropTable);
    }

    @PostMapping("/entities/{entityName}/fields")
    public Map<String, Object> saveField(@PathVariable String entityName, @RequestBody Map<String, Object> body) {
        perms.require("schema_designer", PermissionService.Action.UPDATE);
        return meta.saveEntityField(entityName, body);
    }

    @DeleteMapping("/entities/{entityName}/fields/{fieldId}")
    public Map<String, Object> deleteField(@PathVariable String entityName, @PathVariable String fieldId) {
        perms.require("schema_designer", PermissionService.Action.DELETE);
        return meta.deleteEntityField(entityName, fieldId);
    }

    @PostMapping("/relations")
    public Map<String, Object> createRelation(@RequestBody Map<String, Object> body) {
        perms.require("schema_designer", PermissionService.Action.CREATE);
        return meta.createRelation(body);
    }

    @DeleteMapping("/relations/{relationId}")
    public Map<String, Object> deleteRelation(@PathVariable String relationId) {
        perms.require("schema_designer", PermissionService.Action.DELETE);
        return meta.deleteRelation(relationId);
    }

    @PostMapping("/entities/{entityName}/validations")
    public Map<String, Object> saveValidation(@PathVariable String entityName, @RequestBody Map<String, Object> body) {
        perms.require("schema_designer", PermissionService.Action.UPDATE);
        return meta.saveValidationRule(entityName, body);
    }

    @DeleteMapping("/entities/{entityName}/validations/{ruleId}")
    public Map<String, Object> deleteValidation(@PathVariable String entityName, @PathVariable String ruleId) {
        perms.require("schema_designer", PermissionService.Action.DELETE);
        return meta.deleteValidationRule(entityName, ruleId);
    }

    @PostMapping("/entities/{entityName}/deploy")
    public Map<String, Object> deployEntity(@PathVariable String entityName,
                                            @RequestBody(required = false) Map<String, Object> body) {
        perms.require("schema_designer", PermissionService.Action.UPDATE);
        String summary = body != null && body.get("summary") != null ? String.valueOf(body.get("summary")) : null;
        return meta.deployAndPublishEntity(entityName, summary);
    }

    // ---- Forms ----
    @GetMapping("/forms")
    public List<Map<String, Object>> listForms(@RequestParam(required = false) String entityName) {
        return meta.listForms(entityName);
    }

    @PostMapping("/forms")
    public Map<String, Object> saveForm(@RequestBody Map<String, Object> body,
                                        @RequestParam(defaultValue = "true") boolean publish) {
        perms.require("form_designer", PermissionService.Action.UPDATE);
        return meta.saveForm(body, publish);
    }

    // ---- Workflows ----
    @GetMapping("/workflows")
    public List<Map<String, Object>> listWorkflows() {
        return meta.listWorkflows();
    }

    @PostMapping("/workflows")
    public Map<String, Object> saveWorkflow(@RequestBody Map<String, Object> body,
                                            @RequestParam(defaultValue = "true") boolean publish) {
        perms.require("workflow_designer", PermissionService.Action.UPDATE);
        return meta.saveWorkflow(body, publish);
    }

    // ---- Reports ----
    @GetMapping("/reports")
    public List<Map<String, Object>> listReports() {
        return meta.listReports();
    }

    @PostMapping("/reports")
    public Map<String, Object> saveReport(@RequestBody Map<String, Object> body,
                                          @RequestParam(defaultValue = "true") boolean publish) {
        perms.require("report_designer", PermissionService.Action.UPDATE);
        return meta.saveReport(body, publish);
    }

    // ---- Screens (All screen customization) ----
    @GetMapping("/screens")
    public List<Map<String, Object>> listScreens(@RequestParam(required = false) String screenType) {
        return meta.listScreens(screenType);
    }

    @GetMapping("/screens/{screenCode}")
    public Map<String, Object> getScreen(@PathVariable String screenCode) {
        return meta.getScreen(screenCode);
    }

    @PostMapping("/screens")
    public Map<String, Object> saveScreen(@RequestBody Map<String, Object> body,
                                          @RequestParam(defaultValue = "true") boolean publish) {
        perms.require("screen_designer", PermissionService.Action.UPDATE);
        return meta.saveScreen(body, publish);
    }

    // ---- Versions & Deployments ----
    @GetMapping("/versions")
    public List<Map<String, Object>> listVersions(@RequestParam String artifactType,
                                                  @RequestParam(required = false) String artifactKey) {
        return versions.listVersions(artifactType.toUpperCase(), artifactKey);
    }

    @PostMapping("/versions/{versionId}/apply")
    public Map<String, Object> applyVersion(@PathVariable String versionId) {
        perms.require("deployments", PermissionService.Action.UPDATE);
        return meta.applyVersion(versionId);
    }

    @GetMapping("/deployments")
    public List<Map<String, Object>> listDeployments() {
        return versions.listDeployments();
    }

    @GetMapping("/bundle/export")
    public Map<String, Object> exportBundle() {
        perms.require("deployments", PermissionService.Action.READ);
        return meta.exportBundle();
    }

    @PostMapping("/bundle/import")
    public Map<String, Object> importBundle(@RequestBody Map<String, Object> bundle) {
        perms.require("deployments", PermissionService.Action.CREATE);
        return meta.importAndDeployBundle(bundle);
    }
}
