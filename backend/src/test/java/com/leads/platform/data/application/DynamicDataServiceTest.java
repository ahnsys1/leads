package com.leads.platform.data.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.common.events.RecordChangedEvent;
import com.leads.platform.data.domain.DynamicDataRepository;
import com.leads.platform.metadata.application.MetadataApplicationService;
import com.leads.platform.metadata.domain.SchemaDeployer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DynamicDataServiceTest {
    @Mock
    private DynamicDataRepository records;
    @Mock
    private MetadataApplicationService meta;
    @Mock
    private SchemaDeployer deployer;
    @Mock
    private ApplicationEventPublisher events;
    @Mock
    private AuditLogService audit;
    @Mock
    private PermissionService perms;

    private DynamicDataService service;

    @BeforeEach
    void setUp() {
        service = new DynamicDataService(records, meta, deployer, events, audit, perms);
        lenient().when(deployer.sanitizeIdent(anyString(), anyString())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createThrowsValidationErrorWhenRequiredFieldIsMissing() {
        Map<String, Object> bundle = Map.of(
                "tableName", "leads",
                "fields", List.of(Map.of("fieldName", "title", "columnName", "title", "dataType", "STRING")),
                "validations", List.of(Map.of(
                        "fieldName", "title",
                        "ruleType", "REQUIRED",
                        "errorMessage", "Název je povinný.",
                        "active", true
                ))
        );
        when(meta.getEntityBundle("lead")).thenReturn(bundle);

        ApiException ex = assertThrows(ApiException.class, () -> service.create("lead", Map.of()));
        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatus());
        verifyNoInteractions(records, events, audit);
    }

    @Test
    void createAutoFillsContactFullNameAndPublishesOnCreateEvent() {
        UUID id = UUID.randomUUID();
        Map<String, Object> bundle = Map.of(
                "tableName", "contacts",
                "fields", List.of(
                        Map.of("fieldName", "first_name", "columnName", "first_name", "dataType", "STRING"),
                        Map.of("fieldName", "last_name", "columnName", "last_name", "dataType", "STRING"),
                        Map.of("fieldName", "full_name", "columnName", "full_name", "dataType", "STRING")
                ),
                "validations", List.of()
        );
        Map<String, Object> stored = Map.of(
                "id", id.toString(),
                "first_name", "Jan",
                "last_name", "Novák",
                "full_name", "Jan Novák"
        );
        when(meta.getEntityBundle("contact")).thenReturn(bundle);
        when(records.insert(eq("contacts"), anyList(), anyList())).thenReturn(stored);
        when(records.findById("contacts", id.toString())).thenReturn(Optional.of(stored));

        Map<String, Object> created = service.create("contact", Map.of("first_name", "Jan", "last_name", "Novák"));

        assertEquals("Jan Novák", created.get("full_name"));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Object>> valuesCaptor = ArgumentCaptor.forClass(List.class);
        verify(records).insert(eq("contacts"), eq(List.of("first_name", "last_name", "full_name")), valuesCaptor.capture());
        assertEquals(List.of("Jan", "Novák", "Jan Novák"), valuesCaptor.getValue());

        verify(audit).log(eq("CREATE"), eq("contact"), eq(id.toString()), anyMap());
        ArgumentCaptor<RecordChangedEvent> eventCaptor = ArgumentCaptor.forClass(RecordChangedEvent.class);
        verify(events).publishEvent(eventCaptor.capture());
        assertEquals("ON_CREATE", eventCaptor.getValue().triggerEvent());
    }

    @Test
    void updateSkipsReadOnlyOnUpdateFieldsAndPublishesStageChangeEvent() {
        UUID id = UUID.randomUUID();
        Map<String, Object> bundle = Map.of(
                "tableName", "opportunities",
                "fields", List.of(
                        Map.of("fieldName", "account_id", "columnName", "account_id", "dataType", "UUID_REF", "readOnlyOnUpdate", true),
                        Map.of("fieldName", "stage_code", "columnName", "stage_code", "dataType", "STRING")
                ),
                "validations", List.of()
        );
        Map<String, Object> existing = Map.of(
                "id", id.toString(),
                "account_id", "acc-original",
                "stage_code", "QUALIFIED"
        );
        Map<String, Object> updated = Map.of(
                "id", id.toString(),
                "account_id", "acc-original",
                "stage_code", "WON"
        );
        when(meta.getEntityBundle("opportunity")).thenReturn(bundle);
        when(records.findById("opportunities", id.toString()))
                .thenReturn(Optional.of(existing))
                .thenReturn(Optional.of(updated))
                .thenReturn(Optional.of(updated));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("account_id", "acc-changed");
        payload.put("stage_code", "WON");

        service.update("opportunity", id.toString(), payload);

        verify(records).update(eq("opportunities"), eq(List.of("stage_code = ?", "updated_at = NOW()")), anyList());
        ArgumentCaptor<RecordChangedEvent> eventCaptor = ArgumentCaptor.forClass(RecordChangedEvent.class);
        verify(events, times(2)).publishEvent(eventCaptor.capture());
        assertEquals("ON_UPDATE", eventCaptor.getAllValues().get(0).triggerEvent());
        assertEquals("ON_STAGE_CHANGE", eventCaptor.getAllValues().get(1).triggerEvent());
    }
}
