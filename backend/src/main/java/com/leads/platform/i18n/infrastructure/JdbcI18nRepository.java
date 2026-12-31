package com.leads.platform.i18n.infrastructure;

import com.leads.platform.i18n.domain.I18nRepository;
import com.leads.platform.i18n.domain.Language;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class JdbcI18nRepository implements I18nRepository {
    private final JdbcTemplate jdbc;

    public JdbcI18nRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Map<String, Object>> findLanguages(boolean includeInactive) {
        String sql = includeInactive
                ? "SELECT code, name, native_name AS \"nativeName\", is_default AS \"isDefault\", active, sort_order AS \"sortOrder\" FROM app_languages ORDER BY sort_order, code"
                : "SELECT code, name, native_name AS \"nativeName\", is_default AS \"isDefault\", active, sort_order AS \"sortOrder\" FROM app_languages WHERE active = TRUE ORDER BY sort_order, code";
        return jdbc.queryForList(sql);
    }

    @Override
    public Map<String, String> findDefaultTranslations() {
        Map<String, String> messages = new LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT t.translation_key AS k, t.translation_value AS v " +
                        "FROM meta_translations t " +
                        "JOIN app_languages l ON l.code = t.language_code " +
                        "WHERE l.is_default = TRUE"
        );
        for (Map<String, Object> r : rows) {
            messages.put(String.valueOf(r.get("k")), String.valueOf(r.get("v")));
        }
        return messages;
    }

    @Override
    public Map<String, String> findTranslationsByLanguage(String languageCode) {
        Map<String, String> messages = new LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT translation_key AS k, translation_value AS v FROM meta_translations WHERE language_code = ?",
                languageCode
        );
        for (Map<String, Object> r : rows) {
            messages.put(String.valueOf(r.get("k")), String.valueOf(r.get("v")));
        }
        return messages;
    }

    @Override
    public void clearDefaultLanguage() {
        jdbc.update("UPDATE app_languages SET is_default = FALSE");
    }

    @Override
    public void saveLanguage(Language language) {
        jdbc.update(
                "INSERT INTO app_languages (code, name, native_name, is_default, active, sort_order) " +
                        "VALUES (?, ?, ?, ?, ?, ?) " +
                        "ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name, native_name = EXCLUDED.native_name, " +
                        "is_default = EXCLUDED.is_default, active = EXCLUDED.active, sort_order = EXCLUDED.sort_order",
                language.code(), language.name(), language.nativeName(),
                language.isDefault(), language.active(), language.sortOrder()
        );
    }

    @Override
    public List<Map<String, Object>> findTranslations(String lang, String category, String search) {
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

    @Override
    public void upsertTranslation(String languageCode, String key, String value, String category) {
        jdbc.update(
                "INSERT INTO meta_translations (language_code, translation_key, translation_value, category, updated_at) " +
                        "VALUES (?, ?, ?, ?, NOW()) " +
                        "ON CONFLICT (language_code, translation_key) DO UPDATE SET " +
                        "  translation_value = EXCLUDED.translation_value, category = EXCLUDED.category, updated_at = NOW()",
                languageCode, key, value, category
        );
    }

    @Override
    public void deleteTranslationById(String id) {
        jdbc.update("DELETE FROM meta_translations WHERE id = ?::uuid", id);
    }
}
