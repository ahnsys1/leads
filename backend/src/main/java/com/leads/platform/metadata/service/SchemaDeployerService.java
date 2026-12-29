package com.leads.platform.metadata.service;

import com.leads.platform.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Safely generates and applies PostgreSQL DDL strictly from validated metadata.
 * All identifiers are restricted to [a-z][a-z0-9_]* to prevent SQL injection.
 */
@Service
public class SchemaDeployerService {
    private static final Pattern SAFE_IDENT = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    private final JdbcTemplate jdbc;

    public SchemaDeployerService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String sanitizeIdent(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.badRequest("Identifikátor '" + label + "' nesmí být prázdný.");
        }
        String normalized = raw.trim().toLowerCase().replaceAll("[^a-z0-9_]", "_");
        if (!SAFE_IDENT.matcher(normalized).matches()) {
            throw ApiException.badRequest("Neplatný identifikátor '" + raw + "' pro " + label + " (povoleno: a-z, 0-9, _).");
        }
        return normalized;
    }

    public List<String> deployEntity(Map<String, Object> entity,
                                     List<Map<String, Object>> fields,
                                     List<Map<String, Object>> relations) {
        String table = sanitizeIdent(String.valueOf(entity.get("tableName")), "tableName");
        List<String> log = new ArrayList<>();

        Boolean tableExists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                Boolean.class, table
        );

        if (!Boolean.TRUE.equals(tableExists)) {
            StringBuilder ddl = new StringBuilder("CREATE TABLE ").append(table).append(" (\n");
            ddl.append("    id UUID PRIMARY KEY DEFAULT gen_random_uuid()");
            for (Map<String, Object> f : fields) {
                String col = sanitizeIdent(String.valueOf(f.get("columnName")), "columnName");
                if ("id".equals(col) || "created_at".equals(col) || "updated_at".equals(col)) continue;
                ddl.append(",\n    ").append(col).append(" ").append(columnDefinition(f));
            }
            ddl.append(",\n    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()");
            ddl.append(",\n    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()\n)");
            String sql = ddl.toString();
            jdbc.execute(sql);
            log.add("CREATE TABLE " + table + " (" + fields.size() + " fields)");
        } else {
            for (Map<String, Object> f : fields) {
                String col = sanitizeIdent(String.valueOf(f.get("columnName")), "columnName");
                if ("id".equals(col) || "created_at".equals(col) || "updated_at".equals(col)) continue;
                Boolean colExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ? AND column_name = ?)",
                        Boolean.class, table, col
                );
                if (!Boolean.TRUE.equals(colExists)) {
                    // Add new columns as nullable-safe when table may already have data
                    String sql = "ALTER TABLE " + table + " ADD COLUMN " + col + " " + sqlType(f);
                    jdbc.execute(sql);
                    log.add("ALTER TABLE " + table + " ADD COLUMN " + col);
                }
            }
        }

        // Indexes and UNIQUE constraints
        for (Map<String, Object> f : fields) {
            String col = sanitizeIdent(String.valueOf(f.get("columnName")), "columnName");
            if ("id".equals(col) || "created_at".equals(col) || "updated_at".equals(col)) continue;

            String idxName = sanitizeIdent("idx_" + table + "_" + col, "indexName");
            List<String> existingIdxNames = jdbc.queryForList(
                    "SELECT ic.relname " +
                            "FROM pg_index i " +
                            "JOIN pg_class tc ON tc.oid = i.indrelid " +
                            "JOIN pg_namespace ns ON ns.oid = tc.relnamespace " +
                            "JOIN pg_class ic ON ic.oid = i.indexrelid " +
                            "JOIN pg_attribute a ON a.attrelid = tc.oid AND a.attnum = i.indkey[0] " +
                            "WHERE ns.nspname = 'public' AND tc.relname = ? " +
                            "  AND i.indisprimary = FALSE AND i.indisunique = FALSE " +
                            "  AND i.indnatts = 1 AND a.attname = ? " +
                            "  AND NOT EXISTS (SELECT 1 FROM pg_constraint c WHERE c.conindid = i.indexrelid)",
                    String.class, table, col
            );
            if (Boolean.TRUE.equals(f.get("indexed"))) {
                if (existingIdxNames.isEmpty()) {
                    jdbc.execute("CREATE INDEX IF NOT EXISTS " + idxName + " ON " + table + "(" + col + ")");
                    log.add("CREATE INDEX " + idxName + " (" + col + ")");
                }
            } else {
                for (String existingIdx : existingIdxNames) {
                    String safeIdx = sanitizeIdent(existingIdx, "indexName");
                    jdbc.execute("DROP INDEX IF EXISTS " + safeIdx);
                    log.add("DROP INDEX " + safeIdx);
                }
            }

            String uqName = sanitizeIdent("uq_" + table + "_" + col, "uniqueConstraintName");
            Boolean hasAnyUniqueOnCol = jdbc.queryForObject(
                    "SELECT EXISTS (" +
                            "  SELECT 1 FROM information_schema.table_constraints tc " +
                            "  JOIN information_schema.key_column_usage kcu " +
                            "    ON tc.constraint_name = kcu.constraint_name AND tc.table_schema = kcu.table_schema AND tc.table_name = kcu.table_name " +
                            "  WHERE tc.table_schema = 'public' AND tc.table_name = ? AND tc.constraint_type = 'UNIQUE' " +
                            "    AND kcu.column_name = ? " +
                            "    AND (SELECT COUNT(*) FROM information_schema.key_column_usage k2 " +
                            "         WHERE k2.constraint_name = tc.constraint_name AND k2.table_schema = tc.table_schema AND k2.table_name = tc.table_name) = 1" +
                            ")",
                    Boolean.class, table, col
            );
            if (Boolean.TRUE.equals(f.get("uniqueValue"))) {
                if (!Boolean.TRUE.equals(hasAnyUniqueOnCol)) {
                    jdbc.execute("ALTER TABLE " + table + " ADD CONSTRAINT " + uqName + " UNIQUE (" + col + ")");
                    log.add("ADD UNIQUE " + uqName + " (" + col + ")");
                }
            } else {
                Boolean managedUqExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE table_schema = 'public' AND table_name = ? AND constraint_name = ? AND constraint_type = 'UNIQUE')",
                        Boolean.class, table, uqName
                );
                if (Boolean.TRUE.equals(managedUqExists)) {
                    jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT " + uqName);
                    log.add("DROP UNIQUE " + uqName);
                }
            }
        }

        // Foreign keys for MANY_TO_ONE / ONE_TO_ONE relations where this entity is the source
        String entityName = String.valueOf(entity.get("entityName"));
        for (Map<String, Object> rel : relations) {
            if (!entityName.equals(rel.get("sourceEntityName"))) continue;
            String targetTable = sanitizeIdent(String.valueOf(rel.get("targetTableName")), "targetTableName");
            String sourceCol = sanitizeIdent(String.valueOf(rel.get("sourceColumn")), "sourceColumn");
            String targetCol = sanitizeIdent(String.valueOf(rel.get("targetColumn")), "targetColumn");
            String fkName = sanitizeIdent("fk_" + table + "_" + sourceCol, "fkName");
            String onDelete = sanitizeOnDelete(String.valueOf(rel.get("onDeleteAction")));

            Boolean targetExists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                    Boolean.class, targetTable
            );
            Boolean fkExists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE table_schema = 'public' AND table_name = ? AND constraint_name = ?)",
                    Boolean.class, table, fkName
            );
            if (Boolean.TRUE.equals(targetExists) && !Boolean.TRUE.equals(fkExists)) {
                Boolean colExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ? AND column_name = ?)",
                        Boolean.class, table, sourceCol
                );
                if (!Boolean.TRUE.equals(colExists)) {
                    jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + sourceCol + " UUID");
                    log.add("ALTER TABLE " + table + " ADD COLUMN " + sourceCol + " UUID");
                }
                String fkSql = "ALTER TABLE " + table + " ADD CONSTRAINT " + fkName
                        + " FOREIGN KEY (" + sourceCol + ") REFERENCES " + targetTable + "(" + targetCol + ")"
                        + " ON DELETE " + onDelete;
                jdbc.execute(fkSql);
                log.add("ADD FK " + fkName + " -> " + targetTable + "(" + targetCol + ")");
            }
        }

        jdbc.update("UPDATE meta_entities SET deployed = TRUE, updated_at = NOW() WHERE entity_name = ?", entityName);
        if (log.isEmpty()) {
            log.add("Schema table '" + table + "' is already up to date.");
        }
        return log;
    }

    private String columnDefinition(Map<String, Object> f) {
        StringBuilder sb = new StringBuilder(sqlType(f));
        if (Boolean.FALSE.equals(f.get("nullable"))) {
            sb.append(" NOT NULL");
        }
        if (Boolean.TRUE.equals(f.get("uniqueValue"))) {
            sb.append(" UNIQUE");
        }
        Object def = f.get("defaultValue");
        if (def != null && !String.valueOf(def).isBlank()) {
            String d = String.valueOf(def).trim();
            String type = String.valueOf(f.get("dataType")).toUpperCase();
            if ("INTEGER".equals(type) || "BIGINT".equals(type) || "DECIMAL".equals(type)) {
                if (d.matches("^-?[0-9]+(\\.[0-9]+)?$")) sb.append(" DEFAULT ").append(d);
            } else if ("BOOLEAN".equals(type)) {
                if ("true".equalsIgnoreCase(d) || "false".equalsIgnoreCase(d)) sb.append(" DEFAULT ").append(d.toUpperCase());
            } else if (!d.contains("'")) {
                sb.append(" DEFAULT '").append(d).append("'");
            }
        }
        return sb.toString();
    }

    private String sqlType(Map<String, Object> f) {
        String type = String.valueOf(f.get("dataType")).toUpperCase();
        int len = f.get("length") instanceof Number n && n.intValue() > 0 ? Math.min(n.intValue(), 4000) : 255;
        return switch (type) {
            case "STRING", "EMAIL", "PHONE", "URL", "ENUM" -> "VARCHAR(" + len + ")";
            case "TEXT" -> "TEXT";
            case "INTEGER" -> "INT";
            case "BIGINT" -> "BIGINT";
            case "DECIMAL" -> "NUMERIC(14,2)";
            case "BOOLEAN" -> "BOOLEAN";
            case "DATE" -> "DATE";
            case "DATETIME" -> "TIMESTAMPTZ";
            case "UUID_REF" -> "UUID";
            default -> "VARCHAR(255)";
        };
    }

    private String sanitizeOnDelete(String raw) {
        if (raw == null) return "SET NULL";
        return switch (raw.toUpperCase().trim()) {
            case "CASCADE" -> "CASCADE";
            case "RESTRICT" -> "RESTRICT";
            case "NO ACTION" -> "NO ACTION";
            default -> "SET NULL";
        };
    }
}
