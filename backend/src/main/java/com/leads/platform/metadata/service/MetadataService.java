package com.leads.platform.metadata.service;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.JsonHelper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class MetadataService {
    private final JdbcTemplate jdbc;
    private final JsonHelper json;
    private final SchemaDeployerService deployer;
    private final VersionService versions;
    private final AuditLogService audit;

    public MetadataService(JdbcTemplate jdbc,
                           JsonHelper json,
                           SchemaDeployerService deployer,
                           VersionService versions,
                           AuditLogService audit) {
        this.jdbc = jdbc;
        this.json = json;
        this.deployer = deployer;
        this.versions = versions;
        this.audit = audit;
    }

    // ------------------------------------------------------------------------
    // ENTITIES (TABLES)
    // ------------------------------------------------------------------------
    public List<Map<String, Object>> listEntities() {
        List<Map<String, Object>> entities = jdbc.queryForList(
                "SELECT id::text, entity_name AS \"entityName\", table_name AS \"tableName\", display_name AS \"displayName\", " +
                        "       plural_name AS \"pluralName\", description, module_code AS \"moduleCode\", icon, " +
                        "       display_field AS \"displayField\", status, deployed, system_entity AS \"systemEntity\", " +
                        "       current_version AS \"currentVersion\", created_by AS \"createdBy\", " +
                        "       created_at AS \"createdAt\", updated_at AS \"updatedAt\" " +
                        "FROM meta_entities ORDER BY system_entity DESC, display_name"
        );
        for (Map<String, Object> e : entities) {
            String eid = String.valueOf(e.get("id"));
            Integer fc = jdbc.queryForObject("SELECT COUNT(*) FROM meta_fields WHERE entity_id = ?::uuid", Integer.class, eid);
            Integer rc = jdbc.queryForObject("SELECT COUNT(*) FROM meta_relations WHERE source_entity_id = ?::uuid OR target_entity_id = ?::uuid", Integer.class, eid, eid);
            Integer vc = jdbc.queryForObject("SELECT COUNT(*) FROM meta_validation_rules WHERE entity_id = ?::uuid", Integer.class, eid);
            e.put("fieldCount", fc != null ? fc : 0);
            e.put("relationCount", rc != null ? rc : 0);
            e.put("validationCount", vc != null ? vc : 0);
        }
        return entities;
    }

    public Map<String, Object> getEntityBundle(String entityName) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, entity_name AS \"entityName\", table_name AS \"tableName\", display_name AS \"displayName\", " +
                        "       plural_name AS \"pluralName\", description, module_code AS \"moduleCode\", icon, " +
                        "       display_field AS \"displayField\", status, deployed, system_entity AS \"systemEntity\", " +
                        "       current_version AS \"currentVersion\", created_by AS \"createdBy\", " +
                        "       created_at AS \"createdAt\", updated_at AS \"updatedAt\" " +
                        "FROM meta_entities WHERE entity_name = ?",
                entityName
        );
        if (rows.isEmpty()) throw ApiException.notFound("Entita '" + entityName + "' nebyla nalezena.");
        Map<String, Object> entity = new LinkedHashMap<>(rows.get(0));
        String entityId = String.valueOf(entity.get("id"));

        List<Map<String, Object>> fields = jdbc.queryForList(
                "SELECT id::text, field_name AS \"fieldName\", column_name AS \"columnName\", display_name AS \"displayName\", " +
                        "       data_type AS \"dataType\", length, nullable, unique_value AS \"uniqueValue\", " +
                        "       default_value AS \"defaultValue\", enum_options::text AS \"enumOptionsJson\", indexed, " +
                        "       list_visible AS \"listVisible\", form_visible AS \"formVisible\", read_only AS \"readOnly\", " +
                        "       read_only_on_update AS \"readOnlyOnUpdate\", " +
                        "       sort_order AS \"sortOrder\" " +
                        "FROM meta_fields WHERE entity_id = ?::uuid ORDER BY sort_order, field_name",
                entityId
        );
        for (Map<String, Object> f : fields) {
            Object raw = f.remove("enumOptionsJson");
            f.put("enumOptions", raw != null ? json.toList(String.valueOf(raw)) : List.of());
        }

        List<Map<String, Object>> relations = jdbc.queryForList(
                "SELECT r.id::text, r.name, se.entity_name AS \"sourceEntityName\", se.table_name AS \"sourceTableName\", " +
                        "       se.display_name AS \"sourceDisplayName\", se.plural_name AS \"sourcePluralName\", se.display_field AS \"sourceDisplayField\", " +
                        "       te.entity_name AS \"targetEntityName\", te.table_name AS \"targetTableName\", " +
                        "       te.display_name AS \"targetDisplayName\", te.plural_name AS \"targetPluralName\", " +
                        "       r.relation_type AS \"relationType\", r.source_column AS \"sourceColumn\", " +
                        "       r.target_column AS \"targetColumn\", r.join_table AS \"joinTable\", " +
                        "       r.join_source_column AS \"joinSourceColumn\", r.join_target_column AS \"joinTargetColumn\", " +
                        "       r.display_label AS \"displayLabel\", r.inverse_label AS \"inverseLabel\", " +
                        "       r.target_display_field AS \"targetDisplayField\", r.on_delete_action AS \"onDeleteAction\" " +
                        "FROM meta_relations r " +
                        "JOIN meta_entities se ON se.id = r.source_entity_id " +
                        "JOIN meta_entities te ON te.id = r.target_entity_id " +
                        "WHERE r.source_entity_id = ?::uuid OR r.target_entity_id = ?::uuid " +
                        "ORDER BY r.name",
                entityId, entityId
        );

        List<Map<String, Object>> validations = jdbc.queryForList(
                "SELECT id::text, field_name AS \"fieldName\", rule_type AS \"ruleType\", rule_value AS \"ruleValue\", " +
                        "       error_message AS \"errorMessage\", active " +
                        "FROM meta_validation_rules WHERE entity_id = ?::uuid ORDER BY field_name, rule_type",
                entityId
        );

        List<Map<String, Object>> forms = jdbc.queryForList(
                "SELECT id::text, form_code AS \"formCode\", entity_name AS \"entityName\", name, description, " +
                        "       is_default AS \"isDefault\", layout_json::text AS \"layoutJson\", status, " +
                        "       current_version AS \"currentVersion\" " +
                        "FROM meta_forms WHERE entity_name = ? ORDER BY is_default DESC, name",
                entityName
        );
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

        UUID entityId = jdbc.queryForObject(
                "INSERT INTO meta_entities (entity_name, table_name, display_name, plural_name, description, module_code, icon, display_field, status, deployed, system_entity, current_version, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', FALSE, FALSE, 1, ?) RETURNING id",
                UUID.class, entityName, tableName, displayName, pluralName, description, moduleCode, icon, displayField,
                AuditLogService.currentUsername()
        );

        // Ensure a default display field exists if caller didn't supply fields
        List<Map<String, Object>> fields = asMapList(body.get("fields"));
        if (fields.isEmpty()) {
            jdbc.update(
                    "INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, list_visible, form_visible, sort_order) " +
                            "VALUES (?, ?, ?, 'Název', 'STRING', 200, FALSE, FALSE, TRUE, TRUE, 10)",
                    entityId, displayField, displayField
            );
            jdbc.update(
                    "INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message, active) " +
                            "VALUES (?, ?, 'REQUIRED', NULL, 'Toto pole je povinné.', TRUE)",
                    entityId, displayField
            );
        } else {
            replaceFields(entityId.toString(), fields);
        }

        // Automatically create an RBAC module for the new entity and grant ADMIN full permissions
        Boolean modExists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM app_modules WHERE code = ?)", Boolean.class, moduleCode
        );
        if (!Boolean.TRUE.equals(modExists)) {
            UUID modId = jdbc.queryForObject(
                    "INSERT INTO app_modules (code, name, description, category, icon, route, entity_name, sort_order, active, system_module) " +
                            "VALUES (?, ?, ?, 'CUSTOM', ?, ?, ?, 200, TRUE, FALSE) RETURNING id",
                    UUID.class, moduleCode, pluralName, description, icon, "/data/" + entityName, entityName
            );
            jdbc.update(
                    "INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete) " +
                            "SELECT id, ?, TRUE, TRUE, TRUE, TRUE, TRUE FROM app_roles WHERE code = 'ADMIN' ON CONFLICT DO NOTHING",
                    modId
            );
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

        jdbc.update(
                "INSERT INTO meta_screens (screen_code, screen_type, entity_name, title, subtitle, config_json, status, current_version, created_by, updated_at) " +
                        "VALUES (?, 'LIST', ?, ?, ?, ?::jsonb, 'PUBLISHED', 1, ?, NOW()) " +
                        "ON CONFLICT (screen_code) DO NOTHING",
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
            Boolean exists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM meta_entities WHERE entity_name = ?)", Boolean.class, newEntityName
            );
            if (Boolean.TRUE.equals(exists)) {
                throw ApiException.conflict("Entita s kódem '" + newEntityName + "' již existuje.");
            }
        }

        if (!newTableName.equals(oldTableName)) {
            Boolean metaExists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM meta_entities WHERE table_name = ?)", Boolean.class, newTableName
            );
            if (Boolean.TRUE.equals(metaExists)) {
                throw ApiException.conflict("Tabulka s názvem '" + newTableName + "' již existuje.");
            }
            Boolean oldTableExists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                    Boolean.class, oldTableName
            );
            if (Boolean.TRUE.equals(oldTableExists)) {
                jdbc.execute("ALTER TABLE " + oldTableName + " RENAME TO " + newTableName);
            }
        }

        jdbc.update(
                "UPDATE meta_entities SET entity_name = ?, table_name = ?, display_name = ?, plural_name = ?, " +
                        "description = ?, module_code = ?, updated_at = NOW() WHERE id = ?::uuid",
                newEntityName, newTableName, displayName, pluralName, description,
                systemEntity ? existing.get("moduleCode") : newEntityName, entityId
        );

        // Keep dependent metadata and RBAC module in sync when renaming a custom entity
        if (!newEntityName.equals(oldEntityName)) {
            jdbc.update("UPDATE meta_forms SET entity_name = ? WHERE entity_name = ?", newEntityName, oldEntityName);
            jdbc.update("UPDATE meta_workflows SET entity_name = ? WHERE entity_name = ?", newEntityName, oldEntityName);
            jdbc.update("UPDATE meta_reports SET entity_name = ? WHERE entity_name = ?", newEntityName, oldEntityName);
            jdbc.update("UPDATE meta_screens SET entity_name = ? WHERE entity_name = ?", newEntityName, oldEntityName);
            jdbc.update("UPDATE meta_versions SET artifact_key = ? WHERE artifact_type = 'ENTITY' AND artifact_key = ?",
                    newEntityName, oldEntityName);
            jdbc.update(
                    "UPDATE app_modules SET code = ?, name = ?, description = ?, route = ?, entity_name = ? " +
                            "WHERE entity_name = ? AND system_module = FALSE",
                    newEntityName, pluralName, description, "/data/" + newEntityName, newEntityName, oldEntityName
            );
        } else if (!systemEntity) {
            jdbc.update(
                    "UPDATE app_modules SET name = ?, description = ? WHERE entity_name = ? AND system_module = FALSE",
                    pluralName, description, oldEntityName
            );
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
        jdbc.update("DELETE FROM meta_forms WHERE entity_name = ?", entityName);
        jdbc.update("DELETE FROM meta_workflows WHERE entity_name = ?", entityName);
        jdbc.update("DELETE FROM meta_reports WHERE entity_name = ?", entityName);
        jdbc.update("DELETE FROM meta_screens WHERE entity_name = ?", entityName);
        jdbc.update("DELETE FROM meta_versions WHERE artifact_type = 'ENTITY' AND artifact_key = ?", entityName);
        jdbc.update("DELETE FROM app_modules WHERE entity_name = ? AND system_module = FALSE", entityName);
        jdbc.update("DELETE FROM meta_entities WHERE id = ?::uuid", entityId);

        String ddlNote = "Physical table preserved.";
        if (dropTable) {
            Boolean tableExists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                    Boolean.class, tableName
            );
            if (Boolean.TRUE.equals(tableExists)) {
                jdbc.execute("DROP TABLE IF EXISTS " + tableName);
                ddlNote = "DROP TABLE IF EXISTS " + tableName;
            }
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

        jdbc.update(
                "INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, read_only, read_only_on_update, sort_order) " +
                        "VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?) " +
                        "ON CONFLICT (entity_id, field_name) DO UPDATE SET " +
                        "  display_name = EXCLUDED.display_name, data_type = EXCLUDED.data_type, length = EXCLUDED.length, " +
                        "  nullable = EXCLUDED.nullable, unique_value = EXCLUDED.unique_value, default_value = EXCLUDED.default_value, " +
                        "  enum_options = EXCLUDED.enum_options, indexed = EXCLUDED.indexed, list_visible = EXCLUDED.list_visible, " +
                        "  form_visible = EXCLUDED.form_visible, read_only = EXCLUDED.read_only, read_only_on_update = EXCLUDED.read_only_on_update, sort_order = EXCLUDED.sort_order",
                entityId, fieldName, columnName, displayName, dataType, length, nullable, uniqueValue,
                defaultValue, enumJson, indexed, listVisible, formVisible, readOnly, readOnlyOnUpdate, sortOrder
        );

        // If field is marked NOT NULL, ensure REQUIRED rule exists
        if (!nullable) {
            Boolean ruleExists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM meta_validation_rules WHERE entity_id = ?::uuid AND field_name = ? AND rule_type = 'REQUIRED')",
                    Boolean.class, entityId, fieldName
            );
            if (!Boolean.TRUE.equals(ruleExists)) {
                jdbc.update(
                        "INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message, active) " +
                                "VALUES (?::uuid, ?, 'REQUIRED', NULL, ?, TRUE)",
                        entityId, fieldName, "Pole '" + displayName + "' je povinné."
                );
            }
        }

        // If field is marked UNIQUE, ensure UNIQUE validation rule exists
        if (uniqueValue) {
            Boolean uniqueRuleExists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM meta_validation_rules WHERE entity_id = ?::uuid AND field_name = ? AND rule_type = 'UNIQUE')",
                    Boolean.class, entityId, fieldName
            );
            if (!Boolean.TRUE.equals(uniqueRuleExists)) {
                jdbc.update(
                        "INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message, active) " +
                                "VALUES (?::uuid, ?, 'UNIQUE', NULL, ?, TRUE)",
                        entityId, fieldName, "Hodnota pole '" + displayName + "' musí být unikátní."
                );
            }
        }

        jdbc.update("UPDATE meta_entities SET updated_at = NOW() WHERE id = ?::uuid", entityId);
        return getEntityBundle(entityName);
    }

    @Transactional
    public Map<String, Object> deleteEntityField(String entityName, String fieldId) {
        jdbc.update("DELETE FROM meta_fields WHERE id = ?::uuid", fieldId);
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

        jdbc.update(
                "INSERT INTO meta_relations (name, source_entity_id, target_entity_id, relation_type, source_column, target_column, join_table, join_source_column, join_target_column, display_label, inverse_label, target_display_field, on_delete_action) " +
                        "VALUES (?, ?::uuid, ?::uuid, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                relName, source.get("id"), target.get("id"), relType, sourceCol, targetCol,
                joinTable, joinSourceCol, joinTargetCol, displayLabel, inverseLabel, targetDisplayField, onDelete
        );
        audit.log("CREATE_RELATION", "meta_relations", relName,
                Map.of("source", sourceEntityName, "target", targetEntityName, "type", relType));
        return getEntityBundle(sourceEntityName);
    }

    @Transactional
    public Map<String, Object> deleteRelation(String relationId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT r.id::text, r.name, se.entity_name AS \"sourceEntityName\" " +
                        "FROM meta_relations r JOIN meta_entities se ON se.id = r.source_entity_id " +
                        "WHERE r.id = ?::uuid",
                relationId
        );
        if (rows.isEmpty()) throw ApiException.notFound("Vazba nebyla nalezena.");
        String name = String.valueOf(rows.get(0).get("name"));
        String sourceEntityName = String.valueOf(rows.get(0).get("sourceEntityName"));
        jdbc.update("DELETE FROM meta_relations WHERE id = ?::uuid", relationId);
        audit.log("DELETE_RELATION", "meta_relations", name, Map.of("source", sourceEntityName));
        return getEntityBundle(sourceEntityName);
    }

    public Map<String, Object> getRelationByName(String relationName) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT r.id::text, r.name, se.entity_name AS \"sourceEntityName\", se.table_name AS \"sourceTableName\", " +
                        "       se.display_name AS \"sourceDisplayName\", se.plural_name AS \"sourcePluralName\", se.display_field AS \"sourceDisplayField\", " +
                        "       te.entity_name AS \"targetEntityName\", te.table_name AS \"targetTableName\", " +
                        "       te.display_name AS \"targetDisplayName\", te.plural_name AS \"targetPluralName\", " +
                        "       r.relation_type AS \"relationType\", r.source_column AS \"sourceColumn\", " +
                        "       r.target_column AS \"targetColumn\", r.join_table AS \"joinTable\", " +
                        "       r.join_source_column AS \"joinSourceColumn\", r.join_target_column AS \"joinTargetColumn\", " +
                        "       r.display_label AS \"displayLabel\", r.inverse_label AS \"inverseLabel\", " +
                        "       r.target_display_field AS \"targetDisplayField\", r.on_delete_action AS \"onDeleteAction\" " +
                        "FROM meta_relations r " +
                        "JOIN meta_entities se ON se.id = r.source_entity_id " +
                        "JOIN meta_entities te ON te.id = r.target_entity_id " +
                        "WHERE r.name = ?",
                relationName
        );
        if (rows.isEmpty()) throw ApiException.notFound("Vazba '" + relationName + "' nebyla nalezena.");
        return rows.get(0);
    }

    private void ensureUuidRefField(Object entityId, String fieldName, String label, boolean unique) {
        Boolean fExists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM meta_fields WHERE entity_id = ?::uuid AND field_name = ?)",
                Boolean.class, entityId, fieldName
        );
        if (!Boolean.TRUE.equals(fExists)) {
            jdbc.update(
                    "INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, nullable, unique_value, indexed, list_visible, form_visible, sort_order) " +
                            "VALUES (?::uuid, ?, ?, ?, 'UUID_REF', TRUE, ?, TRUE, TRUE, TRUE, 150)",
                    entityId, fieldName, fieldName, label, unique
            );
        } else if (unique) {
            jdbc.update(
                    "UPDATE meta_fields SET unique_value = TRUE WHERE entity_id = ?::uuid AND field_name = ?",
                    entityId, fieldName
            );
        }
        if (unique) {
            Boolean ruleExists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM meta_validation_rules WHERE entity_id = ?::uuid AND field_name = ? AND rule_type = 'UNIQUE')",
                    Boolean.class, entityId, fieldName
            );
            if (!Boolean.TRUE.equals(ruleExists)) {
                jdbc.update(
                        "INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message, active) " +
                                "VALUES (?::uuid, ?, 'UNIQUE', NULL, ?, TRUE)",
                        entityId, fieldName, "Pole '" + label + "' musí být unikátní (vazba 1:1)."
                );
            }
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

        jdbc.update(
                "INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message, active) " +
                        "VALUES (?::uuid, ?, ?, ?, ?, ?)",
                entityId, fieldName, ruleType, ruleValue, errorMessage, active
        );
        return getEntityBundle(entityName);
    }

    @Transactional
    public Map<String, Object> deleteValidationRule(String entityName, String ruleId) {
        jdbc.update("DELETE FROM meta_validation_rules WHERE id = ?::uuid", ruleId);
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
        jdbc.update(
                "UPDATE meta_entities SET status = 'PUBLISHED', deployed = TRUE, current_version = ?, updated_at = NOW() WHERE entity_name = ?",
                ver.get("versionNumber"), entityName
        );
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
        List<Map<String, Object>> rows;
        if (entityName != null && !entityName.isBlank()) {
            rows = jdbc.queryForList(
                    "SELECT id::text, form_code AS \"formCode\", entity_name AS \"entityName\", name, description, " +
                            "       is_default AS \"isDefault\", layout_json::text AS \"layoutJson\", status, " +
                            "       current_version AS \"currentVersion\", created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                            "FROM meta_forms WHERE entity_name = ? ORDER BY is_default DESC, name",
                    entityName
            );
        } else {
            rows = jdbc.queryForList(
                    "SELECT id::text, form_code AS \"formCode\", entity_name AS \"entityName\", name, description, " +
                            "       is_default AS \"isDefault\", layout_json::text AS \"layoutJson\", status, " +
                            "       current_version AS \"currentVersion\", created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                            "FROM meta_forms ORDER BY entity_name, is_default DESC, name"
            );
        }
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
            jdbc.update("UPDATE meta_forms SET is_default = FALSE WHERE entity_name = ?", entityName);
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

        jdbc.update(
                "INSERT INTO meta_forms (form_code, entity_name, name, description, is_default, layout_json, status, current_version, created_by, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (form_code) DO UPDATE SET " +
                        "  entity_name = EXCLUDED.entity_name, name = EXCLUDED.name, description = EXCLUDED.description, " +
                        "  is_default = EXCLUDED.is_default, layout_json = EXCLUDED.layout_json, " +
                        "  status = EXCLUDED.status, current_version = EXCLUDED.current_version, updated_at = NOW()",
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
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, workflow_code AS \"workflowCode\", name, description, entity_name AS \"entityName\", " +
                        "       trigger_event AS \"triggerEvent\", conditions_json::text AS \"conditionsJson\", " +
                        "       actions_json::text AS \"actionsJson\", active, status, current_version AS \"currentVersion\", " +
                        "       created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                        "FROM meta_workflows ORDER BY entity_name, name"
        );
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

        jdbc.update(
                "INSERT INTO meta_workflows (workflow_code, name, description, entity_name, trigger_event, conditions_json, actions_json, active, status, current_version, created_by, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (workflow_code) DO UPDATE SET " +
                        "  name = EXCLUDED.name, description = EXCLUDED.description, entity_name = EXCLUDED.entity_name, " +
                        "  trigger_event = EXCLUDED.trigger_event, conditions_json = EXCLUDED.conditions_json, " +
                        "  actions_json = EXCLUDED.actions_json, active = EXCLUDED.active, " +
                        "  status = EXCLUDED.status, current_version = EXCLUDED.current_version, updated_at = NOW()",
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
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, report_code AS \"reportCode\", name, description, entity_name AS \"entityName\", " +
                        "       chart_type AS \"chartType\", group_by_field AS \"groupByField\", " +
                        "       metric_type AS \"metricType\", metric_field AS \"metricField\", " +
                        "       filters_json::text AS \"filtersJson\", status, current_version AS \"currentVersion\", " +
                        "       created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                        "FROM meta_reports ORDER BY name"
        );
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

        jdbc.update(
                "INSERT INTO meta_reports (report_code, name, description, entity_name, chart_type, group_by_field, metric_type, metric_field, filters_json, status, current_version, created_by, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (report_code) DO UPDATE SET " +
                        "  name = EXCLUDED.name, description = EXCLUDED.description, entity_name = EXCLUDED.entity_name, " +
                        "  chart_type = EXCLUDED.chart_type, group_by_field = EXCLUDED.group_by_field, " +
                        "  metric_type = EXCLUDED.metric_type, metric_field = EXCLUDED.metric_field, " +
                        "  filters_json = EXCLUDED.filters_json, status = EXCLUDED.status, " +
                        "  current_version = EXCLUDED.current_version, updated_at = NOW()",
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
        List<Map<String, Object>> rows;
        if (screenType != null && !screenType.isBlank()) {
            rows = jdbc.queryForList(
                    "SELECT id::text, screen_code AS \"screenCode\", screen_type AS \"screenType\", entity_name AS \"entityName\", " +
                            "       title, subtitle, title_key AS \"titleKey\", subtitle_key AS \"subtitleKey\", " +
                            "       config_json::text AS \"configJson\", status, current_version AS \"currentVersion\", " +
                            "       created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                            "FROM meta_screens WHERE screen_type = ? ORDER BY screen_type, screen_code",
                    screenType.toUpperCase()
            );
        } else {
            rows = jdbc.queryForList(
                    "SELECT id::text, screen_code AS \"screenCode\", screen_type AS \"screenType\", entity_name AS \"entityName\", " +
                            "       title, subtitle, title_key AS \"titleKey\", subtitle_key AS \"subtitleKey\", " +
                            "       config_json::text AS \"configJson\", status, current_version AS \"currentVersion\", " +
                            "       created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                            "FROM meta_screens ORDER BY screen_type, screen_code"
            );
        }
        for (Map<String, Object> r : rows) {
            r.put("config", json.toMap(String.valueOf(r.remove("configJson"))));
        }
        return rows;
    }

    public Map<String, Object> getScreen(String screenCode) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, screen_code AS \"screenCode\", screen_type AS \"screenType\", entity_name AS \"entityName\", " +
                        "       title, subtitle, title_key AS \"titleKey\", subtitle_key AS \"subtitleKey\", " +
                        "       config_json::text AS \"configJson\", status, current_version AS \"currentVersion\", " +
                        "       created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                        "FROM meta_screens WHERE screen_code = ?",
                screenCode
        );
        if (rows.isEmpty()) throw ApiException.notFound("Obrazovka '" + screenCode + "' nebyla nalezena.");
        Map<String, Object> r = new LinkedHashMap<>(rows.get(0));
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

        jdbc.update(
                "INSERT INTO meta_screens (screen_code, screen_type, entity_name, title, subtitle, title_key, subtitle_key, config_json, status, current_version, created_by, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (screen_code) DO UPDATE SET " +
                        "  screen_type = EXCLUDED.screen_type, entity_name = EXCLUDED.entity_name, " +
                        "  title = EXCLUDED.title, subtitle = EXCLUDED.subtitle, " +
                        "  title_key = EXCLUDED.title_key, subtitle_key = EXCLUDED.subtitle_key, " +
                        "  config_json = EXCLUDED.config_json, status = EXCLUDED.status, " +
                        "  current_version = EXCLUDED.current_version, updated_at = NOW()",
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
                jdbc.update(
                        "UPDATE meta_forms SET name = ?, description = ?, is_default = ?, layout_json = ?::jsonb, " +
                                "status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE form_code = ?",
                        str(payload, "name"), str(payload, "description"), bool(payload.get("isDefault")),
                        json.toJson(layout), versionNumber, key
                );
            }
            case "WORKFLOW" -> {
                Object cond = payload.get("conditions") != null ? payload.get("conditions") : payload.get("conditionsJson");
                Object act = payload.get("actions") != null ? payload.get("actions") : payload.get("actionsJson");
                jdbc.update(
                        "UPDATE meta_workflows SET name = ?, description = ?, entity_name = ?, trigger_event = ?, " +
                                "conditions_json = ?::jsonb, actions_json = ?::jsonb, active = ?, " +
                                "status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE workflow_code = ?",
                        str(payload, "name"), str(payload, "description"), str(payload, "entityName"),
                        str(payload, "triggerEvent"), json.toJson(cond), json.toJson(act),
                        !Boolean.FALSE.equals(payload.get("active")), versionNumber, key
                );
            }
            case "REPORT" -> {
                Object filters = payload.get("filters") != null ? payload.get("filters") : payload.get("filtersJson");
                jdbc.update(
                        "UPDATE meta_reports SET name = ?, description = ?, entity_name = ?, chart_type = ?, " +
                                "group_by_field = ?, metric_type = ?, metric_field = ?, filters_json = ?::jsonb, " +
                                "status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE report_code = ?",
                        str(payload, "name"), str(payload, "description"), str(payload, "entityName"),
                        str(payload, "chartType"), str(payload, "groupByField"), str(payload, "metricType"),
                        str(payload, "metricField"), json.toJson(filters), versionNumber, key
                );
            }
            case "SCREEN" -> {
                Object config = payload.get("config") != null ? payload.get("config") : payload.get("configJson");
                jdbc.update(
                        "UPDATE meta_screens SET title = ?, subtitle = ?, title_key = ?, subtitle_key = ?, " +
                                "config_json = ?::jsonb, status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE screen_code = ?",
                        str(payload, "title"), str(payload, "subtitle"), str(payload, "titleKey"), str(payload, "subtitleKey"),
                        json.toJson(config), versionNumber, key
                );
            }
            case "ENTITY" -> {
                Map<String, Object> entity = getEntityRow(key);
                String eid = String.valueOf(entity.get("id"));
                if (payload.get("fields") instanceof List<?> fl) {
                    replaceFields(eid, asMapList(fl));
                }
                if (payload.get("validations") instanceof List<?> vl) {
                    jdbc.update("DELETE FROM meta_validation_rules WHERE entity_id = ?::uuid", eid);
                    for (Map<String, Object> r : asMapList(vl)) {
                        jdbc.update(
                                "INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message, active) " +
                                        "VALUES (?::uuid, ?, ?, ?, ?, ?)",
                                eid, str(r, "fieldName"), str(r, "ruleType"), str(r, "ruleValue"),
                                str(r, "errorMessage"), !Boolean.FALSE.equals(r.get("active"))
                        );
                    }
                }
                jdbc.update("UPDATE meta_entities SET status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE id = ?::uuid",
                        versionNumber, eid);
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
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, entity_name AS \"entityName\", table_name AS \"tableName\", " +
                        "       display_name AS \"displayName\", module_code AS \"moduleCode\", display_field AS \"displayField\" " +
                        "FROM meta_entities WHERE entity_name = ?",
                entityName
        );
        if (rows.isEmpty()) throw ApiException.notFound("Entita '" + entityName + "' nenalezena.");
        return rows.get(0);
    }

    private void replaceFields(String entityId, List<Map<String, Object>> fields) {
        jdbc.update("DELETE FROM meta_fields WHERE entity_id = ?::uuid", entityId);
        int order = 10;
        for (Map<String, Object> f : fields) {
            String fieldName = deployer.sanitizeIdent(requireStr(f, "fieldName"), "fieldName");
            String colName = f.get("columnName") != null && !str(f, "columnName").isBlank()
                    ? deployer.sanitizeIdent(str(f, "columnName"), "columnName") : fieldName;
            String enumJson = f.get("enumOptions") != null ? json.toJson(f.get("enumOptions")) : null;
            jdbc.update(
                    "INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, read_only, read_only_on_update, sort_order) " +
                            "VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?)",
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
