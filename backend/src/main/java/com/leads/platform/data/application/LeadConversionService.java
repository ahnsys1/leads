package com.leads.platform.data.application;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.events.RecordChangedEvent;
import com.leads.platform.data.domain.LeadConversionCommand;
import com.leads.platform.data.domain.LeadConversionRepository;
import com.leads.platform.data.domain.LeadConversionResult;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Atomic enterprise conversion: Lead -> Account + Contact + Opportunity.
 */
@Service
public class LeadConversionService {
    private final LeadConversionRepository conversions;
    private final DynamicDataService data;
    private final ApplicationEventPublisher events;
    private final AuditLogService audit;

    public LeadConversionService(LeadConversionRepository conversions,
                                 DynamicDataService data,
                                 ApplicationEventPublisher events,
                                 AuditLogService audit) {
        this.conversions = conversions;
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

        LeadConversionResult converted = conversions.convert(new LeadConversionCommand(
                leadId,
                companyName,
                nullableString(lead.get("phone")),
                owner,
                String.valueOf(lead.get("title")),
                nullableString(lead.get("notes")),
                firstName,
                lastName,
                nullableString(lead.get("email")),
                oppName,
                amount,
                LocalDate.now().plusDays(30)
        ));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("leadId", leadId);
        result.put("accountId", converted.accountId().toString());
        result.put("contactId", converted.contactId().toString());
        result.put("opportunityId", converted.opportunityId().toString());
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

    private static String nullableString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
