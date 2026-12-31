package com.leads.platform.metadata.infrastructure;

import com.leads.platform.metadata.domain.MetadataRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcMetadataRepository implements MetadataRepository {
    private static final String ENTITY_SELECT =
            "SELECT id::text, entity_name AS \"entityName\", table_name AS \"tableName\", display_name AS \"displayName\", " +
                    "       plural_name AS \"pluralName\", description, module_code AS \"moduleCode\", icon, " +
                    "       display_field AS \"displayField\", status, deployed, system_entity AS \"systemEntity\", " +
                    "       current_version AS \"currentVersion\", created_by AS \"createdBy\", " +
                    "       created_at AS \"createdAt\", updated_at AS \"updatedAt\" ";

    private static final String RELATION_SELECT =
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
                    "JOIN meta_entities te ON te.id = r.target_entity_id ";

    private static final String SCREEN_SELECT =
            "SELECT id::text, screen_code AS \"screenCode\", screen_type AS \"screenType\", entity_name AS \"entityName\", " +
                    "       title, subtitle, title_key AS \"titleKey\", subtitle_key AS \"subtitleKey\", " +
                    "       config_json::text AS \"configJson\", status, current_version AS \"currentVersion\", " +
                    "       created_by AS \"createdBy\", updated_at AS \"updatedAt\" ";

    private final JdbcTemplate jdbc;

    public JdbcMetadataRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------------
    // ENTITIES
    // ------------------------------------------------------------------------
    @Override
    public List<Map<String, Object>> listEntities() {
        return jdbc.queryForList(ENTITY_SELECT + "FROM meta_entities ORDER BY system_entity DESC, display_name");
    }

    @Override
    public int countFields(String entityId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM meta_fields WHERE entity_id = ?::uuid", Integer.class, entityId);
        return count != null ? count : 0;
    }

    @Override
    public int countRelations(String entityId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM meta_relations WHERE source_entity_id = ?::uuid OR target_entity_id = ?::uuid",
                Integer.class, entityId, entityId
        );
        return count != null ? count : 0;
    }

    @Override
    public int countValidations(String entityId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM meta_validation_rules WHERE entity_id = ?::uuid", Integer.class, entityId);
        return count != null ? count : 0;
    }

    @Override
    public Optional<Map<String, Object>> findEntityByName(String entityName) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                ENTITY_SELECT + "FROM meta_entities WHERE entity_name = ?", entityName
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public Optional<Map<String, Object>> findEntityRowByName(String entityName) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, entity_name AS \"entityName\", table_name AS \"tableName\", " +
                        "       display_name AS \"displayName\", module_code AS \"moduleCode\", display_field AS \"displayField\" " +
                        "FROM meta_entities WHERE entity_name = ?",
                entityName
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public boolean entityNameExists(String entityName) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM meta_entities WHERE entity_name = ?)", Boolean.class, entityName
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public boolean tableNameExists(String tableName) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM meta_entities WHERE table_name = ?)", Boolean.class, tableName
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public boolean physicalTableExists(String tableName) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                Boolean.class, tableName
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void renamePhysicalTable(String oldTableName, String newTableName) {
        jdbc.execute("ALTER TABLE " + oldTableName + " RENAME TO " + newTableName);
    }

    @Override
    public void dropPhysicalTable(String tableName) {
        jdbc.execute("DROP TABLE IF EXISTS " + tableName);
    }

    @Override
    public UUID insertEntity(String entityName, String tableName, String displayName, String pluralName,
                             String description, String moduleCode, String icon, String displayField, String createdBy) {
        return jdbc.queryForObject(
                "INSERT INTO meta_entities (entity_name, table_name, display_name, plural_name, description, module_code, icon, display_field, status, deployed, system_entity, current_version, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', FALSE, FALSE, 1, ?) RETURNING id",
                UUID.class, entityName, tableName, displayName, pluralName, description, moduleCode, icon, displayField, createdBy
        );
    }

    @Override
    public void updateEntity(String entityId, String entityName, String tableName, String displayName,
                             String pluralName, String description, String moduleCode) {
        jdbc.update(
                "UPDATE meta_entities SET entity_name = ?, table_name = ?, display_name = ?, plural_name = ?, " +
                        "description = ?, module_code = ?, updated_at = NOW() WHERE id = ?::uuid",
                entityName, tableName, displayName, pluralName, description, moduleCode, entityId
        );
    }

    @Override
    public void touchEntity(String entityId) {
        jdbc.update("UPDATE meta_entities SET updated_at = NOW() WHERE id = ?::uuid", entityId);
    }

    @Override
    public void updateEntityDeploymentStatus(String entityName, Object currentVersion) {
        jdbc.update(
                "UPDATE meta_entities SET status = 'PUBLISHED', deployed = TRUE, current_version = ?, updated_at = NOW() WHERE entity_name = ?",
                currentVersion, entityName
        );
    }

    @Override
    public void deleteEntity(String entityId) {
        jdbc.update("DELETE FROM meta_entities WHERE id = ?::uuid", entityId);
    }

    @Override
    public void renameDependentMetadata(String oldEntityName, String newEntityName) {
        jdbc.update("UPDATE meta_forms SET entity_name = ? WHERE entity_name = ?", newEntityName, oldEntityName);
        jdbc.update("UPDATE meta_workflows SET entity_name = ? WHERE entity_name = ?", newEntityName, oldEntityName);
        jdbc.update("UPDATE meta_reports SET entity_name = ? WHERE entity_name = ?", newEntityName, oldEntityName);
        jdbc.update("UPDATE meta_screens SET entity_name = ? WHERE entity_name = ?", newEntityName, oldEntityName);
        jdbc.update("UPDATE meta_versions SET artifact_key = ? WHERE artifact_type = 'ENTITY' AND artifact_key = ?",
                newEntityName, oldEntityName);
    }

    @Override
    public void deleteDependentMetadata(String entityName) {
        jdbc.update("DELETE FROM meta_forms WHERE entity_name = ?", entityName);
        jdbc.update("DELETE FROM meta_workflows WHERE entity_name = ?", entityName);
        jdbc.update("DELETE FROM meta_reports WHERE entity_name = ?", entityName);
        jdbc.update("DELETE FROM meta_screens WHERE entity_name = ?", entityName);
        jdbc.update("DELETE FROM meta_versions WHERE artifact_type = 'ENTITY' AND artifact_key = ?", entityName);
        jdbc.update("DELETE FROM app_modules WHERE entity_name = ? AND system_module = FALSE", entityName);
    }

    // ------------------------------------------------------------------------
    // RBAC MODULE SYNC
    // ------------------------------------------------------------------------
    @Override
    public boolean moduleExists(String code) {
        Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM app_modules WHERE code = ?)", Boolean.class, code);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void createCustomModuleWithAdminPermissions(String moduleCode, String pluralName, String description,
                                                       String icon, String entityName) {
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

    @Override
    public void renameCustomModule(String oldEntityName, String newEntityName, String pluralName, String description) {
        jdbc.update(
                "UPDATE app_modules SET code = ?, name = ?, description = ?, route = ?, entity_name = ? " +
                        "WHERE entity_name = ? AND system_module = FALSE",
                newEntityName, pluralName, description, "/data/" + newEntityName, newEntityName, oldEntityName
        );
    }

    @Override
    public void updateCustomModuleDisplay(String entityName, String pluralName, String description) {
        jdbc.update(
                "UPDATE app_modules SET name = ?, description = ? WHERE entity_name = ? AND system_module = FALSE",
                pluralName, description, entityName
        );
    }

    // ------------------------------------------------------------------------
    // FIELDS
    // ------------------------------------------------------------------------
    @Override
    public List<Map<String, Object>> listFields(String entityId) {
        return jdbc.queryForList(
                "SELECT id::text, field_name AS \"fieldName\", column_name AS \"columnName\", display_name AS \"displayName\", " +
                        "       data_type AS \"dataType\", length, nullable, unique_value AS \"uniqueValue\", " +
                        "       default_value AS \"defaultValue\", enum_options::text AS \"enumOptionsJson\", indexed, " +
                        "       list_visible AS \"listVisible\", form_visible AS \"formVisible\", read_only AS \"readOnly\", " +
                        "       read_only_on_update AS \"readOnlyOnUpdate\", " +
                        "       sort_order AS \"sortOrder\" " +
                        "FROM meta_fields WHERE entity_id = ?::uuid ORDER BY sort_order, field_name",
                entityId
        );
    }

    @Override
    public boolean fieldExists(Object entityId, String fieldName) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM meta_fields WHERE entity_id = ?::uuid AND field_name = ?)",
                Boolean.class, entityId, fieldName
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insertDefaultDisplayField(UUID entityId, String displayField) {
        jdbc.update(
                "INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, list_visible, form_visible, sort_order) " +
                        "VALUES (?, ?, ?, 'Název', 'STRING', 200, FALSE, FALSE, TRUE, TRUE, 10)",
                entityId, displayField, displayField
        );
    }

    @Override
    public void insertUuidRefField(Object entityId, String fieldName, String label, boolean unique) {
        jdbc.update(
                "INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, nullable, unique_value, indexed, list_visible, form_visible, sort_order) " +
                        "VALUES (?::uuid, ?, ?, ?, 'UUID_REF', TRUE, ?, TRUE, TRUE, TRUE, 150)",
                entityId, fieldName, fieldName, label, unique
        );
    }

    @Override
    public void markFieldUnique(Object entityId, String fieldName) {
        jdbc.update(
                "UPDATE meta_fields SET unique_value = TRUE WHERE entity_id = ?::uuid AND field_name = ?",
                entityId, fieldName
        );
    }

    @Override
    public void insertField(String entityId, String fieldName, String columnName, String displayName, String dataType,
                            Integer length, boolean nullable, boolean uniqueValue, String defaultValue, String enumJson,
                            boolean indexed, boolean listVisible, boolean formVisible, boolean readOnly,
                            boolean readOnlyOnUpdate, int sortOrder) {
        jdbc.update(
                "INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, read_only, read_only_on_update, sort_order) " +
                        "VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?)",
                entityId, fieldName, columnName, displayName, dataType, length, nullable, uniqueValue,
                defaultValue, enumJson, indexed, listVisible, formVisible, readOnly, readOnlyOnUpdate, sortOrder
        );
    }

    @Override
    public void upsertField(String entityId, String fieldName, String columnName, String displayName, String dataType,
                            Integer length, boolean nullable, boolean uniqueValue, String defaultValue, String enumJson,
                            boolean indexed, boolean listVisible, boolean formVisible, boolean readOnly,
                            boolean readOnlyOnUpdate, int sortOrder) {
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
    }

    @Override
    public void deleteFieldsByEntityId(String entityId) {
        jdbc.update("DELETE FROM meta_fields WHERE entity_id = ?::uuid", entityId);
    }

    @Override
    public void deleteField(String fieldId) {
        jdbc.update("DELETE FROM meta_fields WHERE id = ?::uuid", fieldId);
    }

    // ------------------------------------------------------------------------
    // RELATIONS
    // ------------------------------------------------------------------------
    @Override
    public List<Map<String, Object>> listRelationsByEntityId(String entityId) {
        return jdbc.queryForList(
                RELATION_SELECT + "WHERE r.source_entity_id = ?::uuid OR r.target_entity_id = ?::uuid ORDER BY r.name",
                entityId, entityId
        );
    }

    @Override
    public Optional<Map<String, Object>> findRelationHeaderById(String relationId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT r.id::text, r.name, se.entity_name AS \"sourceEntityName\" " +
                        "FROM meta_relations r JOIN meta_entities se ON se.id = r.source_entity_id " +
                        "WHERE r.id = ?::uuid",
                relationId
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public Optional<Map<String, Object>> findRelationByName(String relationName) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                RELATION_SELECT + "WHERE r.name = ?", relationName
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public void insertRelation(String name, Object sourceEntityId, Object targetEntityId, String relationType,
                               String sourceColumn, String targetColumn, String joinTable, String joinSourceColumn,
                               String joinTargetColumn, String displayLabel, String inverseLabel,
                               String targetDisplayField, String onDeleteAction) {
        jdbc.update(
                "INSERT INTO meta_relations (name, source_entity_id, target_entity_id, relation_type, source_column, target_column, join_table, join_source_column, join_target_column, display_label, inverse_label, target_display_field, on_delete_action) " +
                        "VALUES (?, ?::uuid, ?::uuid, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                name, sourceEntityId, targetEntityId, relationType, sourceColumn, targetColumn,
                joinTable, joinSourceColumn, joinTargetColumn, displayLabel, inverseLabel, targetDisplayField, onDeleteAction
        );
    }

    @Override
    public void deleteRelation(String relationId) {
        jdbc.update("DELETE FROM meta_relations WHERE id = ?::uuid", relationId);
    }

    // ------------------------------------------------------------------------
    // VALIDATION RULES
    // ------------------------------------------------------------------------
    @Override
    public List<Map<String, Object>> listValidationRules(String entityId) {
        return jdbc.queryForList(
                "SELECT id::text, field_name AS \"fieldName\", rule_type AS \"ruleType\", rule_value AS \"ruleValue\", " +
                        "       error_message AS \"errorMessage\", active " +
                        "FROM meta_validation_rules WHERE entity_id = ?::uuid ORDER BY field_name, rule_type",
                entityId
        );
    }

    @Override
    public boolean validationRuleExists(Object entityId, String fieldName, String ruleType) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM meta_validation_rules WHERE entity_id = ?::uuid AND field_name = ? AND rule_type = ?)",
                Boolean.class, entityId, fieldName, ruleType
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insertValidationRule(Object entityId, String fieldName, String ruleType, String ruleValue,
                                     String errorMessage, boolean active) {
        jdbc.update(
                "INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message, active) " +
                        "VALUES (?::uuid, ?, ?, ?, ?, ?)",
                entityId, fieldName, ruleType, ruleValue, errorMessage, active
        );
    }

    @Override
    public void deleteValidationRulesByEntityId(String entityId) {
        jdbc.update("DELETE FROM meta_validation_rules WHERE entity_id = ?::uuid", entityId);
    }

    @Override
    public void deleteValidationRule(String ruleId) {
        jdbc.update("DELETE FROM meta_validation_rules WHERE id = ?::uuid", ruleId);
    }

    // ------------------------------------------------------------------------
    // FORMS
    // ------------------------------------------------------------------------
    @Override
    public List<Map<String, Object>> listFormsByEntityName(String entityName) {
        return jdbc.queryForList(
                "SELECT id::text, form_code AS \"formCode\", entity_name AS \"entityName\", name, description, " +
                        "       is_default AS \"isDefault\", layout_json::text AS \"layoutJson\", status, " +
                        "       current_version AS \"currentVersion\" " +
                        "FROM meta_forms WHERE entity_name = ? ORDER BY is_default DESC, name",
                entityName
        );
    }

    @Override
    public List<Map<String, Object>> listForms(String entityName) {
        if (entityName != null && !entityName.isBlank()) {
            return jdbc.queryForList(
                    "SELECT id::text, form_code AS \"formCode\", entity_name AS \"entityName\", name, description, " +
                            "       is_default AS \"isDefault\", layout_json::text AS \"layoutJson\", status, " +
                            "       current_version AS \"currentVersion\", created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                            "FROM meta_forms WHERE entity_name = ? ORDER BY is_default DESC, name",
                    entityName
            );
        }
        return jdbc.queryForList(
                "SELECT id::text, form_code AS \"formCode\", entity_name AS \"entityName\", name, description, " +
                        "       is_default AS \"isDefault\", layout_json::text AS \"layoutJson\", status, " +
                        "       current_version AS \"currentVersion\", created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                        "FROM meta_forms ORDER BY entity_name, is_default DESC, name"
        );
    }

    @Override
    public void clearDefaultForm(String entityName) {
        jdbc.update("UPDATE meta_forms SET is_default = FALSE WHERE entity_name = ?", entityName);
    }

    @Override
    public void upsertForm(String formCode, String entityName, String name, String description, boolean isDefault,
                           String layoutJson, String status, int versionNumber, String createdBy) {
        jdbc.update(
                "INSERT INTO meta_forms (form_code, entity_name, name, description, is_default, layout_json, status, current_version, created_by, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (form_code) DO UPDATE SET " +
                        "  entity_name = EXCLUDED.entity_name, name = EXCLUDED.name, description = EXCLUDED.description, " +
                        "  is_default = EXCLUDED.is_default, layout_json = EXCLUDED.layout_json, " +
                        "  status = EXCLUDED.status, current_version = EXCLUDED.current_version, updated_at = NOW()",
                formCode, entityName, name, description, isDefault, layoutJson, status, versionNumber, createdBy
        );
    }

    @Override
    public void applyFormVersion(String formCode, String name, String description, boolean isDefault,
                                 String layoutJson, int versionNumber) {
        jdbc.update(
                "UPDATE meta_forms SET name = ?, description = ?, is_default = ?, layout_json = ?::jsonb, " +
                        "status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE form_code = ?",
                name, description, isDefault, layoutJson, versionNumber, formCode
        );
    }

    // ------------------------------------------------------------------------
    // WORKFLOWS
    // ------------------------------------------------------------------------
    @Override
    public List<Map<String, Object>> listWorkflows() {
        return jdbc.queryForList(
                "SELECT id::text, workflow_code AS \"workflowCode\", name, description, entity_name AS \"entityName\", " +
                        "       trigger_event AS \"triggerEvent\", conditions_json::text AS \"conditionsJson\", " +
                        "       actions_json::text AS \"actionsJson\", active, status, current_version AS \"currentVersion\", " +
                        "       created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                        "FROM meta_workflows ORDER BY entity_name, name"
        );
    }

    @Override
    public void upsertWorkflow(String code, String name, String description, String entityName, String triggerEvent,
                               String conditionsJson, String actionsJson, boolean active, String status,
                               int versionNumber, String createdBy) {
        jdbc.update(
                "INSERT INTO meta_workflows (workflow_code, name, description, entity_name, trigger_event, conditions_json, actions_json, active, status, current_version, created_by, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (workflow_code) DO UPDATE SET " +
                        "  name = EXCLUDED.name, description = EXCLUDED.description, entity_name = EXCLUDED.entity_name, " +
                        "  trigger_event = EXCLUDED.trigger_event, conditions_json = EXCLUDED.conditions_json, " +
                        "  actions_json = EXCLUDED.actions_json, active = EXCLUDED.active, " +
                        "  status = EXCLUDED.status, current_version = EXCLUDED.current_version, updated_at = NOW()",
                code, name, description, entityName, triggerEvent, conditionsJson, actionsJson,
                active, status, versionNumber, createdBy
        );
    }

    @Override
    public void applyWorkflowVersion(String workflowCode, String name, String description, String entityName,
                                     String triggerEvent, String conditionsJson, String actionsJson,
                                     boolean active, int versionNumber) {
        jdbc.update(
                "UPDATE meta_workflows SET name = ?, description = ?, entity_name = ?, trigger_event = ?, " +
                        "conditions_json = ?::jsonb, actions_json = ?::jsonb, active = ?, " +
                        "status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE workflow_code = ?",
                name, description, entityName, triggerEvent, conditionsJson, actionsJson, active, versionNumber, workflowCode
        );
    }

    // ------------------------------------------------------------------------
    // REPORTS
    // ------------------------------------------------------------------------
    @Override
    public List<Map<String, Object>> listReports() {
        return jdbc.queryForList(
                "SELECT id::text, report_code AS \"reportCode\", name, description, entity_name AS \"entityName\", " +
                        "       chart_type AS \"chartType\", group_by_field AS \"groupByField\", " +
                        "       metric_type AS \"metricType\", metric_field AS \"metricField\", " +
                        "       filters_json::text AS \"filtersJson\", status, current_version AS \"currentVersion\", " +
                        "       created_by AS \"createdBy\", updated_at AS \"updatedAt\" " +
                        "FROM meta_reports ORDER BY name"
        );
    }

    @Override
    public void upsertReport(String code, String name, String description, String entityName, String chartType,
                             String groupByField, String metricType, String metricField, String filtersJson,
                             String status, int versionNumber, String createdBy) {
        jdbc.update(
                "INSERT INTO meta_reports (report_code, name, description, entity_name, chart_type, group_by_field, metric_type, metric_field, filters_json, status, current_version, created_by, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (report_code) DO UPDATE SET " +
                        "  name = EXCLUDED.name, description = EXCLUDED.description, entity_name = EXCLUDED.entity_name, " +
                        "  chart_type = EXCLUDED.chart_type, group_by_field = EXCLUDED.group_by_field, " +
                        "  metric_type = EXCLUDED.metric_type, metric_field = EXCLUDED.metric_field, " +
                        "  filters_json = EXCLUDED.filters_json, status = EXCLUDED.status, " +
                        "  current_version = EXCLUDED.current_version, updated_at = NOW()",
                code, name, description, entityName, chartType, groupByField, metricType, metricField,
                filtersJson, status, versionNumber, createdBy
        );
    }

    @Override
    public void applyReportVersion(String reportCode, String name, String description, String entityName,
                                   String chartType, String groupByField, String metricType, String metricField,
                                   String filtersJson, int versionNumber) {
        jdbc.update(
                "UPDATE meta_reports SET name = ?, description = ?, entity_name = ?, chart_type = ?, " +
                        "group_by_field = ?, metric_type = ?, metric_field = ?, filters_json = ?::jsonb, " +
                        "status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE report_code = ?",
                name, description, entityName, chartType, groupByField, metricType, metricField,
                filtersJson, versionNumber, reportCode
        );
    }

    // ------------------------------------------------------------------------
    // SCREENS
    // ------------------------------------------------------------------------
    @Override
    public List<Map<String, Object>> listScreens(String screenType) {
        if (screenType != null && !screenType.isBlank()) {
            return jdbc.queryForList(
                    SCREEN_SELECT + "FROM meta_screens WHERE screen_type = ? ORDER BY screen_type, screen_code",
                    screenType.toUpperCase()
            );
        }
        return jdbc.queryForList(SCREEN_SELECT + "FROM meta_screens ORDER BY screen_type, screen_code");
    }

    @Override
    public Optional<Map<String, Object>> findScreen(String screenCode) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                SCREEN_SELECT + "FROM meta_screens WHERE screen_code = ?", screenCode
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public void insertDefaultListScreen(String screenCode, String entityName, String title, String subtitle,
                                        String configJson, String createdBy) {
        jdbc.update(
                "INSERT INTO meta_screens (screen_code, screen_type, entity_name, title, subtitle, config_json, status, current_version, created_by, updated_at) " +
                        "VALUES (?, 'LIST', ?, ?, ?, ?::jsonb, 'PUBLISHED', 1, ?, NOW()) " +
                        "ON CONFLICT (screen_code) DO NOTHING",
                screenCode, entityName, title, subtitle, configJson, createdBy
        );
    }

    @Override
    public void upsertScreen(String screenCode, String screenType, String entityName, String title, String subtitle,
                             String titleKey, String subtitleKey, String configJson, String status,
                             int versionNumber, String createdBy) {
        jdbc.update(
                "INSERT INTO meta_screens (screen_code, screen_type, entity_name, title, subtitle, title_key, subtitle_key, config_json, status, current_version, created_by, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (screen_code) DO UPDATE SET " +
                        "  screen_type = EXCLUDED.screen_type, entity_name = EXCLUDED.entity_name, " +
                        "  title = EXCLUDED.title, subtitle = EXCLUDED.subtitle, " +
                        "  title_key = EXCLUDED.title_key, subtitle_key = EXCLUDED.subtitle_key, " +
                        "  config_json = EXCLUDED.config_json, status = EXCLUDED.status, " +
                        "  current_version = EXCLUDED.current_version, updated_at = NOW()",
                screenCode, screenType, entityName, title, subtitle, titleKey, subtitleKey,
                configJson, status, versionNumber, createdBy
        );
    }

    @Override
    public void applyScreenVersion(String screenCode, String title, String subtitle, String titleKey,
                                   String subtitleKey, String configJson, int versionNumber) {
        jdbc.update(
                "UPDATE meta_screens SET title = ?, subtitle = ?, title_key = ?, subtitle_key = ?, " +
                        "config_json = ?::jsonb, status = 'PUBLISHED', current_version = ?, updated_at = NOW() WHERE screen_code = ?",
                title, subtitle, titleKey, subtitleKey, configJson, versionNumber, screenCode
        );
    }
}
