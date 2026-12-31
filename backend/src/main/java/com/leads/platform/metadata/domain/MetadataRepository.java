package com.leads.platform.metadata.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface MetadataRepository {
    // Entities
    List<Map<String, Object>> listEntities();

    int countFields(String entityId);

    int countRelations(String entityId);

    int countValidations(String entityId);

    Optional<Map<String, Object>> findEntityByName(String entityName);

    Optional<Map<String, Object>> findEntityRowByName(String entityName);

    boolean entityNameExists(String entityName);

    boolean tableNameExists(String tableName);

    boolean physicalTableExists(String tableName);

    void renamePhysicalTable(String oldTableName, String newTableName);

    void dropPhysicalTable(String tableName);

    UUID insertEntity(String entityName, String tableName, String displayName, String pluralName,
                      String description, String moduleCode, String icon, String displayField, String createdBy);

    void updateEntity(String entityId, String entityName, String tableName, String displayName,
                      String pluralName, String description, String moduleCode);

    void touchEntity(String entityId);

    void updateEntityDeploymentStatus(String entityName, Object currentVersion);

    void deleteEntity(String entityId);

    void renameDependentMetadata(String oldEntityName, String newEntityName);

    void deleteDependentMetadata(String entityName);

    // RBAC module sync
    boolean moduleExists(String code);

    void createCustomModuleWithAdminPermissions(String moduleCode, String pluralName, String description,
                                                String icon, String entityName);

    void renameCustomModule(String oldEntityName, String newEntityName, String pluralName, String description);

    void updateCustomModuleDisplay(String entityName, String pluralName, String description);

    // Fields
    List<Map<String, Object>> listFields(String entityId);

    boolean fieldExists(Object entityId, String fieldName);

    void insertDefaultDisplayField(UUID entityId, String displayField);

    void insertUuidRefField(Object entityId, String fieldName, String label, boolean unique);

    void markFieldUnique(Object entityId, String fieldName);

    void insertField(String entityId, String fieldName, String columnName, String displayName, String dataType,
                     Integer length, boolean nullable, boolean uniqueValue, String defaultValue, String enumJson,
                     boolean indexed, boolean listVisible, boolean formVisible, boolean readOnly,
                     boolean readOnlyOnUpdate, int sortOrder);

    void upsertField(String entityId, String fieldName, String columnName, String displayName, String dataType,
                     Integer length, boolean nullable, boolean uniqueValue, String defaultValue, String enumJson,
                     boolean indexed, boolean listVisible, boolean formVisible, boolean readOnly,
                     boolean readOnlyOnUpdate, int sortOrder);

    void deleteFieldsByEntityId(String entityId);

    void deleteField(String fieldId);

    // Relations
    List<Map<String, Object>> listRelationsByEntityId(String entityId);

    Optional<Map<String, Object>> findRelationHeaderById(String relationId);

    Optional<Map<String, Object>> findRelationByName(String relationName);

    void insertRelation(String name, Object sourceEntityId, Object targetEntityId, String relationType,
                        String sourceColumn, String targetColumn, String joinTable, String joinSourceColumn,
                        String joinTargetColumn, String displayLabel, String inverseLabel,
                        String targetDisplayField, String onDeleteAction);

    void deleteRelation(String relationId);

    // Validation rules
    List<Map<String, Object>> listValidationRules(String entityId);

    boolean validationRuleExists(Object entityId, String fieldName, String ruleType);

    void insertValidationRule(Object entityId, String fieldName, String ruleType, String ruleValue,
                              String errorMessage, boolean active);

    void deleteValidationRulesByEntityId(String entityId);

    void deleteValidationRule(String ruleId);

    // Forms
    List<Map<String, Object>> listFormsByEntityName(String entityName);

    List<Map<String, Object>> listForms(String entityName);

    void clearDefaultForm(String entityName);

    void upsertForm(String formCode, String entityName, String name, String description, boolean isDefault,
                    String layoutJson, String status, int versionNumber, String createdBy);

    void applyFormVersion(String formCode, String name, String description, boolean isDefault,
                          String layoutJson, int versionNumber);

    // Workflows
    List<Map<String, Object>> listWorkflows();

    void upsertWorkflow(String code, String name, String description, String entityName, String triggerEvent,
                        String conditionsJson, String actionsJson, boolean active, String status,
                        int versionNumber, String createdBy);

    void applyWorkflowVersion(String workflowCode, String name, String description, String entityName,
                              String triggerEvent, String conditionsJson, String actionsJson,
                              boolean active, int versionNumber);

    // Reports
    List<Map<String, Object>> listReports();

    void upsertReport(String code, String name, String description, String entityName, String chartType,
                      String groupByField, String metricType, String metricField, String filtersJson,
                      String status, int versionNumber, String createdBy);

    void applyReportVersion(String reportCode, String name, String description, String entityName,
                            String chartType, String groupByField, String metricType, String metricField,
                            String filtersJson, int versionNumber);

    // Screens
    List<Map<String, Object>> listScreens(String screenType);

    Optional<Map<String, Object>> findScreen(String screenCode);

    void insertDefaultListScreen(String screenCode, String entityName, String title, String subtitle,
                                 String configJson, String createdBy);

    void upsertScreen(String screenCode, String screenType, String entityName, String title, String subtitle,
                      String titleKey, String subtitleKey, String configJson, String status,
                      int versionNumber, String createdBy);

    void applyScreenVersion(String screenCode, String title, String subtitle, String titleKey,
                            String subtitleKey, String configJson, int versionNumber);
}
