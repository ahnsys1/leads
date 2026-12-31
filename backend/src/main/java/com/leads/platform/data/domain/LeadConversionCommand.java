package com.leads.platform.data.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LeadConversionCommand(
        String leadId,
        String companyName,
        String phone,
        String owner,
        String leadTitle,
        String notes,
        String firstName,
        String lastName,
        String email,
        String opportunityName,
        BigDecimal amount,
        LocalDate expectedClose
) {
}
