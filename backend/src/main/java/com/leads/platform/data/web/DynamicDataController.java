package com.leads.platform.data.web;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.data.application.DynamicDataService;
import com.leads.platform.data.application.LeadConversionService;
import com.leads.platform.metadata.application.MetadataApplicationService;
import com.leads.platform.workflow.application.WorkflowApplicationService;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class DynamicDataController {
    private final DynamicDataService data;
    private final LeadConversionService conversion;
    private final MetadataApplicationService meta;
    private final PermissionService perms;
    private final WorkflowApplicationService workflows;

    public DynamicDataController(DynamicDataService data,
                                 LeadConversionService conversion,
                                 MetadataApplicationService meta,
                                 PermissionService perms,
                                 WorkflowApplicationService workflows) {
        this.data = data;
        this.conversion = conversion;
        this.meta = meta;
        this.perms = perms;
        this.workflows = workflows;
    }

    @GetMapping("/data/{entityName}")
    public Map<String, Object> list(@PathVariable String entityName,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "50") int size,
                                    @RequestParam(required = false) String search,
                                    @RequestParam(required = false) String searchFields,
                                    @RequestParam(required = false) String sortBy,
                                    @RequestParam(defaultValue = "desc") String sortDir,
                                    @RequestParam Map<String, String> allParams) {
        perms.require(resolveModule(entityName), PermissionService.Action.LIST);
        Map<String, String> filters = new LinkedHashMap<>();
        allParams.forEach((k, v) -> {
            if (k.startsWith("filter.")) filters.put(k.substring(7), v);
        });
        return data.list(entityName, page, size, search, searchFields, sortBy, sortDir, filters);
    }

    @GetMapping("/data/{entityName}/lookup")
    public List<Map<String, Object>> lookup(@PathVariable String entityName,
                                            @RequestParam(required = false) String search,
                                            @RequestParam(required = false) String includeId) {
        return data.lookup(entityName, search, includeId);
    }

    @GetMapping("/data/{entityName}/{id}")
    public Map<String, Object> get(@PathVariable String entityName, @PathVariable String id) {
        perms.require(resolveModule(entityName), PermissionService.Action.READ);
        return data.getById(entityName, id);
    }

    @GetMapping("/data/{entityName}/{id}/relations/{relationName}")
    public Map<String, Object> getManyToMany(@PathVariable String entityName,
                                             @PathVariable String id,
                                             @PathVariable String relationName) {
        perms.require(resolveModule(entityName), PermissionService.Action.READ);
        return data.getManyToManyLinks(entityName, id, relationName);
    }

    @PutMapping("/data/{entityName}/{id}/relations/{relationName}")
    @SuppressWarnings("unchecked")
    public Map<String, Object> updateManyToMany(@PathVariable String entityName,
                                                @PathVariable String id,
                                                @PathVariable String relationName,
                                                @RequestBody Map<String, Object> body) {
        perms.require(resolveModule(entityName), PermissionService.Action.UPDATE);
        List<String> targetIds = body != null && body.get("targetIds") instanceof List<?> list
                ? list.stream().filter(java.util.Objects::nonNull).map(String::valueOf).toList()
                : List.of();
        return data.updateManyToManyLinks(entityName, id, relationName, targetIds);
    }

    @PostMapping("/data/{entityName}")
    public Map<String, Object> create(@PathVariable String entityName, @RequestBody Map<String, Object> body) {
        perms.require(resolveModule(entityName), PermissionService.Action.CREATE);
        return data.create(entityName, body);
    }

    @PutMapping("/data/{entityName}/{id}")
    public Map<String, Object> update(@PathVariable String entityName,
                                      @PathVariable String id,
                                      @RequestBody Map<String, Object> body) {
        perms.require(resolveModule(entityName), PermissionService.Action.UPDATE);
        return data.update(entityName, id, body);
    }

    @DeleteMapping("/data/{entityName}/{id}")
    public Map<String, Object> delete(@PathVariable String entityName, @PathVariable String id) {
        perms.require(resolveModule(entityName), PermissionService.Action.DELETE);
        return data.delete(entityName, id);
    }

    @PostMapping("/leads/{leadId}/convert")
    public Map<String, Object> convertLead(@PathVariable String leadId,
                                           @RequestBody(required = false) Map<String, Object> options) {
        perms.require("leads", PermissionService.Action.UPDATE);
        perms.require("opportunities", PermissionService.Action.CREATE);
        return conversion.convertLead(leadId, options);
    }

    @GetMapping("/workflows/executions")
    public List<Map<String, Object>> listWorkflowExecutions(@RequestParam(defaultValue = "50") int limit) {
        return workflows.listExecutions(limit);
    }

    private String resolveModule(String entityName) {
        Map<String, Object> row = meta.getEntityRow(entityName);
        Object mod = row.get("moduleCode");
        return mod != null && !String.valueOf(mod).isBlank() ? String.valueOf(mod) : entityName;
    }
}
