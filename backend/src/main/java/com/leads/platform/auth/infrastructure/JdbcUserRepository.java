package com.leads.platform.auth.infrastructure;

import com.leads.platform.auth.domain.UserAccount;
import com.leads.platform.auth.domain.UserRepository;
import com.leads.platform.common.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcUserRepository implements UserRepository {
    private final JdbcTemplate jdbc;

    public JdbcUserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<UserAccount> findAll(String search) {
        List<Map<String, Object>> rows;
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim() + "%";
            rows = jdbc.queryForList(
                    "SELECT id::text, username, email, full_name, password_hash, active, created_at, updated_at " +
                            "FROM app_users WHERE username ILIKE ? OR email ILIKE ? OR full_name ILIKE ? " +
                            "ORDER BY username",
                    pattern, pattern, pattern
            );
        } else {
            rows = jdbc.queryForList(
                    "SELECT id::text, username, email, full_name, password_hash, active, created_at, updated_at " +
                            "FROM app_users ORDER BY username"
            );
        }
        return rows.stream().map(r -> mapRow(r, true)).toList();
    }

    @Override
    public List<UserAccount> findAllActive() {
        return findAllActive(null);
    }

    @Override
    public List<UserAccount> findAllActive(String search) {
        List<Map<String, Object>> rows;
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim() + "%";
            rows = jdbc.queryForList(
                    "SELECT id::text, username, email, full_name, password_hash, active, created_at, updated_at " +
                            "FROM app_users WHERE active = TRUE AND (username ILIKE ? OR email ILIKE ? OR full_name ILIKE ?) " +
                            "ORDER BY full_name, username",
                    pattern, pattern, pattern
            );
        } else {
            rows = jdbc.queryForList(
                    "SELECT id::text, username, email, full_name, password_hash, active, created_at, updated_at " +
                            "FROM app_users WHERE active = TRUE ORDER BY full_name, username"
            );
        }
        return rows.stream().map(r -> mapRow(r, false)).toList();
    }

    @Override
    public Optional<UserAccount> findById(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, username, email, full_name, password_hash, active, created_at, updated_at " +
                        "FROM app_users WHERE id = ?",
                id
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(mapRow(rows.get(0), true));
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, username, email, full_name, password_hash, active, created_at, updated_at " +
                        "FROM app_users WHERE username = ?",
                username
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(mapRow(rows.get(0), true));
    }

    @Override
    public UserAccount insert(UserAccount user) {
        UUID id;
        try {
            id = jdbc.queryForObject(
                    "INSERT INTO app_users (username, email, full_name, password_hash, active) " +
                            "VALUES (?, ?, ?, ?, ?) RETURNING id",
                    UUID.class,
                    user.getUsername(),
                    user.getEmail(),
                    user.getFullName(),
                    user.getPasswordHash(),
                    user.isActive()
            );
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("Uživatel s tímto uživatelským jménem nebo e-mailem již existuje.");
        }
        replaceRoles(id, user.getRoles());
        return findById(id).orElseThrow();
    }

    @Override
    public UserAccount update(UserAccount user) {
        try {
            jdbc.update(
                    "UPDATE app_users SET email = ?, full_name = ?, active = ?, updated_at = NOW() WHERE id = ?",
                    user.getEmail(),
                    user.getFullName(),
                    user.isActive(),
                    user.getId()
            );
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("Uživatel s tímto e-mailem již existuje.");
        }
        return findById(user.getId()).orElseThrow();
    }

    @Override
    public void updatePasswordHash(UUID id, String passwordHash) {
        int updated = jdbc.update(
                "UPDATE app_users SET password_hash = ?, updated_at = NOW() WHERE id = ?",
                passwordHash, id
        );
        if (updated == 0) {
            throw ApiException.notFound("Uživatel nenalezen.");
        }
    }

    @Override
    public void replaceRoles(UUID userId, List<String> roleCodes) {
        jdbc.update("DELETE FROM app_user_roles WHERE user_id = ?", userId);
        if (roleCodes == null) return;
        for (String code : roleCodes) {
            jdbc.update(
                    "INSERT INTO app_user_roles (user_id, role_id) " +
                            "SELECT ?, id FROM app_roles WHERE code = ? ON CONFLICT DO NOTHING",
                    userId, code
            );
        }
    }

    @Override
    public List<String> findRoleCodesByUserId(UUID userId) {
        return jdbc.queryForList(
                "SELECT r.code FROM app_roles r JOIN app_user_roles ur ON ur.role_id = r.id " +
                        "WHERE ur.user_id = ? ORDER BY r.code",
                String.class, userId
        );
    }

    @Override
    public void deleteById(UUID id) {
        jdbc.update("DELETE FROM app_users WHERE id = ?", id);
    }

    private UserAccount mapRow(Map<String, Object> r, boolean loadRoles) {
        UUID id = UUID.fromString(String.valueOf(r.get("id")));
        List<String> roles = loadRoles ? findRoleCodesByUserId(id) : List.of();
        return new UserAccount(
                id,
                String.valueOf(r.get("username")),
                String.valueOf(r.get("email")),
                String.valueOf(r.get("full_name")),
                r.get("password_hash") != null ? String.valueOf(r.get("password_hash")) : null,
                Boolean.TRUE.equals(r.get("active")),
                toInstant(r.get("created_at")),
                toInstant(r.get("updated_at")),
                roles
        );
    }

    private static Instant toInstant(Object v) {
        if (v instanceof Timestamp ts) return ts.toInstant();
        if (v instanceof Instant i) return i;
        return null;
    }
}
