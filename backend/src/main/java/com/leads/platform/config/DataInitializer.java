package com.leads.platform.config;

import com.leads.platform.metadata.application.MetadataApplicationService;
import com.leads.platform.metadata.application.VersionService;
import com.leads.platform.metadata.domain.SchemaDeployer;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class DataInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final MetadataApplicationService meta;
    private final SchemaDeployer deployer;
    private final VersionService versions;

    public DataInitializer(JdbcTemplate jdbc,
                           PasswordEncoder passwordEncoder,
                           MetadataApplicationService meta,
                           SchemaDeployer deployer,
                           VersionService versions) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.meta = meta;
        this.deployer = deployer;
        this.versions = versions;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void run(ApplicationArguments args) {
        seedUser("admin", "admin@leads.local", "Jan Administrátor", "admin123", "ADMIN");
        seedUser("manager", "manager@leads.local", "Eva Manažerová", "manager123", "SALES_MANAGER");
        seedUser("sales", "sales@leads.local", "Petr Obchodník", "sales123", "SALES_REP");
        seedUser("analyst", "analyst@leads.local", "Lucie Analytička", "analyst123", "ANALYST");

        // Initial metadata-driven DDL sync for system entities not yet deployed,
        // and ensure initial v1 snapshots exist for all seeded entities.
        for (Map<String, Object> entity : meta.listEntities()) {
            String entityName = String.valueOf(entity.get("entityName"));
            boolean isSystem = Boolean.TRUE.equals(entity.get("systemEntity"));
            boolean isDeployed = Boolean.TRUE.equals(entity.get("deployed"));

            if (isSystem && !isDeployed) {
                Map<String, Object> bundle = meta.getEntityBundle(entityName);
                List<Map<String, Object>> fields = (List<Map<String, Object>>) bundle.get("fields");
                List<Map<String, Object>> relations = (List<Map<String, Object>>) bundle.get("relations");
                deployer.deployEntity(bundle, fields, relations);
            }

            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM meta_versions WHERE artifact_type = 'ENTITY' AND artifact_key = ?",
                    Integer.class, entityName
            );
            if (count == null || count == 0) {
                Map<String, Object> bundle = meta.getEntityBundle(entityName);
                versions.createVersion("ENTITY", entityName, bundle, "Výchozí systémová verze v1", true);
            }
        }
    }

    private void seedUser(String username, String email, String fullName, String rawPassword, String roleCode) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM app_users WHERE username = ?)", Boolean.class, username
        );
        if (Boolean.TRUE.equals(exists)) return;

        UUID userId = jdbc.queryForObject(
                "INSERT INTO app_users (username, email, full_name, password_hash, active) " +
                        "VALUES (?, ?, ?, ?, TRUE) RETURNING id",
                UUID.class, username, email, fullName, passwordEncoder.encode(rawPassword)
        );
        jdbc.update(
                "INSERT INTO app_user_roles (user_id, role_id) " +
                        "SELECT ?, id FROM app_roles WHERE code = ? ON CONFLICT DO NOTHING",
                userId, roleCode
        );
    }
}
