package com.leads.platform.metadata.infrastructure;

import com.leads.platform.metadata.domain.VersionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class JdbcVersionRepository implements VersionRepository {
    private static final String VERSION_SELECT = "SELECT id::text, artifact_type AS \"artifactType\", artifact_key AS \"artifactKey\", " +
            "version_number AS \"versionNumber\", status, change_summary AS \"changeSummary\", " +
            "payload_json::text AS \"payloadJson\", created_by AS \"createdBy\", " +
            "created_at AS \"createdAt\", published_at AS \"publishedAt\" ";

    private final JdbcTemplate jdbc;

    public JdbcVersionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int nextVersionNumber(String artifactType, String artifactKey) {
        Integer maxVersion = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version_number), 0) FROM meta_versions WHERE artifact_type = ? AND artifact_key = ?",
                Integer.class, artifactType, artifactKey
        );
        return (maxVersion == null ? 0 : maxVersion) + 1;
    }

    @Override
    public void archivePublished(String artifactType, String artifactKey) {
        jdbc.update(
                "UPDATE meta_versions SET status = 'ARCHIVED' WHERE artifact_type = ? AND artifact_key = ? AND status = 'PUBLISHED'",
                artifactType, artifactKey
        );
    }

    @Override
    public UUID insertVersion(String artifactType, String artifactKey, int versionNumber, String status,
                              String changeSummary, String payloadJson, String createdBy, boolean publishNow) {
        return jdbc.queryForObject(
                "INSERT INTO meta_versions (artifact_type, artifact_key, version_number, status, change_summary, payload_json, created_by, published_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, CASE WHEN ? THEN NOW() ELSE NULL END) RETURNING id",
                UUID.class, artifactType, artifactKey, versionNumber, status, changeSummary,
                payloadJson, createdBy, publishNow
        );
    }

    @Override
    public List<Map<String, Object>> listVersions(String artifactType, String artifactKey) {
        if (artifactKey != null && !artifactKey.isBlank()) {
            return jdbc.queryForList(
                    VERSION_SELECT + "FROM meta_versions WHERE artifact_type = ? AND artifact_key = ? ORDER BY version_number DESC",
                    artifactType, artifactKey
            );
        }
        return jdbc.queryForList(
                VERSION_SELECT + "FROM meta_versions WHERE artifact_type = ? ORDER BY created_at DESC LIMIT 100",
                artifactType
        );
    }

    @Override
    public Map<String, Object> findVersion(String versionId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                VERSION_SELECT + "FROM meta_versions WHERE id = ?::uuid", versionId
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public void publishVersion(String artifactType, String artifactKey, int versionNumber) {
        archivePublished(artifactType, artifactKey);
        jdbc.update(
                "UPDATE meta_versions SET status = 'PUBLISHED', published_at = NOW() " +
                        "WHERE artifact_type = ? AND artifact_key = ? AND version_number = ?",
                artifactType, artifactKey, versionNumber
        );
    }

    @Override
    public void recordDeployment(String deploymentCode, String deploymentType, String status, String summary,
                                 String logText, String bundleJson, String executedBy) {
        jdbc.update(
                "INSERT INTO meta_deployments (deployment_code, environment, deployment_type, status, summary, log_text, bundle_json, executed_by) " +
                        "VALUES (?, 'LOCAL', ?, ?, ?, ?, ?::jsonb, ?)",
                deploymentCode, deploymentType, status, summary, logText, bundleJson, executedBy
        );
    }

    @Override
    public List<Map<String, Object>> listDeployments() {
        return jdbc.queryForList(
                "SELECT id::text, deployment_code AS \"deploymentCode\", environment, deployment_type AS \"deploymentType\", " +
                        "       status, summary, log_text AS \"logText\", executed_by AS \"executedBy\", executed_at AS \"executedAt\" " +
                        "FROM meta_deployments ORDER BY executed_at DESC LIMIT 100"
        );
    }
}
