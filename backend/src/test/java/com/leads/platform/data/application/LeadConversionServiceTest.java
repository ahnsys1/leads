package com.leads.platform.data.application;

import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.events.RecordChangedEvent;
import com.leads.platform.data.domain.LeadConversionCommand;
import com.leads.platform.data.domain.LeadConversionRepository;
import com.leads.platform.data.domain.LeadConversionResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeadConversionServiceTest {
    @Mock
    private LeadConversionRepository conversions;
    @Mock
    private DynamicDataService data;
    @Mock
    private ApplicationEventPublisher events;
    @Mock
    private AuditLogService audit;

    @Test
    void rejectsAlreadyConvertedLead() {
        when(data.getById("lead", "lead-1")).thenReturn(Map.of("converted", true));
        LeadConversionService service = new LeadConversionService(conversions, data, events, audit);

        ApiException ex = assertThrows(ApiException.class, () -> service.convertLead("lead-1", Map.of()));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verifyNoInteractions(conversions, events, audit);
    }

    @Test
    void convertsLeadPublishesEventAndAudits() {
        UUID accountId = UUID.randomUUID();
        UUID contactId = UUID.randomUUID();
        UUID oppId = UUID.randomUUID();

        when(data.getById("lead", "lead-2")).thenReturn(Map.of(
                "converted", false,
                "title", "Enterprise Deal",
                "company_name", "Acme s.r.o.",
                "first_name", "Jan",
                "last_name", "Novák",
                "estimated_value", "150000",
                "owner_username", "jan"
        ));
        when(conversions.convert(any(LeadConversionCommand.class)))
                .thenReturn(new LeadConversionResult(accountId, contactId, oppId));

        LeadConversionService service = new LeadConversionService(conversions, data, events, audit);
        Map<String, Object> result = service.convertLead("lead-2", Map.of("opportunityName", "Acme 2027"));

        assertEquals("lead-2", result.get("leadId"));
        assertEquals(accountId.toString(), result.get("accountId"));
        assertEquals(contactId.toString(), result.get("contactId"));
        assertEquals(oppId.toString(), result.get("opportunityId"));
        assertEquals("Acme 2027", result.get("opportunityName"));

        ArgumentCaptor<LeadConversionCommand> cmdCaptor = ArgumentCaptor.forClass(LeadConversionCommand.class);
        verify(conversions).convert(cmdCaptor.capture());
        assertEquals(new BigDecimal("150000"), cmdCaptor.getValue().amount());
        assertEquals("Acme s.r.o.", cmdCaptor.getValue().companyName());
        assertEquals("Acme 2027", cmdCaptor.getValue().opportunityName());

        verify(audit).log(eq("CONVERT_LEAD"), eq("lead"), eq("lead-2"), anyMap());
        ArgumentCaptor<RecordChangedEvent> eventCaptor = ArgumentCaptor.forClass(RecordChangedEvent.class);
        verify(events).publishEvent(eventCaptor.capture());
        assertEquals("ON_CONVERT", eventCaptor.getValue().triggerEvent());
    }
}
