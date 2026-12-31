package com.leads.platform.data;

import com.leads.platform.auth.PermissionService;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.events.RecordChangedEvent;
import com.leads.platform.metadata.service.MetadataService;
import com.leads.platform.metadata.service.SchemaDeployerService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class DynamicDataService {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final JdbcTemplate jdbc;
    private final MetadataService meta;
    private final SchemaDeployerService deployer;
    private final ApplicationEventPublisher events;
    private final AuditLogService audit;
    private final PermissionService perms;

    public DynamicDataService(JdbcTemplate jdbc,
                              MetadataService meta,
                              SchemaDeployerService deployer,
                              ApplicationEventPublisher events,
                              AuditLogService audit,
                              PermissionService perms) {
        this.jdbc = jdbc;
        this.meta = meta;
        this.deployer = deployer;
        this.events = events;
        this.audit = audit;
        this.perms = perms;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> list(String entityName,
                                    int page,
                                    int size,
                                    String search,
                                    String searchFields,
                                    String sortBy,
                                    String sortDir,
                                    Map<String, String> exactFilters) {
        Map<String, Object> bundle = meta.getEntityBundle(entityName);
        String table = deployer.sanitizeIdent(String.valueOf(bundle.get("tableName")), "tableName");
        List<Map<String, Object>> fields = (List<Map<String, Object>>) bundle.get("fields");
        Set<String> validCols = new LinkedHashSet<>();
        validCols.add("id");
        validCols.add("created_at");
        validCols.add("updated_at");
        Map<String, String> fieldToCol = new LinkedHashMap<>();
        Map<String, String> colToType = new LinkedHashMap<>();
        List<String> allFieldCols = new ArrayList<>();
        for (Map<String, Object> f : fields) {
            String col = deployer.sanitizeIdent(String.valueOf(f.get("columnName")), "columnName");
            String fieldName = String.valueOf(f.get("fieldName")).trim().toLowerCase();
            String dataType = f.get("dataType") != null ? String.valueOf(f.get("dataType")).trim().toUpperCase() : "";
            validCols.add(col);
            allFieldCols.add(col);
            fieldToCol.put(fieldName, col);
            fieldToCol.put(col, col);
            colToType.put(col, dataType);
        }

        List<String> targetSearchCols = new ArrayList<>();
        if (searchFields != null && !searchFields.isBlank()) {
            for (String raw : searchFields.split(",")) {
                String key = raw.trim().toLowerCase();
                String col = fieldToCol.getOrDefault(key, key);
                if (!col.isEmpty() && validCols.contains(col) && !targetSearchCols.contains(col)) {
                    targetSearchCols.add(col);
                }
            }
        }
        if (targetSearchCols.isEmpty()) {
            targetSearchCols = allFieldCols;
        }

        List<Object> params = new ArrayList<>();
        List<String> where = new ArrayList<>();
        if (search != null && !search.isBlank() && !targetSearchCols.isEmpty()) {
            String trimmedSearch = search.trim();
            String pattern = "%" + trimmedSearch + "%";
            List<String> orParts = new ArrayList<>();
            for (String col : targetSearchCols) {
                String dataType = colToType.getOrDefault(col, "");
                if (isNumericType(dataType)) {
                    Object numericVal = parseNumericValue(trimmedSearch, dataType);
                    if (numericVal != null) {
                        orParts.add(col + " = ?");
                        params.add(numericVal);
                    }
                } else {
                    orParts.add("CAST(" + col + " AS TEXT) ILIKE ?");
                    params.add(pattern);
                }
            }
            if (orParts.isEmpty()) {
                where.add("1 = 0");
            } else {
                where.add("(" + String.join(" OR ", orParts) + ")");
            }
        }
        if (exactFilters != null) {
            for (Map.Entry<String, String> e : exactFilters.entrySet()) {
                if (e.getValue() == null || e.getValue().isBlank()) continue;
                String col = e.getKey();
                if (!validCols.contains(col)) continue;
                where.add("CAST(" + col + " AS TEXT) = ?");
                params.add(e.getValue().trim());
            }
        }

        if ("lead".equals(entityName) && !perms.canSeeAllLeads()) {
            String username = AuditLogService.currentUsername();
            where.add(perms.leadVisibilitySql(table));
            params.add(username);
            params.add(username);
        }

        String whereSql = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int safePage = Math.max(page, 0);
        int offset = safePage * safeSize;

        String orderCol = (sortBy != null && validCols.contains(sortBy)) ? sortBy : "created_at";
        String orderDir = "asc".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";
        String tieBreakOrder = "lead".equals(entityName) && "created_at".equals(orderCol) ? ", id " + orderDir : "";

        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + whereSql,
                Long.class, params.toArray()
        );

        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(safeSize);
        dataParams.add(offset);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM " + table + whereSql + " ORDER BY " + orderCol + " " + orderDir + tieBreakOrder + " LIMIT ? OFFSET ?",
                dataParams.toArray()
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", rows);
        result.put("totalElements", total != null ? total : 0);
        result.put("page", safePage);
        result.put("size", safeSize);
        return result;
    }

    public Map<String, Object> getById(String entityName, String id) {
        Map<String, Object> bundle = meta.getEntityBundle(entityName);
        String table = deployer.sanitizeIdent(String.valueOf(bundle.get("tableName")), "tableName");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM " + table + " WHERE id = ?::uuid", id
        );
        if (rows.isEmpty()) throw ApiException.notFound("Záznam nebyl nalezen.");
        if ("lead".equals(entityName)) {
            perms.requireLeadAccess(id);
        }
        return rows.get(0);
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> create(String entityName, Map<String, Object> payload) {
        Map<String, Object> bundle = meta.getEntityBundle(entityName);
        String table = deployer.sanitizeIdent(String.valueOf(bundle.get("tableName")), "tableName");
        List<Map<String, Object>> fields = (List<Map<String, Object>>) bundle.get("fields");
        List<Map<String, Object>> rules = (List<Map<String, Object>>) bundle.get("validations");

        Map<String, Object> data = new LinkedHashMap<>(payload);
        // Auto-fill owner_username if empty and field exists
        if (fields.stream().anyMatch(f -> "owner_username".equals(f.get("fieldName")))
                && (data.get("owner_username") == null || String.valueOf(data.get("owner_username")).isBlank())) {
            data.put("owner_username", AuditLogService.currentUsername());
        }
        // Auto-fill contact full_name if empty
        if ("contact".equals(entityName) && (data.get("full_name") == null || String.valueOf(data.get("full_name")).isBlank())) {
            String fn = data.get("first_name") != null ? String.valueOf(data.get("first_name")).trim() : "";
            String ln = data.get("last_name") != null ? String.valueOf(data.get("last_name")).trim() : "";
            data.put("full_name", (fn + " " + ln).trim());
        }

        validate(table, fields, rules, data, null);

        List<String> cols = new ArrayList<>();
        List<String> placeholders = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        for (Map<String, Object> f : fields) {
            String fn = String.valueOf(f.get("fieldName"));
            String col = deployer.sanitizeIdent(String.valueOf(f.get("columnName")), "columnName");
            if (!data.containsKey(fn)) continue;
            Object raw = data.get(fn);
            Object converted = convertValue(raw, String.valueOf(f.get("dataType")));
            if (converted == null && raw == null) continue;
            cols.add(col);
            placeholders.add("?");
            values.add(converted);
        }

        if (cols.isEmpty()) {
            throw ApiException.badRequest("Žádná platná pole k uložení.");
        }

        String sql = "INSERT INTO " + table + " (" + String.join(", ", cols) + ") VALUES ("
                + String.join(", ", placeholders) + ") RETURNING *";
        Map<String, Object> created = jdbc.queryForMap(sql, values.toArray());
        String recordId = String.valueOf(created.get("id"));

        audit.log("CREATE", entityName, recordId, Map.of("table", table));
        events.publishEvent(RecordChangedEvent.of(entityName, "ON_CREATE", recordId, new LinkedHashMap<>(created), table));
        return getById(entityName, recordId);
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> update(String entityName, String id, Map<String, Object> payload) {
        Map<String, Object> bundle = meta.getEntityBundle(entityName);
        String table = deployer.sanitizeIdent(String.valueOf(bundle.get("tableName")), "tableName");
        List<Map<String, Object>> fields = (List<Map<String, Object>>) bundle.get("fields");
        List<Map<String, Object>> rules = (List<Map<String, Object>>) bundle.get("validations");

        Map<String, Object> existing = getById(entityName, id);
        Map<String, Object> merged = new LinkedHashMap<>(existing);
        for (Map<String, Object> f : fields) {
            if (Boolean.TRUE.equals(f.get("readOnly")) || Boolean.TRUE.equals(f.get("readOnlyOnUpdate"))) continue;
            String fn = String.valueOf(f.get("fieldName"));
            if (payload.containsKey(fn)) {
                merged.put(fn, payload.get(fn));
            }
        }

        if ("contact".equals(entityName)) {
            String fn = merged.get("first_name") != null ? String.valueOf(merged.get("first_name")).trim() : "";
            String ln = merged.get("last_name") != null ? String.valueOf(merged.get("last_name")).trim() : "";
            if (!fn.isBlank() || !ln.isBlank()) {
                merged.put("full_name", (fn + " " + ln).trim());
                payload.put("full_name", merged.get("full_name"));
            }
        }

        validate(table, fields, rules, merged, id);

        String oldStage = existing.get("stage_code") != null ? String.valueOf(existing.get("stage_code")) : null;
        List<String> sets = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        for (Map<String, Object> f : fields) {
            if (Boolean.TRUE.equals(f.get("readOnly")) || Boolean.TRUE.equals(f.get("readOnlyOnUpdate"))) continue;
            String fn = String.valueOf(f.get("fieldName"));
            if (!payload.containsKey(fn)) continue;
            String col = deployer.sanitizeIdent(String.valueOf(f.get("columnName")), "columnName");
            Object converted = convertValue(payload.get(fn), String.valueOf(f.get("dataType")));
            sets.add(col + " = ?");
            values.add(converted);
        }
        if (sets.isEmpty()) return existing;
        sets.add("updated_at = NOW()");
        values.add(UUID.fromString(id));

        jdbc.update("UPDATE " + table + " SET " + String.join(", ", sets) + " WHERE id = ?", values.toArray());
        Map<String, Object> updated = getById(entityName, id);

        audit.log("UPDATE", entityName, id, Map.of("table", table));
        events.publishEvent(RecordChangedEvent.of(entityName, "ON_UPDATE", id, new LinkedHashMap<>(updated), table));

        String newStage = updated.get("stage_code") != null ? String.valueOf(updated.get("stage_code")) : null;
        if ("opportunity".equals(entityName) && newStage != null && !newStage.equals(oldStage)) {
            events.publishEvent(RecordChangedEvent.of(entityName, "ON_STAGE_CHANGE", id, new LinkedHashMap<>(updated), table));
        }
        return getById(entityName, id);
    }

    @Transactional
    public Map<String, Object> delete(String entityName, String id) {
        Map<String, Object> bundle = meta.getEntityBundle(entityName);
        String table = deployer.sanitizeIdent(String.valueOf(bundle.get("tableName")), "tableName");
        Map<String, Object> existing = getById(entityName, id);
        jdbc.update("DELETE FROM " + table + " WHERE id = ?::uuid", id);
        audit.log("DELETE", entityName, id, Map.of("table", table));
        events.publishEvent(RecordChangedEvent.of(entityName, "ON_DELETE", id, new LinkedHashMap<>(existing), table));
        return Map.of("deleted", true, "id", id);
    }

    public List<Map<String, Object>> lookup(String entityName, String search) {
        return lookup(entityName, search, null);
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> lookup(String entityName, String search, String includeId) {
        Map<String, Object> bundle = meta.getEntityBundle(entityName);
        String table = deployer.sanitizeIdent(String.valueOf(bundle.get("tableName")), "tableName");
        String displayField = deployer.sanitizeIdent(String.valueOf(bundle.get("displayField")), "displayField");
        List<Object> params = new ArrayList<>();
        List<String> where = new ArrayList<>();
        if (search != null && !search.isBlank()) {
            List<String> searchConditions = new ArrayList<>();
            for (Map<String, Object> field : (List<Map<String, Object>>) bundle.get("fields")) {
                String column = deployer.sanitizeIdent(String.valueOf(field.get("columnName")), "columnName");
                searchConditions.add("CAST(" + column + " AS TEXT) ILIKE ?");
                params.add("%" + search.trim() + "%");
            }
            if (!searchConditions.isEmpty()) {
                where.add("(" + String.join(" OR ", searchConditions) + ")");
            }
        }
        if ("lead".equals(entityName) && !perms.canSeeAllLeads()) {
            String username = AuditLogService.currentUsername();
            where.add(perms.leadVisibilitySql(table));
            params.add(username);
            params.add(username);
        }
        String whereSql = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);
        List<Map<String, Object>> rows = new ArrayList<>(jdbc.queryForList(
                "SELECT id::text AS value, COALESCE(CAST(" + displayField + " AS TEXT), id::text) AS label " +
                        "FROM " + table + whereSql + " ORDER BY " + displayField + " LIMIT 200",
                params.toArray()
        ));

        if (includeId != null && !includeId.isBlank()) {
            String trimmedId = includeId.trim();
            boolean alreadyIncluded = rows.stream().anyMatch(r -> trimmedId.equals(String.valueOf(r.get("value"))));
            if (!alreadyIncluded) {
                try {
                    UUID uuid = UUID.fromString(trimmedId);
                    List<Object> incParams = new ArrayList<>();
                    incParams.add(uuid);
                    String incWhere = "id = ?";
                    if ("lead".equals(entityName) && !perms.canSeeAllLeads()) {
                        String username = AuditLogService.currentUsername();
                        incWhere += " AND " + perms.leadVisibilitySql(table);
                        incParams.add(username);
                        incParams.add(username);
                    }
                    List<Map<String, Object>> selected = jdbc.queryForList(
                            "SELECT id::text AS value, COALESCE(CAST(" + displayField + " AS TEXT), id::text) AS label " +
                                    "FROM " + table + " WHERE " + incWhere,
                            incParams.toArray()
                    );
                    if (!selected.isEmpty()) {
                        rows.add(0, selected.get(0));
                    }
                } catch (IllegalArgumentException ignored) {
                    // Ignore malformed includeId
                }
            }
        }
        return rows;
    }

    public Map<String, Object> getManyToManyLinks(String entityName, String id, String relationName) {
        Map<String, Object> rel = resolveManyToMany(entityName, relationName);
        boolean isSource = entityName.equals(rel.get("sourceEntityName"));
        String joinTable = deployer.sanitizeIdent(String.valueOf(rel.get("joinTable")), "joinTable");
        String myJoinCol = deployer.sanitizeIdent(String.valueOf(rel.get(isSource ? "joinSourceColumn" : "joinTargetColumn")), "myJoinCol");
        String otherJoinCol = deployer.sanitizeIdent(String.valueOf(rel.get(isSource ? "joinTargetColumn" : "joinSourceColumn")), "otherJoinCol");
        String otherEntity = String.valueOf(rel.get(isSource ? "targetEntityName" : "sourceEntityName"));
        String otherTable = deployer.sanitizeIdent(String.valueOf(rel.get(isSource ? "targetTableName" : "sourceTableName")), "otherTable");
        String otherDisplayField = deployer.sanitizeIdent(String.valueOf(rel.get(isSource ? "targetDisplayField" : "sourceDisplayField")), "otherDisplayField");

        // Ensure current record exists and user has access
        getById(entityName, id);
        UUID recordUuid = parseUuid(id, "id");

        List<Object> params = new ArrayList<>();
        params.add(recordUuid);
        String visibility = "";
        if ("lead".equals(otherEntity) && !perms.canSeeAllLeads()) {
            String username = AuditLogService.currentUsername();
            visibility = " AND " + perms.leadVisibilitySql("t");
            params.add(username);
            params.add(username);
        }

        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT t.id::text AS id, COALESCE(CAST(t." + otherDisplayField + " AS TEXT), t.id::text) AS label " +
                        "FROM " + otherTable + " t " +
                        "JOIN " + joinTable + " j ON j." + otherJoinCol + " = t.id " +
                        "WHERE j." + myJoinCol + " = ?" + visibility + " " +
                        "ORDER BY label",
                params.toArray()
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("relation", rel);
        result.put("otherEntityName", otherEntity);
        result.put("otherDisplayField", otherDisplayField);
        result.put("items", items);
        return result;
    }

    @Transactional
    public Map<String, Object> updateManyToManyLinks(String entityName, String id, String relationName, List<String> targetIds) {
        Map<String, Object> rel = resolveManyToMany(entityName, relationName);
        boolean isSource = entityName.equals(rel.get("sourceEntityName"));
        String joinTable = deployer.sanitizeIdent(String.valueOf(rel.get("joinTable")), "joinTable");
        String myJoinCol = deployer.sanitizeIdent(String.valueOf(rel.get(isSource ? "joinSourceColumn" : "joinTargetColumn")), "myJoinCol");
        String otherJoinCol = deployer.sanitizeIdent(String.valueOf(rel.get(isSource ? "joinTargetColumn" : "joinSourceColumn")), "otherJoinCol");
        String otherEntity = String.valueOf(rel.get(isSource ? "targetEntityName" : "sourceEntityName"));

        // Ensure current record exists and user has access
        getById(entityName, id);
        UUID recordUuid = parseUuid(id, "id");

        List<String> cleanIds = targetIds == null ? List.of() : targetIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();

        if ("lead".equals(otherEntity) && !perms.canSeeAllLeads()) {
            for (String tid : cleanIds) {
                perms.requireLeadAccess(tid);
            }
            String username = AuditLogService.currentUsername();
            jdbc.update(
                    "DELETE FROM " + joinTable + " j USING leads l " +
                            "WHERE j." + otherJoinCol + " = l.id AND j." + myJoinCol + " = ? AND " + perms.leadVisibilitySql("l"),
                    recordUuid, username, username
            );
        } else {
            jdbc.update("DELETE FROM " + joinTable + " WHERE " + myJoinCol + " = ?", recordUuid);
        }

        for (String tid : cleanIds) {
            jdbc.update(
                    "INSERT INTO " + joinTable + " (" + myJoinCol + ", " + otherJoinCol + ") VALUES (?, ?) ON CONFLICT DO NOTHING",
                    recordUuid, parseUuid(tid, "targetId")
            );
        }

        audit.log("UPDATE_RELATION_MN", joinTable, id, Map.of("relation", relationName, "count", cleanIds.size()));
        return getManyToManyLinks(entityName, id, relationName);
    }

    private Map<String, Object> resolveManyToMany(String entityName, String relationName) {
        Map<String, Object> rel = meta.getRelationByName(relationName);
        if (!"MANY_TO_MANY".equalsIgnoreCase(String.valueOf(rel.get("relationType")))) {
            throw ApiException.badRequest("Vazba '" + relationName + "' není typu MANY_TO_MANY.");
        }
        boolean matches = entityName.equals(rel.get("sourceEntityName")) || entityName.equals(rel.get("targetEntityName"));
        if (!matches) {
            throw ApiException.badRequest("Vazba '" + relationName + "' nepatří k entitě '" + entityName + "'.");
        }
        return rel;
    }

    private static UUID parseUuid(String raw, String label) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Neplatné UUID pro parametr '" + label + "'.");
        }
    }

    private void validate(String table,
                          List<Map<String, Object>> fields,
                          List<Map<String, Object>> rules,
                          Map<String, Object> data,
                          String excludeId) {
        Map<String, String> fieldToCol = new LinkedHashMap<>();
        for (Map<String, Object> f : fields) {
            String fn = String.valueOf(f.get("fieldName"));
            String col = deployer.sanitizeIdent(String.valueOf(f.get("columnName")), "columnName");
            fieldToCol.put(fn, col);
        }

        Map<String, String> errors = new LinkedHashMap<>();
        for (Map<String, Object> rule : rules) {
            if (Boolean.FALSE.equals(rule.get("active"))) continue;
            String fn = String.valueOf(rule.get("fieldName"));
            String ruleType = String.valueOf(rule.get("ruleType")).toUpperCase();
            String ruleVal = rule.get("ruleValue") != null ? String.valueOf(rule.get("ruleValue")) : null;
            String msg = String.valueOf(rule.get("errorMessage"));

            Object raw = data.get(fn);
            String strVal = raw != null ? String.valueOf(raw).trim() : "";

            switch (ruleType) {
                case "REQUIRED" -> {
                    if (strVal.isEmpty()) errors.putIfAbsent(fn, msg);
                }
                case "MIN_LENGTH" -> {
                    if (!strVal.isEmpty() && ruleVal != null && strVal.length() < Integer.parseInt(ruleVal)) {
                        errors.putIfAbsent(fn, msg);
                    }
                }
                case "MAX_LENGTH" -> {
                    if (!strVal.isEmpty() && ruleVal != null && strVal.length() > Integer.parseInt(ruleVal)) {
                        errors.putIfAbsent(fn, msg);
                    }
                }
                case "MIN" -> {
                    if (!strVal.isEmpty() && ruleVal != null) {
                        try {
                            if (new BigDecimal(strVal).compareTo(new BigDecimal(ruleVal)) < 0) {
                                errors.putIfAbsent(fn, msg);
                            }
                        } catch (NumberFormatException e) {
                            errors.putIfAbsent(fn, msg);
                        }
                    }
                }
                case "MAX" -> {
                    if (!strVal.isEmpty() && ruleVal != null) {
                        try {
                            if (new BigDecimal(strVal).compareTo(new BigDecimal(ruleVal)) > 0) {
                                errors.putIfAbsent(fn, msg);
                            }
                        } catch (NumberFormatException e) {
                            errors.putIfAbsent(fn, msg);
                        }
                    }
                }
                case "EMAIL" -> {
                    if (!strVal.isEmpty() && !EMAIL_PATTERN.matcher(strVal).matches()) {
                        errors.putIfAbsent(fn, msg);
                    }
                }
                case "REGEX" -> {
                    if (!strVal.isEmpty() && ruleVal != null && !Pattern.matches(ruleVal, strVal)) {
                        errors.putIfAbsent(fn, msg);
                    }
                }
                case "UNIQUE" -> {
                    if (!strVal.isEmpty()) {
                        String col = fieldToCol.getOrDefault(fn, deployer.sanitizeIdent(fn, "fieldName"));
                        if (valueExists(table, col, strVal, excludeId)) {
                            errors.putIfAbsent(fn, msg);
                        }
                    }
                }
                default -> {}
            }
        }

        // Enforce meta_fields.unique_value even if no explicit UNIQUE validation rule exists
        for (Map<String, Object> f : fields) {
            if (!Boolean.TRUE.equals(f.get("uniqueValue"))) continue;
            String fn = String.valueOf(f.get("fieldName"));
            if (errors.containsKey(fn)) continue;
            Object raw = data.get(fn);
            String strVal = raw != null ? String.valueOf(raw).trim() : "";
            if (strVal.isEmpty()) continue;
            String col = fieldToCol.get(fn);
            if (valueExists(table, col, strVal, excludeId)) {
                String displayName = f.get("displayName") != null ? String.valueOf(f.get("displayName")) : fn;
                errors.putIfAbsent(fn, "Hodnota pole '" + displayName + "' musí být unikátní.");
            }
        }

        if (!errors.isEmpty()) {
            throw ApiException.validation("Formulář obsahuje neplatné údaje.", errors);
        }
    }

    private boolean valueExists(String table, String col, String strVal, String excludeId) {
        String sql = excludeId == null
                ? "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE CAST(" + col + " AS TEXT) = ?)"
                : "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE CAST(" + col + " AS TEXT) = ? AND id <> ?::uuid)";
        Boolean exists = excludeId == null
                ? jdbc.queryForObject(sql, Boolean.class, strVal)
                : jdbc.queryForObject(sql, Boolean.class, strVal, excludeId);
        return Boolean.TRUE.equals(exists);
    }

    private boolean isNumericType(String dataType) {
        return "INTEGER".equals(dataType) || "BIGINT".equals(dataType) || "DECIMAL".equals(dataType);
    }

    private Object parseNumericValue(String value, String dataType) {
        try {
            return switch (dataType) {
                case "INTEGER" -> Integer.valueOf(value);
                case "BIGINT" -> Long.valueOf(value);
                default -> new BigDecimal(value);
            };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Object convertValue(Object raw, String dataType) {
        if (raw == null) return null;
        String s = String.valueOf(raw).trim();
        if (s.isEmpty() && !"STRING".equalsIgnoreCase(dataType) && !"TEXT".equalsIgnoreCase(dataType)) {
            return null;
        }
        return switch (dataType.toUpperCase()) {
            case "INTEGER" -> Integer.parseInt(s);
            case "BIGINT" -> Long.parseLong(s);
            case "DECIMAL" -> new BigDecimal(s);
            case "BOOLEAN" -> Boolean.TRUE.equals(raw) || "true".equalsIgnoreCase(s);
            case "DATE" -> Date.valueOf(LocalDate.parse(s.length() >= 10 ? s.substring(0, 10) : s));
            case "UUID_REF" -> s.isBlank() ? null : UUID.fromString(s);
            default -> raw instanceof String ? raw : s;
        };
    }
}
