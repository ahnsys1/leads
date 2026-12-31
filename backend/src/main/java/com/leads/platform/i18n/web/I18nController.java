package com.leads.platform.i18n.web;

import com.leads.platform.i18n.application.I18nApplicationService;
import com.leads.platform.i18n.domain.Language;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/i18n")
public class I18nController {
    private final I18nApplicationService i18nService;

    public I18nController(I18nApplicationService i18nService) {
        this.i18nService = i18nService;
    }

    @GetMapping("/languages")
    public List<Map<String, Object>> listLanguages(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return i18nService.listLanguages(includeInactive);
    }

    @GetMapping("/bundle/{lang}")
    public Map<String, Object> getBundle(@PathVariable String lang) {
        return i18nService.getBundle(lang);
    }

    @PostMapping("/languages")
    public Map<String, Object> saveLanguage(@RequestBody Map<String, Object> body) {
        Language language = new Language(
                str(body, "code"),
                str(body, "name"),
                str(body, "nativeName"),
                Boolean.TRUE.equals(body.get("isDefault")),
                !Boolean.FALSE.equals(body.get("active")),
                body.get("sortOrder") instanceof Number n ? n.intValue() : 100
        );
        return i18nService.saveLanguage(language);
    }

    @GetMapping("/translations")
    public List<Map<String, Object>> listTranslations(@RequestParam(required = false) String lang,
                                                      @RequestParam(required = false) String category,
                                                      @RequestParam(required = false) String search) {
        return i18nService.listTranslations(lang, category, search);
    }

    @PutMapping("/translations")
    public Map<String, Object> upsertTranslation(@RequestBody Map<String, Object> body) {
        return i18nService.upsertTranslation(
                str(body, "languageCode"),
                str(body, "translationKey"),
                body.get("translationValue") != null ? String.valueOf(body.get("translationValue")) : "",
                str(body, "category")
        );
    }

    @DeleteMapping("/translations/{id}")
    public Map<String, Object> deleteTranslation(@PathVariable String id) {
        return i18nService.deleteTranslation(id);
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }
}
