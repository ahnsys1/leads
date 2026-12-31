package com.leads.platform.data.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface DynamicDataRepository {
    long count(String table, String whereSql, List<Object> params);

    List<Map<String, Object>> findAll(String table, String whereSql, String orderBySql,
                                      int limit, int offset, List<Object> params);

    Optional<Map<String, Object>> findById(String table, String id);

    Map<String, Object> insert(String table, List<String> columns, List<Object> values);

    void update(String table, List<String> setClauses, List<Object> values);

    void delete(String table, String id);

    List<Map<String, Object>> lookup(String table, String displayField, String whereSql,
                                     List<Object> params, int limit);

    Optional<Map<String, Object>> findLookupById(String table, String displayField, UUID id,
                                                 String extraWhereSql, List<Object> extraParams);

    List<Map<String, Object>> findManyToManyLinks(String otherTable, String otherDisplayField,
                                                  String joinTable, String myJoinCol, String otherJoinCol,
                                                  UUID recordId, String extraVisibilitySql, List<Object> extraParams);

    void deleteManyToManyLinks(String joinTable, String myJoinCol, UUID recordId);

    void deleteVisibleLeadManyToManyLinks(String joinTable, String myJoinCol, String otherJoinCol,
                                          UUID recordId, String visibilitySql, String username);

    void insertManyToManyLink(String joinTable, String myJoinCol, String otherJoinCol,
                              UUID recordId, UUID targetId);

    boolean valueExists(String table, String column, String value, String excludeId);
}
