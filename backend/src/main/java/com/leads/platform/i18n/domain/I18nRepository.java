package com.leads.platform.i18n.domain;

import java.util.List;
import java.util.Map;

public interface I18nRepository {
    List<Map<String, Object>> findLanguages(boolean includeInactive);
    Map<String, String> findDefaultTranslations();
    Map<String, String> findTranslationsByLanguage(String languageCode);
    void clearDefaultLanguage();
    void saveLanguage(Language language);
    List<Map<String, Object>> findTranslations(String lang, String category, String search);
    void upsertTranslation(String languageCode, String key, String value, String category);
    void deleteTranslationById(String id);
}
