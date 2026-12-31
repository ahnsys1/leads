package com.leads.platform.opportunity.domain;

import com.leads.platform.common.ApiException;

import java.util.Locale;

public enum DiscussionEntityType {
    LEAD("lead", "leads"),
    OPPORTUNITY("opportunity", "opportunities");

    private final String code;
    private final String tableName;

    DiscussionEntityType(String code, String tableName) {
        this.code = code;
        this.tableName = tableName;
    }

    public String code() {
        return code;
    }

    public String tableName() {
        return tableName;
    }

    public static DiscussionEntityType parse(String raw) {
        String normalized = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "lead", "leads" -> LEAD;
            case "opportunity", "opportunities" -> OPPORTUNITY;
            default -> throw ApiException.badRequest("Nepodporovaný typ entity pro diskuzi: " + raw);
        };
    }
}
