package com.leads.platform.metadata.infrastructure;

import com.leads.platform.common.ApiException;
import com.leads.platform.metadata.domain.SchemaDeployer;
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
public class SchemaDeployerService implements SchemaDeployer {
    private static final Pattern SAFE_IDENT = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    private final JdbcTemplate jdbc;

    public SchemaDeployerService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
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

    @Override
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

        // Foreign keys, unique constraints (1:1), inverse FKs (1:N), and join tables (M:N)
        String entityName = String.valueOf(entity.get("entityName"));
        for (Map<String, Object> rel : relations) {
            String relType = rel.get("relationType") != null
                    ? String.valueOf(rel.get("relationType")).toUpperCase().trim()
                    : "MANY_TO_ONE";
            boolean isSource = entityName.equals(rel.get("sourceEntityName"));

            if ("MANY_TO_MANY".equals(relType)) {
                Object rawJoinTable = rel.get("joinTable");
                Object rawJoinSrc = rel.get("joinSourceColumn");
                Object rawJoinTgt = rel.get("joinTargetColumn");
                if (rawJoinTable == null || rawJoinSrc == null || rawJoinTgt == null) continue;
                String joinTable = sanitizeIdent(String.valueOf(rawJoinTable), "joinTable");
                String joinSrcCol = sanitizeIdent(String.valueOf(rawJoinSrc), "joinSourceColumn");
                String joinTgtCol = sanitizeIdent(String.valueOf(rawJoinTgt), "joinTargetColumn");
                String sourceTable = sanitizeIdent(String.valueOf(rel.get("sourceTableName")), "sourceTableName");
                String targetTable = sanitizeIdent(String.valueOf(rel.get("targetTableName")), "targetTableName");

                Boolean srcExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                        Boolean.class, sourceTable
                );
                Boolean tgtExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                        Boolean.class, targetTable
                );
                Boolean joinExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                        Boolean.class, joinTable
                );
                if (Boolean.TRUE.equals(srcExists) && Boolean.TRUE.equals(tgtExists) && !Boolean.TRUE.equals(joinExists)) {
                    String joinSql = "CREATE TABLE " + joinTable + " (\n"
                            + "    " + joinSrcCol + " UUID NOT NULL REFERENCES " + sourceTable + "(id) ON DELETE CASCADE,\n"
                            + "    " + joinTgtCol + " UUID NOT NULL REFERENCES " + targetTable + "(id) ON DELETE CASCADE,\n"
                            + "    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),\n"
                            + "    PRIMARY KEY (" + joinSrcCol + ", " + joinTgtCol + ")\n)";
                    jdbc.execute(joinSql);
                    String joinIdx = sanitizeIdent("idx_" + joinTable + "_" + joinTgtCol, "joinIndexName");
                    jdbc.execute("CREATE INDEX IF NOT EXISTS " + joinIdx + " ON " + joinTable + "(" + joinTgtCol + ")");
                    log.add("CREATE TABLE " + joinTable + " (M:N " + sourceTable + " <-> " + targetTable + ")");
                }
                continue;
            }

            if (!isSource) continue;

            if ("ONE_TO_MANY".equals(relType)) {
                String targetTable = sanitizeIdent(String.valueOf(rel.get("targetTableName")), "targetTableName");
                String sourceCol = sanitizeIdent(String.valueOf(rel.get("sourceColumn")), "sourceColumn");
                String targetCol = sanitizeIdent(String.valueOf(rel.get("targetColumn")), "targetColumn");
                String fkName = sanitizeIdent("fk_" + targetTable + "_" + targetCol, "fkName");
                String onDelete = sanitizeOnDelete(String.valueOf(rel.get("onDeleteAction")));

                Boolean targetExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                        Boolean.class, targetTable
                );
                Boolean fkExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE table_schema = 'public' AND table_name = ? AND constraint_name = ?)",
                        Boolean.class, targetTable, fkName
                );
                if (Boolean.TRUE.equals(targetExists) && !Boolean.TRUE.equals(fkExists)) {
                    Boolean colExists = jdbc.queryForObject(
                            "SELECT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ? AND column_name = ?)",
                            Boolean.class, targetTable, targetCol
                    );
                    if (!Boolean.TRUE.equals(colExists)) {
                        jdbc.execute("ALTER TABLE " + targetTable + " ADD COLUMN " + targetCol + " UUID");
                        log.add("ALTER TABLE " + targetTable + " ADD COLUMN " + targetCol + " UUID");
                    }
                    String fkSql = "ALTER TABLE " + targetTable + " ADD CONSTRAINT " + fkName
                            + " FOREIGN KEY (" + targetCol + ") REFERENCES " + table + "(" + sourceCol + ")"
                            + " ON DELETE " + onDelete;
                    jdbc.execute(fkSql);
                    log.add("ADD FK " + fkName + " -> " + table + "(" + sourceCol + ")");
                }
                continue;
            }

            // MANY_TO_ONE or ONE_TO_ONE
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

            if ("ONE_TO_ONE".equals(relType)) {
                String uqIdx = sanitizeIdent("uq_" + table + "_" + sourceCol, "uniqueIndexName");
                jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS " + uqIdx + " ON " + table + "(" + sourceCol + ") WHERE " + sourceCol + " IS NOT NULL");
                log.add("ENSURE UNIQUE INDEX " + uqIdx + " (1:1)");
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
