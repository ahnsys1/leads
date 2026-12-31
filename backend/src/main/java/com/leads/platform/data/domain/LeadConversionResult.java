package com.leads.platform.data.domain;

import java.util.UUID;

public record LeadConversionResult(
        UUID accountId,
        UUID contactId,
        UUID opportunityId
) {
}
