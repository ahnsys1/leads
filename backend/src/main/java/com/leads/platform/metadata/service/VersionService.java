package com.leads.platform.metadata.service;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.JsonHelper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Universal versioning service for all metadata artifacts:
 * ENTITY, FORM, WORKFLOW, REPORT, RBAC, BUNDLE.
 */
@Service
public class VersionService {
    private final JdbcTemplate jdbc;
    private final JsonHelper json;

    public VersionService(JdbcTemplate jdbc, JsonHelper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    public Map<String, Object> createVersion(String artifactType,
                                             String artifactKey,
                                             Object payload,
                                             String changeSummary,
                                             boolean publishNow) {
        Integer maxVer = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version_number), 0) FROM meta_versions WHERE artifact_type = ? AND artifact_key = ?",
                Integer.class, artifactType, artifactKey
        );
        int nextVer = (maxVer == null ? 0 : maxVer) + 1;
        String status = publishNow ? "PUBLISHED" : "DRAFT";

        if (publishNow) {
            jdbc.update(
                    "UPDATE meta_versions SET status = 'ARCHIVED' WHERE artifact_type = ? AND artifact_key = ? AND status = 'PUBLISHED'",
                    artifactType, artifactKey
            );
        }

        UUID id = jdbc.queryForObject(
                "INSERT INTO meta_versions (artifact_type, artifact_key, version_number, status, change_summary, payload_json, created_by, published_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, CASE WHEN ? THEN NOW() ELSE NULL END) RETURNING id",
                UUID.class, artifactType, artifactKey, nextVer, status,
                changeSummary != null && !changeSummary.isBlank() ? changeSummary : "Verze v" + nextVer,
                json.toJson(payload),
                AuditLogService.currentUsername(),
                publishNow
        );

        return Map.of(
                "id", id.toString(),
                "artifactType", artifactType,
                "artifactKey", artifactKey,
                "versionNumber", nextVer,
                "status", status
        );
    }

    public List<Map<String, Object>> listVersions(String artifactType, String artifactKey) {
        List<Map<String, Object>> rows;
        if (artifactKey != null && !artifactKey.isBlank()) {
            rows = jdbc.queryForList(
                    "SELECT id::text, artifact_type AS \"artifactType\", artifact_key AS \"artifactKey\", " +
                            "       version_number AS \"versionNumber\", status, change_summary AS \"changeSummary\", " +
                            "       payload_json::text AS \"payloadJson\", created_by AS \"createdBy\", " +
                            "       created_at AS \"createdAt\", published_at AS \"publishedAt\" " +
                            "FROM meta_versions WHERE artifact_type = ? AND artifact_key = ? " +
                            "ORDER BY version_number DESC",
                    artifactType, artifactKey
            );
        } else {
            rows = jdbc.queryForList(
                    "SELECT id::text, artifact_type AS \"artifactType\", artifact_key AS \"artifactKey\", " +
                            "       version_number AS \"versionNumber\", status, change_summary AS \"changeSummary\", " +
                            "       payload_json::text AS \"payloadJson\", created_by AS \"createdBy\", " +
                            "       created_at AS \"createdAt\", published_at AS \"publishedAt\" " +
                            "FROM meta_versions WHERE artifact_type = ? " +
                            "ORDER BY created_at DESC LIMIT 100",
                    artifactType
            );
        }
        for (Map<String, Object> r : rows) {
            r.put("payload", json.toMap(String.valueOf(r.remove("payloadJson"))));
        }
        return rows;
    }

    public Map<String, Object> getVersion(String versionId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, artifact_type AS \"artifactType\", artifact_key AS \"artifactKey\", " +
                        "       version_number AS \"versionNumber\", status, change_summary AS \"changeSummary\", " +
                        "       payload_json::text AS \"payloadJson\", created_by AS \"createdBy\", " +
                        "       created_at AS \"createdAt\", published_at AS \"publishedAt\" " +
                        "FROM meta_versions WHERE id = ?::uuid",
                versionId
        );
        if (rows.isEmpty()) throw ApiException.notFound("Verze nebyla nalezena.");
        Map<String, Object> r = rows.get(0);
        r.put("payload", json.toMap(String.valueOf(r.remove("payloadJson"))));
        return r;
    }

    public void markPublished(String artifactType, String artifactKey, int versionNumber) {
        jdbc.update(
                "UPDATE meta_versions SET status = 'ARCHIVED' WHERE artifact_type = ? AND artifact_key = ? AND status = 'PUBLISHED'",
                artifactType, artifactKey
        );
        jdbc.update(
                "UPDATE meta_versions SET status = 'PUBLISHED', published_at = NOW() " +
                        "WHERE artifact_type = ? AND artifact_key = ? AND version_number = ?",
                artifactType, artifactKey, versionNumber
        );
    }

    public void recordDeployment(String deploymentType, String status, String summary, String logText, Object bundle) {
        String code = "DEP-" + System.currentTimeMillis();
        jdbc.update(
                "INSERT INTO meta_deployments (deployment_code, environment, deployment_type, status, summary, log_text, bundle_json, executed_by) " +
                        "VALUES (?, 'LOCAL', ?, ?, ?, ?, ?::jsonb, ?)",
                code, deploymentType, status, summary, logText,
                bundle != null ? json.toJson(bundle) : null,
                AuditLogService.currentUsername()
        );
    }

    public List<Map<String, Object>> listDeployments() {
        return jdbc.queryForList(
                "SELECT id::text, deployment_code AS \"deploymentCode\", environment, deployment_type AS \"deploymentType\", " +
                        "       status, summary, log_text AS \"logText\", executed_by AS \"executedBy\", executed_at AS \"executedAt\" " +
                        "FROM meta_deployments ORDER BY executed_at DESC LIMIT 100"
        );
    }
}
