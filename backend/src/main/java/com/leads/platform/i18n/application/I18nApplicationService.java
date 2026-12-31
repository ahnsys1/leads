package com.leads.platform.i18n.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.i18n.domain.I18nRepository;
import com.leads.platform.i18n.domain.Language;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class I18nApplicationService {
    private static final String MODULE = "i18n_admin";

    private final I18nRepository i18n;
    private final PermissionService perms;
    private final AuditLogService audit;

    public I18nApplicationService(I18nRepository i18n, PermissionService perms, AuditLogService audit) {
        this.i18n = i18n;
        this.perms = perms;
        this.audit = audit;
    }

    public List<Map<String, Object>> listLanguages(boolean includeInactive) {
        return i18n.findLanguages(includeInactive);
    }

    public Map<String, Object> getBundle(String lang) {
        String safeLang = Language.normalizeCode(lang);
        Map<String, String> messages = new LinkedHashMap<>(i18n.findDefaultTranslations());
        messages.putAll(i18n.findTranslationsByLanguage(safeLang));
        return Map.of("language", safeLang, "messages", messages);
    }

    @Transactional
    public Map<String, Object> saveLanguage(Language language) {
        perms.require(MODULE, PermissionService.Action.CREATE);
        if (language.isDefault()) {
            i18n.clearDefaultLanguage();
        }
        i18n.saveLanguage(language);
        audit.log("SAVE_LANGUAGE", "app_languages", language.code(),
                Map.of("name", language.name(), "active", language.active()));
        return Map.of(
                "code", language.code(),
                "name", language.name(),
                "nativeName", language.nativeName(),
                "isDefault", language.isDefault(),
                "active", language.active()
        );
    }

    public List<Map<String, Object>> listTranslations(String lang, String category, String search) {
        perms.require(MODULE, PermissionService.Action.LIST);
        return i18n.findTranslations(lang, category, search);
    }

    @Transactional
    public Map<String, Object> upsertTranslation(String lang, String key, String value, String category) {
        perms.require(MODULE, PermissionService.Action.UPDATE);
        if (lang == null || lang.isBlank()) throw ApiException.badRequest("Pole 'languageCode' je povinné.");
        if (key == null || key.isBlank()) throw ApiException.badRequest("Pole 'translationKey' je povinné.");
        String safeLang = lang.trim().toLowerCase();
        String safeKey = key.trim();
        String safeVal = value != null ? value : "";
        String safeCat = (category != null && !category.isBlank()) ? category.trim().toUpperCase() : "COMMON";
        i18n.upsertTranslation(safeLang, safeKey, safeVal, safeCat);
        audit.log("UPSERT_TRANSLATION", "meta_translations", safeLang + ":" + safeKey, Map.of("value", safeVal));
        return Map.of("saved", true, "languageCode", safeLang, "translationKey", safeKey, "translationValue", safeVal);
    }

    public Map<String, Object> deleteTranslation(String id) {
        perms.require(MODULE, PermissionService.Action.DELETE);
        i18n.deleteTranslationById(id);
        return Map.of("deleted", true);
    }
}
