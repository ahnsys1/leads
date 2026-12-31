package com.leads.platform.auth.infrastructure;

import com.leads.platform.auth.domain.AppModule;
import com.leads.platform.auth.domain.ModuleRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcModuleRepository implements ModuleRepository {
    private final JdbcTemplate jdbc;

    public JdbcModuleRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AppModule> findAll() {
        return jdbc.queryForList(
                "SELECT id::text, code, name, description, category, icon, route, entity_name, " +
                        "       sort_order, active, system_module " +
                        "FROM app_modules ORDER BY sort_order, name"
        ).stream().map(this::mapRow).toList();
    }

    @Override
    public Optional<AppModule> findById(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, code, name, description, category, icon, route, entity_name, " +
                        "       sort_order, active, system_module " +
                        "FROM app_modules WHERE id = ?",
                id
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(mapRow(rows.get(0)));
    }

    @Override
    public AppModule insert(AppModule module) {
        UUID id = jdbc.queryForObject(
                "INSERT INTO app_modules (code, name, description, category, icon, route, entity_name, sort_order, active, system_module) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                UUID.class,
                module.getCode(),
                module.getName(),
                module.getDescription(),
                module.getCategory(),
                module.getIcon(),
                module.getRoute(),
                module.getEntityName(),
                module.getSortOrder(),
                module.isActive(),
                module.isSystemModule()
        );
        return findById(id).orElseThrow();
    }

    @Override
    public void grantFullAccessToAdmin(UUID moduleId) {
        jdbc.update(
                "INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete) " +
                        "SELECT id, ?, TRUE, TRUE, TRUE, TRUE, TRUE FROM app_roles WHERE code = 'ADMIN' ON CONFLICT DO NOTHING",
                moduleId
        );
    }

    @Override
    public void deleteById(UUID id) {
        jdbc.update("DELETE FROM app_modules WHERE id = ?", id);
    }

    private AppModule mapRow(Map<String, Object> r) {
        return new AppModule(
                UUID.fromString(String.valueOf(r.get("id"))),
                String.valueOf(r.get("code")),
                String.valueOf(r.get("name")),
                r.get("description") != null ? String.valueOf(r.get("description")) : null,
                String.valueOf(r.get("category")),
                r.get("icon") != null ? String.valueOf(r.get("icon")) : null,
                r.get("route") != null ? String.valueOf(r.get("route")) : null,
                r.get("entity_name") != null ? String.valueOf(r.get("entity_name")) : null,
                r.get("sort_order") instanceof Number n ? n.intValue() : 200,
                Boolean.TRUE.equals(r.get("active")),
                Boolean.TRUE.equals(r.get("system_module"))
        );
    }
}
