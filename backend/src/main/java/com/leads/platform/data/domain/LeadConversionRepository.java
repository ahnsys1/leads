package com.leads.platform.data.domain;

public interface LeadConversionRepository {
    LeadConversionResult convert(LeadConversionCommand command);
}
