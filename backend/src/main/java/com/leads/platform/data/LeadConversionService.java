package com.leads.platform.data;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.events.RecordChangedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Atomic enterprise conversion: Lead -> Account + Contact + Opportunity.
 */
@Service
public class LeadConversionService {
    private final JdbcTemplate jdbc;
    private final DynamicDataService data;
    private final ApplicationEventPublisher events;
    private final AuditLogService audit;

    public LeadConversionService(JdbcTemplate jdbc,
                                 DynamicDataService data,
                                 ApplicationEventPublisher events,
                                 AuditLogService audit) {
        this.jdbc = jdbc;
        this.data = data;
        this.events = events;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> convertLead(String leadId, Map<String, Object> options) {
        Map<String, Object> lead = data.getById("lead", leadId);
        if (Boolean.TRUE.equals(lead.get("converted"))) {
            throw ApiException.conflict("Tento lead již byl převeden.");
        }

        String owner = lead.get("owner_username") != null
                ? String.valueOf(lead.get("owner_username"))
                : AuditLogService.currentUsername();
        String companyName = strOr(lead.get("company_name"), String.valueOf(lead.get("title")));
        String firstName = strOr(lead.get("first_name"), "Neznámé");
        String lastName = strOr(lead.get("last_name"), "jméno");
        String oppName = options != null && options.get("opportunityName") != null
                ? String.valueOf(options.get("opportunityName")).trim()
                : String.valueOf(lead.get("title"));
        BigDecimal amount = lead.get("estimated_value") instanceof BigDecimal bd
                ? bd
                : new BigDecimal(strOr(lead.get("estimated_value"), "0"));

        UUID accountId = jdbc.queryForObject(
                "INSERT INTO accounts (name, phone, owner_username, notes) VALUES (?, ?, ?, ?) RETURNING id",
                UUID.class, companyName, lead.get("phone"), owner, "Vytvořeno konverzí z leadu: " + lead.get("title")
        );

        UUID contactId = jdbc.queryForObject(
                "INSERT INTO contacts (first_name, last_name, full_name, email, phone, account_id, owner_username, notes) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                UUID.class, firstName, lastName, (firstName + " " + lastName).trim(),
                lead.get("email"), lead.get("phone"), accountId, owner,
                "Vytvořeno konverzí z leadu: " + lead.get("title")
        );

        UUID oppId = jdbc.queryForObject(
                "INSERT INTO opportunities (name, amount, currency, stage_code, probability, expected_close, account_id, contact_id, source_lead_id, owner_username, notes) " +
                        "VALUES (?, ?, 'CZK', 'QUALIFIED', 25, ?, ?, ?, ?::uuid, ?, ?) RETURNING id",
                UUID.class, oppName, amount, LocalDate.now().plusDays(30),
                accountId, contactId, leadId, owner, lead.get("notes")
        );

        // Link existing activities from the lead to the new opportunity & account
        jdbc.update(
                "UPDATE activities SET opportunity_id = ?, account_id = ? WHERE lead_id = ?::uuid",
                oppId, accountId, leadId
        );

        jdbc.update(
                "UPDATE leads SET status = 'CONVERTED', converted = TRUE, updated_at = NOW() WHERE id = ?::uuid",
                leadId
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("leadId", leadId);
        result.put("accountId", accountId.toString());
        result.put("contactId", contactId.toString());
        result.put("opportunityId", oppId.toString());
        result.put("opportunityName", oppName);

        audit.log("CONVERT_LEAD", "lead", leadId, result);
        events.publishEvent(RecordChangedEvent.of("lead", "ON_CONVERT", leadId, new LinkedHashMap<>(lead), "leads"));
        return result;
    }

    private static String strOr(Object v, String fallback) {
        if (v == null) return fallback;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? fallback : s;
    }
}
