package com.leads.platform.i18n.domain;

import com.leads.platform.common.ApiException;

public record Language(
        String code,
        String name,
        String nativeName,
        boolean isDefault,
        boolean active,
        int sortOrder
) {
    public Language {
        if (code == null || code.trim().isBlank()) {
            throw ApiException.badRequest("Pole 'code' je povinné.");
        }
        code = normalizeCode(code);
        if (name == null || name.trim().isBlank()) {
            throw ApiException.badRequest("Pole 'name' je povinné.");
        }
        name = name.trim();
        nativeName = (nativeName != null && !nativeName.trim().isBlank()) ? nativeName.trim() : name;
    }

    public static String normalizeCode(String raw) {
        return raw.trim().toLowerCase().replaceAll("[^a-z0-9_-]", "");
    }
}
