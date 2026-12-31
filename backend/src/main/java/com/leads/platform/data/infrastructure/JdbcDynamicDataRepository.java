package com.leads.platform.data.infrastructure;

import com.leads.platform.data.domain.DynamicDataRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcDynamicDataRepository implements DynamicDataRepository {
    private final JdbcTemplate jdbc;

    public JdbcDynamicDataRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long count(String table, String whereSql, List<Object> params) {
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + whereSql,
                Long.class, params.toArray()
        );
        return total != null ? total : 0L;
    }

    @Override
    public List<Map<String, Object>> findAll(String table, String whereSql, String orderBySql,
                                             int limit, int offset, List<Object> params) {
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(limit);
        dataParams.add(offset);
        return jdbc.queryForList(
                "SELECT * FROM " + table + whereSql + " ORDER BY " + orderBySql + " LIMIT ? OFFSET ?",
                dataParams.toArray()
        );
    }

    @Override
    public Optional<Map<String, Object>> findById(String table, String id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM " + table + " WHERE id = ?::uuid", id
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public Map<String, Object> insert(String table, List<String> columns, List<Object> values) {
        List<String> placeholders = Collections.nCopies(columns.size(), "?");
        String sql = "INSERT INTO " + table + " (" + String.join(", ", columns) + ") VALUES ("
                + String.join(", ", placeholders) + ") RETURNING *";
        return jdbc.queryForMap(sql, values.toArray());
    }

    @Override
    public void update(String table, List<String> setClauses, List<Object> values) {
        jdbc.update("UPDATE " + table + " SET " + String.join(", ", setClauses) + " WHERE id = ?", values.toArray());
    }

    @Override
    public void delete(String table, String id) {
        jdbc.update("DELETE FROM " + table + " WHERE id = ?::uuid", id);
    }

    @Override
    public List<Map<String, Object>> lookup(String table, String displayField, String whereSql,
                                            List<Object> params, int limit) {
        return new ArrayList<>(jdbc.queryForList(
                "SELECT id::text AS value, COALESCE(CAST(" + displayField + " AS TEXT), id::text) AS label " +
                        "FROM " + table + whereSql + " ORDER BY " + displayField + " LIMIT " + limit,
                params.toArray()
        ));
    }

    @Override
    public Optional<Map<String, Object>> findLookupById(String table, String displayField, UUID id,
                                                        String extraWhereSql, List<Object> extraParams) {
        List<Object> params = new ArrayList<>();
        params.add(id);
        if (extraParams != null && !extraParams.isEmpty()) {
            params.addAll(extraParams);
        }
        String where = "id = ?" + (extraWhereSql == null ? "" : extraWhereSql);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text AS value, COALESCE(CAST(" + displayField + " AS TEXT), id::text) AS label " +
                        "FROM " + table + " WHERE " + where,
                params.toArray()
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public List<Map<String, Object>> findManyToManyLinks(String otherTable, String otherDisplayField,
                                                         String joinTable, String myJoinCol, String otherJoinCol,
                                                         UUID recordId, String extraVisibilitySql, List<Object> extraParams) {
        List<Object> params = new ArrayList<>();
        params.add(recordId);
        if (extraParams != null && !extraParams.isEmpty()) {
            params.addAll(extraParams);
        }
        String visibility = extraVisibilitySql == null ? "" : extraVisibilitySql;
        return jdbc.queryForList(
                "SELECT t.id::text AS id, COALESCE(CAST(t." + otherDisplayField + " AS TEXT), t.id::text) AS label " +
                        "FROM " + otherTable + " t " +
                        "JOIN " + joinTable + " j ON j." + otherJoinCol + " = t.id " +
                        "WHERE j." + myJoinCol + " = ?" + visibility + " " +
                        "ORDER BY label",
                params.toArray()
        );
    }

    @Override
    public void deleteManyToManyLinks(String joinTable, String myJoinCol, UUID recordId) {
        jdbc.update("DELETE FROM " + joinTable + " WHERE " + myJoinCol + " = ?", recordId);
    }

    @Override
    public void deleteVisibleLeadManyToManyLinks(String joinTable, String myJoinCol, String otherJoinCol,
                                                 UUID recordId, String visibilitySql, String username) {
        jdbc.update(
                "DELETE FROM " + joinTable + " j USING leads l " +
                        "WHERE j." + otherJoinCol + " = l.id AND j." + myJoinCol + " = ? AND " + visibilitySql,
                recordId, username, username
        );
    }

    @Override
    public void insertManyToManyLink(String joinTable, String myJoinCol, String otherJoinCol,
                                     UUID recordId, UUID targetId) {
        jdbc.update(
                "INSERT INTO " + joinTable + " (" + myJoinCol + ", " + otherJoinCol + ") VALUES (?, ?) ON CONFLICT DO NOTHING",
                recordId, targetId
        );
    }

    @Override
    public boolean valueExists(String table, String column, String value, String excludeId) {
        String sql = excludeId == null
                ? "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE CAST(" + column + " AS TEXT) = ?)"
                : "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE CAST(" + column + " AS TEXT) = ? AND id <> ?::uuid)";
        Boolean exists = excludeId == null
                ? jdbc.queryForObject(sql, Boolean.class, value)
                : jdbc.queryForObject(sql, Boolean.class, value, excludeId);
        return Boolean.TRUE.equals(exists);
    }
}
