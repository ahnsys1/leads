package com.leads.platform.metadata.application;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.JsonHelper;
import com.leads.platform.metadata.domain.MetadataRepository;
import com.leads.platform.metadata.domain.SchemaDeployer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class MetadataApplicationService {
    private final MetadataRepository repo;
    private final JsonHelper json;
    private final SchemaDeployer deployer;
    private final VersionService versions;
    private final AuditLogService audit;

    public MetadataApplicationService(MetadataRepository repo,
                                      JsonHelper json,
                                      SchemaDeployer deployer,
                                      VersionService versions,
                                      AuditLogService audit) {
        this.repo = repo;
        this.json = json;
        this.deployer = deployer;
        this.versions = versions;
        this.audit = audit;
    }

    // ------------------------------------------------------------------------
    // ENTITIES (TABLES)
    // ------------------------------------------------------------------------
    public List<Map<String, Object>> listEntities() {
        List<Map<String, Object>> entities = repo.listEntities();
        for (Map<String, Object> e : entities) {
            String eid = String.valueOf(e.get("id"));
            e.put("fieldCount", repo.countFields(eid));
            e.put("relationCount", repo.countRelations(eid));
            e.put("validationCount", repo.countValidations(eid));
        }
        return entities;
    }

    public Map<String, Object> getEntityBundle(String entityName) {
        Map<String, Object> rawEntity = repo.findEntityByName(entityName)
                .orElseThrow(() -> ApiException.notFound("Entita '" + entityName + "' nebyla nalezena."));
        Map<String, Object> entity = new LinkedHashMap<>(rawEntity);
        String entityId = String.valueOf(entity.get("id"));

        List<Map<String, Object>> fields = repo.listFields(entityId);
        for (Map<String, Object> f : fields) {
            Object raw = f.remove("enumOptionsJson");
            f.put("enumOptions", raw != null ? json.toList(String.valueOf(raw)) : List.of());
        }

        List<Map<String, Object>> relations = repo.listRelationsByEntityId(entityId);
        List<Map<String, Object>> validations = repo.listValidationRules(entityId);

        List<Map<String, Object>> forms = repo.listFormsByEntityName(entityName);
        for (Map<String, Object> form : forms) {
            form.put("layout", json.toMap(String.valueOf(form.remove("layoutJson"))));
        }

        entity.put("fields", fields);
        entity.put("relations", relations);
        entity.put("validations", validations);
        entity.put("forms", forms);
        return entity;
    }

    @Transactional
    public Map<String, Object> createEntity(Map<String, Object> body) {
        String entityName = deployer.sanitizeIdent(str(body, "entityName"), "entityName");
        String tableName = body.get("tableName") != null && !str(body, "tableName").isBlank()
                ? deployer.sanitizeIdent(str(body, "tableName"), "tableName")
                : entityName + "s";
        String displayName = requireStr(body, "displayName");
        String pluralName = body.get("pluralName") != null && !str(body, "pluralName").isBlank()
                ? str(body, "pluralName") : displayName;
        String description = str(body, "description");
        String icon = body.get("icon") != null ? str(body, "icon") : "database";
        String displayField = body.get("displayField") != null && !str(body, "displayField").isBlank()
                ? deployer.sanitizeIdent(str(body, "displayField"), "displayField") : "name";
        String moduleCode = entityName;

        UUID entityId = repo.insertEntity(
                entityName, tableName, displayName, pluralName, description,
                moduleCode, icon, displayField, AuditLogService.currentUsername()
        );

        // Ensure a default display field exists if caller didn't supply fields
        List<Map<String, Object>> fields = asMapList(body.get("fields"));
        if (fields.isEmpty()) {
            repo.insertDefaultDisplayField(entityId, displayField);
            repo.insertValidationRule(entityId, displayField, "REQUIRED", null, "Toto pole je povinné.", true);
        } else {
            replaceFields(entityId.toString(), fields);
        }

        // Automatically create an RBAC module for the new entity and grant ADMIN full permissions
        if (!repo.moduleExists(moduleCode)) {
            repo.createCustomModuleWithAdminPermissions(moduleCode, pluralName, description, icon, entityName);
        }

        // Snapshot v1
        Map<String, Object> bundle = getEntityBundle(entityName);
        createDefaultListScreen(entityName, pluralName, description, bundle);
        versions.createVersion("ENTITY", entityName, bundle, "Vytvoření entity " + displayName, false);
        audit.log("CREATE_ENTITY", "meta_entities", entityId.toString(), Map.of("entityName", entityName, "tableName", tableName));
        return bundle;
    }

    @SuppressWarnings("unchecked")
    private void createDefaultListScreen(String entityName,
                                         String pluralName,
                                         String description,
                                         Map<String, Object> bundle) {
        List<Map<String, Object>> entityFields = (List<Map<String, Object>>) bundle.get("fields");
        List<String> listCols = new ArrayList<>();
        if (entityFields != null) {
            for (Map<String, Object> f : entityFields) {
                if (bool(f.get("listVisible"))) {
                    listCols.add(String.valueOf(f.get("fieldName")));
                }
            }
            if (listCols.isEmpty()) {
                for (Map<String, Object> f : entityFields) {
                    listCols.add(String.valueOf(f.get("fieldName")));
                }
            }
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("pageSize", 20);
        config.put("defaultSortBy", "created_at");
        config.put("defaultSortDir", "desc");
        config.put("showSearch", true);
        config.put("showNewButton", true);
        config.put("showDeleteButton", true);
        config.put("columns", listCols);
        config.put("search_fields", listCols);

        repo.insertDefaultListScreen(
                "list_" + entityName, entityName, pluralName, description,
                json.toJson(config), AuditLogService.currentUsername()
        );
    }

    @Transactional
    public Map<String, Object> updateEntity(String oldEntityName, Map<String, Object> body) {
        Map<String, Object> existing = getEntityBundle(oldEntityName);
        String entityId = String.valueOf(existing.get("id"));
        boolean systemEntity = Boolean.TRUE.equals(existing.get("systemEntity"));
        String oldTableName = String.valueOf(existing.get("tableName"));

        String displayName = body.get("displayName") != null && !str(body, "displayName").isBlank()
                ? str(body, "displayName") : String.valueOf(existing.get("displayName"));
        String pluralName = body.get("pluralName") != null && !str(body, "pluralName").isBlank()
                ? str(body, "pluralName") : String.valueOf(existing.get("pluralName"));
        String description = body.containsKey("description") ? str(body, "description") : str(existing, "description");

        String newEntityName = oldEntityName;
        String newTableName = oldTableName;
        if (!systemEntity) {
            if (body.get("entityName") != null && !str(body, "entityName").isBlank()) {
                newEntityName = deployer.sanitizeIdent(str(body, "entityName"), "entityName");
            }
            if (body.get("tableName") != null && !str(body, "tableName").isBlank()) {
                newTableName = deployer.sanitizeIdent(str(body, "tableName"), "tableName");
            }
        }

        if (!newEntityName.equals(oldEntityName)) {
            if (repo.entityNameExists(newEntityName)) {
                throw ApiException.conflict("Entita s kódem '" + newEntityName + "' již existuje.");
            }
        }

        if (!newTableName.equals(oldTableName)) {
            if (repo.tableNameExists(newTableName)) {
                throw ApiException.conflict("Tabulka s názvem '" + newTableName + "' již existuje.");
            }
            if (repo.physicalTableExists(oldTableName)) {
                repo.renamePhysicalTable(oldTableName, newTableName);
            }
        }

        repo.updateEntity(
                entityId, newEntityName, newTableName, displayName, pluralName, description,
                systemEntity ? String.valueOf(existing.get("moduleCode")) : newEntityName
        );

        // Keep dependent metadata and RBAC module in sync when renaming a custom entity
        if (!newEntityName.equals(oldEntityName)) {
            repo.renameDependentMetadata(oldEntityName, newEntityName);
            repo.renameCustomModule(oldEntityName, newEntityName, pluralName, description);
        } else if (!systemEntity) {
            repo.updateCustomModuleDisplay(oldEntityName, pluralName, description);
        }

        Map<String, Object> updated = getEntityBundle(newEntityName);
        versions.createVersion("ENTITY", newEntityName, updated,
                "Přejmenování/úprava entity " + oldEntityName + " → " + newEntityName, true);
        audit.log("UPDATE_ENTITY", "meta_entities", entityId, Map.of(
                "oldEntityName", oldEntityName, "newEntityName", newEntityName,
                "oldTableName", oldTableName, "newTableName", newTableName,
                "displayName", displayName
        ));
        return updated;
    }

    @Transactional
    public Map<String, Object> deleteEntity(String entityName, boolean dropTable) {
        Map<String, Object> existing = getEntityBundle(entityName);
        if (Boolean.TRUE.equals(existing.get("systemEntity"))) {
            throw ApiException.badRequest("Systémovou entitu nelze smazat.");
        }
        String entityId = String.valueOf(existing.get("id"));
        String tableName = deployer.sanitizeIdent(String.valueOf(existing.get("tableName")), "tableName");

        // Remove dependent metadata & custom RBAC module
        repo.deleteDependentMetadata(entityName);
        repo.deleteEntity(entityId);

        String ddlNote = "Physical table preserved.";
        if (dropTable && repo.physicalTableExists(tableName)) {
            repo.dropPhysicalTable(tableName);
            ddlNote = "DROP TABLE IF EXISTS " + tableName;
        }

        versions.recordDeployment(
                "DDL_SYNC", "SUCCESS",
                "Smazána entita '" + entityName + "'",
                ddlNote, null
        );
        audit.log("DELETE_ENTITY", "meta_entities", entityId, Map.of(
                "entityName", entityName, "tableName", tableName, "dropTable", dropTable
        ));
        return Map.of("deleted", true, "entityName", entityName, "tableDropped", dropTable);
    }

    @Transactional
    public Map<String, Object> saveEntityField(String entityName, Map<String, Object> body) {
        Map<String, Object> entity = getEntityRow(entityName);
        String entityId = String.valueOf(entity.get("id"));
        String fieldName = deployer.sanitizeIdent(requireStr(body, "fieldName"), "fieldName");
        String columnName = body.get("columnName") != null && !str(body, "columnName").isBlank()
                ? deployer.sanitizeIdent(str(body, "columnName"), "columnName") : fieldName;
        String displayName = requireStr(body, "displayName");
        String dataType = requireStr(body, "dataType").toUpperCase();
        Integer length = body.get("length") instanceof Number n ? n.intValue() : null;
        boolean nullable = !Boolean.FALSE.equals(body.get("nullable"));
        boolean uniqueValue = bool(body.get("uniqueValue"));
        String defaultValue = str(body, "defaultValue");
        String enumJson = body.get("enumOptions") != null ? json.toJson(body.get("enumOptions")) : null;
        boolean indexed = bool(body.get("indexed"));
        boolean listVisible = !Boolean.FALSE.equals(body.get("listVisible"));
        boolean formVisible = !Boolean.FALSE.equals(body.get("formVisible"));
        boolean readOnly = bool(body.get("readOnly"));
        boolean readOnlyOnUpdate = bool(body.get("readOnlyOnUpdate"));
        int sortOrder = body.get("sortOrder") instanceof Number n ? n.intValue() : 100;

        repo.upsertField(
                entityId, fieldName, columnName, displayName, dataType, length, nullable, uniqueValue,
                defaultValue, enumJson, indexed, listVisible, formVisible, readOnly, readOnlyOnUpdate, sortOrder
        );

        // If field is marked NOT NULL, ensure REQUIRED rule exists
        if (!nullable && !repo.validationRuleExists(entityId, fieldName, "REQUIRED")) {
            repo.insertValidationRule(entityId, fieldName, "REQUIRED", null, "Pole '" + displayName + "' je povinné.", true);
        }

        // If field is marked UNIQUE, ensure UNIQUE validation rule exists
        if (uniqueValue && !repo.validationRuleExists(entityId, fieldName, "UNIQUE")) {
            repo.insertValidationRule(entityId, fieldName, "UNIQUE", null, "Hodnota pole '" + displayName + "' musí být unikátní.", true);
        }

        repo.touchEntity(entityId);
        return getEntityBundle(entityName);
    }

    @Transactional
    public Map<String, Object> deleteEntityField(String entityName, String fieldId) {
        repo.deleteField(fieldId);
        return getEntityBundle(entityName);
    }

    @Transactional
    public Map<String, Object> createRelation(Map<String, Object> body) {
        String sourceEntityName = requireStr(body, "sourceEntityName");
        String targetEntityName = requireStr(body, "targetEntityName");
        Map<String, Object> source = getEntityRow(sourceEntityName);
        Map<String, Object> target = getEntityRow(targetEntityName);

        String relType = body.get("relationType") != null ? str(body, "relationType").toUpperCase().trim() : "MANY_TO_ONE";
        if (!Set.of("ONE_TO_ONE", "ONE_TO_MANY", "MANY_TO_ONE", "MANY_TO_MANY").contains(relType)) {
            throw ApiException.badRequest("Nepodporovaný typ vazby: " + relType + " (povoleno: ONE_TO_ONE, ONE_TO_MANY, MANY_TO_ONE, MANY_TO_MANY).");
        }

        String displayLabel = body.get("displayLabel") != null && !str(body, "displayLabel").isBlank()
                ? str(body, "displayLabel")
                : ("ONE_TO_MANY".equals(relType) || "MANY_TO_MANY".equals(relType)
                        ? String.valueOf(target.get("pluralName"))
                        : String.valueOf(target.get("displayName")));
        String inverseLabel = body.get("inverseLabel") != null && !str(body, "inverseLabel").isBlank()
                ? str(body, "inverseLabel")
                : ("MANY_TO_MANY".equals(relType) ? String.valueOf(source.get("pluralName")) : String.valueOf(source.get("displayName")));
        String targetDisplayField = body.get("targetDisplayField") != null && !str(body, "targetDisplayField").isBlank()
                ? deployer.sanitizeIdent(str(body, "targetDisplayField"), "targetDisplayField")
                : String.valueOf(target.get("displayField"));
        String onDelete = body.get("onDeleteAction") != null ? str(body, "onDeleteAction").toUpperCase().trim() : "SET NULL";

        String sourceCol;
        String targetCol;
        String joinTable = null;
        String joinSourceCol = null;
        String joinTargetCol = null;
        String defaultRelName;

        if ("MANY_TO_MANY".equals(relType)) {
            sourceCol = "id";
            targetCol = "id";
            joinTable = deployer.sanitizeIdent(
                    body.get("joinTable") != null && !str(body, "joinTable").isBlank()
                            ? str(body, "joinTable") : sourceEntityName + "_" + targetEntityName, "joinTable");
            joinSourceCol = deployer.sanitizeIdent(
                    body.get("joinSourceColumn") != null && !str(body, "joinSourceColumn").isBlank()
                            ? str(body, "joinSourceColumn") : sourceEntityName + "_id", "joinSourceColumn");
            joinTargetCol = deployer.sanitizeIdent(
                    body.get("joinTargetColumn") != null && !str(body, "joinTargetColumn").isBlank()
                            ? str(body, "joinTargetColumn") : targetEntityName + "_id", "joinTargetColumn");
            onDelete = "CASCADE";
            defaultRelName = sourceEntityName + "_" + targetEntityName + "_mn";
        } else if ("ONE_TO_MANY".equals(relType)) {
            sourceCol = "id";
            targetCol = deployer.sanitizeIdent(
                    body.get("targetColumn") != null && !str(body, "targetColumn").isBlank()
                            ? str(body, "targetColumn")
                            : (body.get("sourceColumn") != null && !str(body, "sourceColumn").isBlank()
                                    ? str(body, "sourceColumn") : sourceEntityName + "_id"),
                    "targetColumn");
            defaultRelName = sourceEntityName + "_" + targetEntityName;
            ensureUuidRefField(target.get("id"), targetCol, inverseLabel, false);
        } else {
            // MANY_TO_ONE or ONE_TO_ONE
            sourceCol = deployer.sanitizeIdent(requireStr(body, "sourceColumn"), "sourceColumn");
            targetCol = "id";
            defaultRelName = sourceEntityName + "_" + sourceCol;
            boolean isOneToOne = "ONE_TO_ONE".equals(relType);
            ensureUuidRefField(source.get("id"), sourceCol, displayLabel, isOneToOne);
        }

        String relName = deployer.sanitizeIdent(
                body.get("name") != null && !str(body, "name").isBlank()
                        ? str(body, "name") : defaultRelName, "relationName");

        repo.insertRelation(
                relName, source.get("id"), target.get("id"), relType, sourceCol, targetCol,
                joinTable, joinSourceCol, joinTargetCol, displayLabel, inverseLabel, targetDisplayField, onDelete
        );
        audit.log("CREATE_RELATION", "meta_relations", relName,
                Map.of("source", sourceEntityName, "target", targetEntityName, "type", relType));
        return getEntityBundle(sourceEntityName);
    }

    @Transactional
    public Map<String, Object> deleteRelation(String relationId) {
        Map<String, Object> rel = repo.findRelationHeaderById(relationId)
                .orElseThrow(() -> ApiException.notFound("Vazba nebyla nalezena."));
        String name = String.valueOf(rel.get("name"));
        String sourceEntityName = String.valueOf(rel.get("sourceEntityName"));
        repo.deleteRelation(relationId);
        audit.log("DELETE_RELATION", "meta_relations", name, Map.of("source", sourceEntityName));
        return getEntityBundle(sourceEntityName);
    }

    public Map<String, Object> getRelationByName(String relationName) {
        return repo.findRelationByName(relationName)
                .orElseThrow(() -> ApiException.notFound("Vazba '" + relationName + "' nebyla nalezena."));
    }

    private void ensureUuidRefField(Object entityId, String fieldName, String label, boolean unique) {
        if (!repo.fieldExists(entityId, fieldName)) {
            repo.insertUuidRefField(entityId, fieldName, label, unique);
        } else if (unique) {
            repo.markFieldUnique(entityId, fieldName);
        }
        if (unique && !repo.validationRuleExists(entityId, fieldName, "UNIQUE")) {
            repo.insertValidationRule(entityId, fieldName, "UNIQUE", null, "Pole '" + label + "' musí být unikátní (vazba 1:1).", true);
        }
    }

    @Transactional
    public Map<String, Object> saveValidationRule(String entityName, Map<String, Object> body) {
        Map<String, Object> entity = getEntityRow(entityName);
        String entityId = String.valueOf(entity.get("id"));
        String fieldName = deployer.sanitizeIdent(requireStr(body, "fieldName"), "fieldName");
        String ruleType = requireStr(body, "ruleType").toUpperCase();
        String ruleValue = str(body, "ruleValue");
        String errorMessage = requireStr(body, "errorMessage");
        boolean active = !Boolean.FALSE.equals(body.get("active"));

        repo.insertValidationRule(entityId, fieldName, ruleType, ruleValue, errorMessage, active);
        return getEntityBundle(entityName);
    }

    @Transactional
    public Map<String, Object> deleteValidationRule(String entityName, String ruleId) {
        repo.deleteValidationRule(ruleId);
        return getEntityBundle(entityName);
    }

    @Transactional
    public Map<String, Object> deployAndPublishEntity(String entityName, String summary) {
        Map<String, Object> bundle = getEntityBundle(entityName);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> fields = (List<Map<String, Object>>) bundle.get("fields");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> relations = (List<Map<String, Object>>) bundle.get("relations");

        List<String> ddlLog = deployer.deployEntity(bundle, fields, relations);
        Map<String, Object> refreshed = getEntityBundle(entityName);
        Map<String, Object> ver = versions.createVersion(
                "ENTITY", entityName, refreshed,
                summary != null && !summary.isBlank() ? summary : "Nasazení schématu " + entityName,
                true
        );
        repo.updateEntityDeploymentStatus(entityName, ver.get("versionNumber"));
        versions.recordDeployment(
                "DDL_SYNC", "SUCCESS",
                "Nasazena entita '" + entityName + "' v" + ver.get("versionNumber"),
                String.join("\n", ddlLog), null
        );
        audit.log("DEPLOY_ENTITY", "meta_entities", entityName, Map.of("version", ver.get("versionNumber"), "ddl", ddlLog));
        return Map.of("entity", getEntityBundle(entityName), "version", ver, "ddlLog", ddlLog);
    }

    // ------------------------------------------------------------------------
    // FORMS (UI DESIGNER)
    // ------------------------------------------------------------------------
    public List<Map<String, Object>> listForms(String entityName) {
        List<Map<String, Object>> rows = repo.listForms(entityName);
        for (Map<String, Object> r : rows) {
            r.put("layout", json.toMap(String.valueOf(r.remove("layoutJson"))));
        }
        return rows;
    }

    @Transactional
    public Map<String, Object> saveForm(Map<String, Object> body, boolean publish) {
        String formCode = deployer.sanitizeIdent(requireStr(body, "formCode"), "formCode");
        String entityName = requireStr(body, "entityName");
        String name = requireStr(body, "name");
        String desc = str(body, "description");
        boolean isDefault = bool(body.get("isDefault"));
        Object layout = body.get("layout") != null ? body.get("layout") : Map.of("columns", 2, "sections", List.of());
        String summary = str(body, "changeSummary");

        if (isDefault) {
            repo.clearDefaultForm(entityName);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("formCode", formCode);
        payload.put("entityName", entityName);
        payload.put("name", name);
        payload.put("description", desc);
        payload.put("isDefault", isDefault);
        payload.put("layout", layout);

        Map<String, Object> ver = versions.createVersion("FORM", formCode, payload, summary, publish);
        int verNo = (int) ver.get("versionNumber");

        repo.upsertForm(
                formCode, entityName, name, desc, isDefault, json.toJson(layout),
                publish ? "PUBLISHED" : "DRAFT", verNo, AuditLogService.currentUsername()
        );
        audit.log("SAVE_FORM", "meta_forms", formCode, Map.of("version", verNo, "publish", publish));
        return Map.of("formCode", formCode, "version", ver, "layout", layout);
    }

    // ------------------------------------------------------------------------
    // WORKFLOWS (DESIGNER)
    // ------------------------------------------------------------------------
    public List<Map<String, Object>> listWorkflows() {
        List<Map<String, Object>> rows = repo.listWorkflows();
        for (Map<String, Object> r : rows) {
            r.put("conditions", json.toMapList(String.valueOf(r.remove("conditionsJson"))));
            r.put("actions", json.toMapList(String.valueOf(r.remove("actionsJson"))));
        }
        return rows;
    }

    @Transactional
    public Map<String, Object> saveWorkflow(Map<String, Object> body, boolean publish) {
        String code = deployer.sanitizeIdent(requireStr(body, "workflowCode"), "workflowCode");
        String name = requireStr(body, "name");
        String desc = str(body, "description");
        String entityName = requireStr(body, "entityName");
        String triggerEvent = requireStr(body, "triggerEvent").toUpperCase();
        Object conditions = body.get("conditions") != null ? body.get("conditions") : List.of();
        Object actions = body.get("actions") != null ? body.get("actions") : List.of();
        boolean active = !Boolean.FALSE.equals(body.get("active"));
        String summary = str(body, "changeSummary");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("workflowCode", code);
        payload.put("name", name);
        payload.put("description", desc);
        payload.put("entityName", entityName);
        payload.put("triggerEvent", triggerEvent);
        payload.put("conditions", conditions);
        payload.put("actions", actions);
        payload.put("active", active);

        Map<String, Object> ver = versions.createVersion("WORKFLOW", code, payload, summary, publish);
        int verNo = (int) ver.get("versionNumber");

        repo.upsertWorkflow(
                code, name, desc, entityName, triggerEvent, json.toJson(conditions), json.toJson(actions),
                active, publish ? "PUBLISHED" : "DRAFT", verNo, AuditLogService.currentUsername()
        );
        audit.log("SAVE_WORKFLOW", "meta_workflows", code, Map.of("version", verNo, "publish", publish));
        return Map.of("workflowCode", code, "version", ver);
    }

    // ------------------------------------------------------------------------
    // REPORTS (DESIGNER)
    // ------------------------------------------------------------------------
    public List<Map<String, Object>> listReports() {
        List<Map<String, Object>> rows = repo.listReports();
        for (Map<String, Object> r : rows) {
            r.put("filters", json.toMapList(String.valueOf(r.remove("filtersJson"))));
        }
        return rows;
    }

    @Transactional
    public Map<String, Object> saveReport(Map<String, Object> body, boolean publish) {
        String code = deployer.sanitizeIdent(requireStr(body, "reportCode"), "reportCode");
        String name = requireStr(body, "name");
        String desc = str(body, "description");
        String entityName = requireStr(body, "entityName");
        String chartType = body.get("chartType") != null ? str(body, "chartType").toUpperCase() : "BAR";
        String groupByField = str(body, "groupByField");
        String metricType = body.get("metricType") != null ? str(body, "metricType").toUpperCase() : "COUNT";
        String metricField = str(body, "metricField");
        Object filters = body.get("filters") != null ? body.get("filters") : List.of();
        String summary = str(body, "changeSummary");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reportCode", code);
        payload.put("name", name);
        payload.put("description", desc);
        payload.put("entityName", entityName);
        payload.put("chartType", chartType);
        payload.put("groupByField", groupByField);
        payload.put("metricType", metricType);
        payload.put("metricField", metricField);
        payload.put("filters", filters);

        Map<String, Object> ver = versions.createVersion("REPORT", code, payload, summary, publish);
        int verNo = (int) ver.get("versionNumber");

        repo.upsertReport(
                code, name, desc, entityName, chartType, groupByField, metricType, metricField,
                json.toJson(filters), publish ? "PUBLISHED" : "DRAFT", verNo, AuditLogService.currentUsername()
        );
        audit.log("SAVE_REPORT", "meta_reports", code, Map.of("version", verNo, "publish", publish));
        return Map.of("reportCode", code, "version", ver);
    }

    // ------------------------------------------------------------------------
    // SCREENS (CUSTOMIZABLE UI SCREEN DESIGNER)
    // ------------------------------------------------------------------------
    public List<Map<String, Object>> listScreens(String screenType) {
        List<Map<String, Object>> rows = repo.listScreens(screenType);
        for (Map<String, Object> r : rows) {
            r.put("config", json.toMap(String.valueOf(r.remove("configJson"))));
        }
        return rows;
    }

    public Map<String, Object> getScreen(String screenCode) {
        Map<String, Object> raw = repo.findScreen(screenCode)
                .orElseThrow(() -> ApiException.notFound("Obrazovka '" + screenCode + "' nebyla nalezena."));
        Map<String, Object> r = new LinkedHashMap<>(raw);
        r.put("config", json.toMap(String.valueOf(r.remove("configJson"))));
        return r;
    }

    @Transactional
    public Map<String, Object> saveScreen(Map<String, Object> body, boolean publish) {
        String code = deployer.sanitizeIdent(requireStr(body, "screenCode"), "screenCode");
        String screenType = body.get("screenType") != null ? str(body, "screenType").toUpperCase() : "CUSTOM";
        String entityName = str(body, "entityName");
        String title = requireStr(body, "title");
        String subtitle = str(body, "subtitle");
        String titleKey = str(body, "titleKey");
        String subtitleKey = str(body, "subtitleKey");
        Object config = body.get("config") != null ? body.get("config") : Map.of();
        String summary = str(body, "changeSummary");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("screenCode", code);
        payload.put("screenType", screenType);
        payload.put("entityName", entityName);
        payload.put("title", title);
        payload.put("subtitle", subtitle);
        payload.put("titleKey", titleKey);
        payload.put("subtitleKey", subtitleKey);
        payload.put("config", config);

        Map<String, Object> ver = versions.createVersion("SCREEN", code, payload, summary, publish);
        int verNo = (int) ver.get("versionNumber");

        repo.upsertScreen(
                code, screenType, entityName, title, subtitle, titleKey, subtitleKey,
                json.toJson(config), publish ? "PUBLISHED" : "DRAFT", verNo, AuditLogService.currentUsername()
        );
        audit.log("SAVE_SCREEN", "meta_screens", code, Map.of("version", verNo, "publish", publish));
        return Map.of("screenCode", code, "version", ver, "config", config);
    }

    // ------------------------------------------------------------------------
    // ROLLBACK / APPLY ANY VERSION
    // ------------------------------------------------------------------------
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> applyVersion(String versionId) {
        Map<String, Object> ver = versions.getVersion(versionId);
        String type = String.valueOf(ver.get("artifactType"));
        String key = String.valueOf(ver.get("artifactKey"));
        int versionNumber = ((Number) ver.get("versionNumber")).intValue();
        Map<String, Object> payload = (Map<String, Object>) ver.get("payload");

        switch (type) {
            case "FORM" -> {
                Object layout = payload.get("layout") != null ? payload.get("layout") : payload.get("layoutJson");
                repo.applyFormVersion(
                        key, str(payload, "name"), str(payload, "description"),
                        bool(payload.get("isDefault")), json.toJson(layout), versionNumber
                );
            }
            case "WORKFLOW" -> {
                Object cond = payload.get("conditions") != null ? payload.get("conditions") : payload.get("conditionsJson");
                Object act = payload.get("actions") != null ? payload.get("actions") : payload.get("actionsJson");
                repo.applyWorkflowVersion(
                        key, str(payload, "name"), str(payload, "description"), str(payload, "entityName"),
                        str(payload, "triggerEvent"), json.toJson(cond), json.toJson(act),
                        !Boolean.FALSE.equals(payload.get("active")), versionNumber
                );
            }
            case "REPORT" -> {
                Object filters = payload.get("filters") != null ? payload.get("filters") : payload.get("filtersJson");
                repo.applyReportVersion(
                        key, str(payload, "name"), str(payload, "description"), str(payload, "entityName"),
                        str(payload, "chartType"), str(payload, "groupByField"), str(payload, "metricType"),
                        str(payload, "metricField"), json.toJson(filters), versionNumber
                );
            }
            case "SCREEN" -> {
                Object config = payload.get("config") != null ? payload.get("config") : payload.get("configJson");
                repo.applyScreenVersion(
                        key, str(payload, "title"), str(payload, "subtitle"),
                        str(payload, "titleKey"), str(payload, "subtitleKey"),
                        json.toJson(config), versionNumber
                );
            }
            case "ENTITY" -> {
                Map<String, Object> entity = getEntityRow(key);
                String eid = String.valueOf(entity.get("id"));
                if (payload.get("fields") instanceof List<?> fl) {
                    replaceFields(eid, asMapList(fl));
                }
                if (payload.get("validations") instanceof List<?> vl) {
                    repo.deleteValidationRulesByEntityId(eid);
                    for (Map<String, Object> r : asMapList(vl)) {
                        repo.insertValidationRule(
                                eid, str(r, "fieldName"), str(r, "ruleType"), str(r, "ruleValue"),
                                str(r, "errorMessage"), !Boolean.FALSE.equals(r.get("active"))
                        );
                    }
                }
                repo.updateEntityDeploymentStatus(key, versionNumber);
                Map<String, Object> bundle = getEntityBundle(key);
                deployer.deployEntity(bundle,
                        (List<Map<String, Object>>) bundle.get("fields"),
                        (List<Map<String, Object>>) bundle.get("relations"));
            }
            default -> throw ApiException.badRequest("Nepodporovaný typ artefaktu pro aktivaci/rollback: " + type);
        }

        versions.markPublished(type, key, versionNumber);
        versions.recordDeployment(
                "ROLLBACK", "SUCCESS",
                "Aplikována verze v" + versionNumber + " pro " + type + " '" + key + "'",
                "Applied snapshot ID " + versionId, null
        );
        audit.log("APPLY_VERSION", type, key, Map.of("versionNumber", versionNumber, "versionId", versionId));
        return Map.of("applied", true, "artifactType", type, "artifactKey", key, "versionNumber", versionNumber);
    }

    // ------------------------------------------------------------------------
    // FULL METADATA BUNDLE EXPORT / IMPORT (for deployments across envs)
    // ------------------------------------------------------------------------
    public Map<String, Object> exportBundle() {
        List<Map<String, Object>> entityBundles = listEntities().stream()
                .map(e -> getEntityBundle(String.valueOf(e.get("entityName"))))
                .toList();
        Map<String, Object> bundle = new LinkedHashMap<>();
        bundle.put("exportedAt", new Date().toString());
        bundle.put("schemaVersion", "1.0");
        bundle.put("entities", entityBundles);
        bundle.put("forms", listForms(null));
        bundle.put("screens", listScreens(null));
        bundle.put("workflows", listWorkflows());
        bundle.put("reports", listReports());
        return bundle;
    }

    @Transactional
    public Map<String, Object> importAndDeployBundle(Map<String, Object> bundle) {
        List<String> logs = new ArrayList<>();
        List<Map<String, Object>> forms = asMapList(bundle.get("forms"));
        for (Map<String, Object> f : forms) {
            saveForm(f, true);
            logs.add("Imported form: " + f.get("formCode"));
        }
        List<Map<String, Object>> screens = asMapList(bundle.get("screens"));
        for (Map<String, Object> s : screens) {
            saveScreen(s, true);
            logs.add("Imported screen: " + s.get("screenCode"));
        }
        List<Map<String, Object>> workflows = asMapList(bundle.get("workflows"));
        for (Map<String, Object> wf : workflows) {
            saveWorkflow(wf, true);
            logs.add("Imported workflow: " + wf.get("workflowCode"));
        }
        List<Map<String, Object>> reports = asMapList(bundle.get("reports"));
        for (Map<String, Object> r : reports) {
            saveReport(r, true);
            logs.add("Imported report: " + r.get("reportCode"));
        }
        versions.recordDeployment(
                "BUNDLE_IMPORT", "SUCCESS",
                "Import metadat: " + logs.size() + " artefaktů",
                String.join("\n", logs), bundle
        );
        return Map.of("imported", logs.size(), "log", logs);
    }

    public Map<String, Object> getEntityRow(String entityName) {
        return repo.findEntityRowByName(entityName)
                .orElseThrow(() -> ApiException.notFound("Entita '" + entityName + "' nenalezena."));
    }

    private void replaceFields(String entityId, List<Map<String, Object>> fields) {
        repo.deleteFieldsByEntityId(entityId);
        int order = 10;
        for (Map<String, Object> f : fields) {
            String fieldName = deployer.sanitizeIdent(requireStr(f, "fieldName"), "fieldName");
            String colName = f.get("columnName") != null && !str(f, "columnName").isBlank()
                    ? deployer.sanitizeIdent(str(f, "columnName"), "columnName") : fieldName;
            String enumJson = f.get("enumOptions") != null ? json.toJson(f.get("enumOptions")) : null;
            repo.insertField(
                    entityId, fieldName, colName,
                    f.get("displayName") != null ? str(f, "displayName") : fieldName,
                    f.get("dataType") != null ? str(f, "dataType").toUpperCase() : "STRING",
                    f.get("length") instanceof Number n ? n.intValue() : null,
                    !Boolean.FALSE.equals(f.get("nullable")),
                    bool(f.get("uniqueValue")),
                    str(f, "defaultValue"),
                    enumJson,
                    bool(f.get("indexed")),
                    !Boolean.FALSE.equals(f.get("listVisible")),
                    !Boolean.FALSE.equals(f.get("formVisible")),
                    bool(f.get("readOnly")),
                    bool(f.get("readOnlyOnUpdate")),
                    f.get("sortOrder") instanceof Number n ? n.intValue() : order
            );
            order += 10;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asMapList(Object o) {
        if (o instanceof List<?> list) {
            List<Map<String, Object>> res = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) res.add((Map<String, Object>) m);
            }
            return res;
        }
        return List.of();
    }

    private static String requireStr(Map<String, Object> body, String key) {
        String v = str(body, key);
        if (v == null || v.isBlank()) throw ApiException.badRequest("Pole '" + key + "' je povinné.");
        return v;
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }

    private static boolean bool(Object v) {
        return Boolean.TRUE.equals(v) || "true".equalsIgnoreCase(String.valueOf(v));
    }
}
