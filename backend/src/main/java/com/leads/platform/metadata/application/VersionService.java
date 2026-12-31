package com.leads.platform.metadata.application;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.JsonHelper;
import com.leads.platform.metadata.domain.VersionRepository;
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
    private final VersionRepository versions;
    private final JsonHelper json;

    public VersionService(VersionRepository versions, JsonHelper json) {
        this.versions = versions;
        this.json = json;
    }

    @Transactional
    public Map<String, Object> createVersion(String artifactType,
                                             String artifactKey,
                                             Object payload,
                                             String changeSummary,
                                             boolean publishNow) {
        int nextVer = versions.nextVersionNumber(artifactType, artifactKey);
        String status = publishNow ? "PUBLISHED" : "DRAFT";

        if (publishNow) {
            versions.archivePublished(artifactType, artifactKey);
        }

        UUID id = versions.insertVersion(
                artifactType, artifactKey, nextVer, status,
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
        List<Map<String, Object>> rows = versions.listVersions(artifactType, artifactKey);
        for (Map<String, Object> r : rows) {
            r.put("payload", json.toMap(String.valueOf(r.remove("payloadJson"))));
        }
        return rows;
    }

    public Map<String, Object> getVersion(String versionId) {
        Map<String, Object> r = versions.findVersion(versionId);
        if (r == null) throw ApiException.notFound("Verze nebyla nalezena.");
        r.put("payload", json.toMap(String.valueOf(r.remove("payloadJson"))));
        return r;
    }

    public void markPublished(String artifactType, String artifactKey, int versionNumber) {
        versions.publishVersion(artifactType, artifactKey, versionNumber);
    }

    public void recordDeployment(String deploymentType, String status, String summary, String logText, Object bundle) {
        String code = "DEP-" + System.currentTimeMillis();
        versions.recordDeployment(
                code, deploymentType, status, summary, logText,
                bundle != null ? json.toJson(bundle) : null,
                AuditLogService.currentUsername()
        );
    }

    public List<Map<String, Object>> listDeployments() {
        return versions.listDeployments();
    }
}
