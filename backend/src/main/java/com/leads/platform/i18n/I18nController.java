package com.leads.platform.i18n;

import com.leads.platform.auth.PermissionService;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/i18n")
public class I18nController {
    private static final String MODULE = "i18n_admin";

    private final JdbcTemplate jdbc;
    private final PermissionService perms;
    private final AuditLogService audit;

    public I18nController(JdbcTemplate jdbc, PermissionService perms, AuditLogService audit) {
        this.jdbc = jdbc;
        this.perms = perms;
        this.audit = audit;
    }

    /** Public: list active languages for login screen and language switcher. */
    @GetMapping("/languages")
    public List<Map<String, Object>> listLanguages(@RequestParam(defaultValue = "false") boolean includeInactive) {
        String sql = includeInactive
                ? "SELECT code, name, native_name AS \"nativeName\", is_default AS \"isDefault\", active, sort_order AS \"sortOrder\" FROM app_languages ORDER BY sort_order, code"
                : "SELECT code, name, native_name AS \"nativeName\", is_default AS \"isDefault\", active, sort_order AS \"sortOrder\" FROM app_languages WHERE active = TRUE ORDER BY sort_order, code";
        return jdbc.queryForList(sql);
    }

    /** Public: flat key -> translated value bundle for a given language with fallback to default language. */
    @GetMapping("/bundle/{lang}")
    public Map<String, Object> getBundle(@PathVariable String lang) {
        String safeLang = lang.trim().toLowerCase().replaceAll("[^a-z0-9_-]", "");
        Map<String, String> messages = new LinkedHashMap<>();

        List<Map<String, Object>> fallbackRows = jdbc.queryForList(
                "SELECT t.translation_key AS k, t.translation_value AS v " +
                        "FROM meta_translations t " +
                        "JOIN app_languages l ON l.code = t.language_code " +
                        "WHERE l.is_default = TRUE"
        );
        for (Map<String, Object> r : fallbackRows) {
            messages.put(String.valueOf(r.get("k")), String.valueOf(r.get("v")));
        }

        List<Map<String, Object>> langRows = jdbc.queryForList(
                "SELECT translation_key AS k, translation_value AS v FROM meta_translations WHERE language_code = ?",
                safeLang
        );
        for (Map<String, Object> r : langRows) {
            messages.put(String.valueOf(r.get("k")), String.valueOf(r.get("v")));
        }

        return Map.of("language", safeLang, "messages", messages);
    }

    @PostMapping("/languages")
    @Transactional
    public Map<String, Object> saveLanguage(@RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        String code = requireStr(body, "code").toLowerCase().replaceAll("[^a-z0-9_-]", "");
        String name = requireStr(body, "name");
        String nativeName = body.get("nativeName") != null && !str(body, "nativeName").isBlank()
                ? str(body, "nativeName") : name;
        boolean isDefault = Boolean.TRUE.equals(body.get("isDefault"));
        boolean active = !Boolean.FALSE.equals(body.get("active"));
        int sortOrder = body.get("sortOrder") instanceof Number n ? n.intValue() : 100;

        if (isDefault) {
            jdbc.update("UPDATE app_languages SET is_default = FALSE");
        }

        jdbc.update(
                "INSERT INTO app_languages (code, name, native_name, is_default, active, sort_order) " +
                        "VALUES (?, ?, ?, ?, ?, ?) " +
                        "ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name, native_name = EXCLUDED.native_name, " +
                        "is_default = EXCLUDED.is_default, active = EXCLUDED.active, sort_order = EXCLUDED.sort_order",
                code, name, nativeName, isDefault, active, sortOrder
        );
        audit.log("SAVE_LANGUAGE", "app_languages", code, Map.of("name", name, "active", active));
        return Map.of("code", code, "name", name, "nativeName", nativeName, "isDefault", isDefault, "active", active);
    }

    @GetMapping("/translations")
    public List<Map<String, Object>> listTranslations(@RequestParam(required = false) String lang,
                                                      @RequestParam(required = false) String category,
                                                      @RequestParam(required = false) String search) {
        perms.require(MODULE, PermissionService.Action.LIST);
        StringBuilder sql = new StringBuilder(
                "SELECT id::text, language_code AS \"languageCode\", translation_key AS \"translationKey\", " +
                        "       translation_value AS \"translationValue\", category, updated_at AS \"updatedAt\" " +
                        "FROM meta_translations WHERE 1=1"
        );
        List<Object> params = new ArrayList<>();
        if (lang != null && !lang.isBlank()) {
            sql.append(" AND language_code = ?");
            params.add(lang.trim().toLowerCase());
        }
        if (category != null && !category.isBlank()) {
            sql.append(" AND category = ?");
            params.add(category.trim().toUpperCase());
        }
        if (search != null && !search.isBlank()) {
            sql.append(" AND (translation_key ILIKE ? OR translation_value ILIKE ?)");
            String p = "%" + search.trim() + "%";
            params.add(p);
            params.add(p);
        }
        sql.append(" ORDER BY category, translation_key, language_code LIMIT 1000");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    @PutMapping("/translations")
    @Transactional
    public Map<String, Object> upsertTranslation(@RequestBody Map<String, Object> body) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        String lang = requireStr(body, "languageCode").toLowerCase();
        String key = requireStr(body, "translationKey");
        String value = body.get("translationValue") != null ? String.valueOf(body.get("translationValue")) : "";
        String category = body.get("category") != null && !str(body, "category").isBlank()
                ? str(body, "category").toUpperCase() : "COMMON";

        jdbc.update(
                "INSERT INTO meta_translations (language_code, translation_key, translation_value, category, updated_at) " +
                        "VALUES (?, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (language_code, translation_key) DO UPDATE SET " +
                        "  translation_value = EXCLUDED.translation_value, category = EXCLUDED.category, updated_at = NOW()",
                lang, key, value, category
        );
        audit.log("UPSERT_TRANSLATION", "meta_translations", lang + ":" + key, Map.of("value", value));
        return Map.of("saved", true, "languageCode", lang, "translationKey", key, "translationValue", value);
    }

    @DeleteMapping("/translations/{id}")
    public Map<String, Object> deleteTranslation(@PathVariable String id) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        jdbc.update("DELETE FROM meta_translations WHERE id = ?::uuid", id);
        return Map.of("deleted", true);
    }

    private static String requireStr(Map<String, Object> body, String key) {
        String v = str(body, key);
        if (v == null || v.isBlank()) throw ApiException.badRequest("Pole '" + key + "' je povinné.");
        return v;
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }
}
