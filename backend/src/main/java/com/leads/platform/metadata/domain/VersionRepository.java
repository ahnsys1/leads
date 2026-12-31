package com.leads.platform.metadata.domain;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface VersionRepository {
    int nextVersionNumber(String artifactType, String artifactKey);

    void archivePublished(String artifactType, String artifactKey);

    UUID insertVersion(String artifactType, String artifactKey, int versionNumber, String status,
                       String changeSummary, String payloadJson, String createdBy, boolean publishNow);

    List<Map<String, Object>> listVersions(String artifactType, String artifactKey);

    Map<String, Object> findVersion(String versionId);

    void publishVersion(String artifactType, String artifactKey, int versionNumber);

    void recordDeployment(String deploymentCode, String deploymentType, String status, String summary,
                          String logText, String bundleJson, String executedBy);

    List<Map<String, Object>> listDeployments();
}
