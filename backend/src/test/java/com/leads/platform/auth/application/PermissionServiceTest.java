package com.leads.platform.auth.application;

import com.leads.platform.auth.domain.PermissionRepository;
import com.leads.platform.common.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PermissionServiceTest {
    @Mock
    private PermissionRepository repository;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void adminBypassesRepositoryPermissionCheck() {
        setAuth("admin", "ROLE_ADMIN");
        PermissionService service = new PermissionService(repository);

        assertTrue(service.hasPermission("lead", PermissionService.Action.DELETE));
        assertTrue(service.canSeeAllLeads());
        verifyNoInteractions(repository);
    }

    @Test
    void regularUserDelegatesToRepositoryAndThrowsForbiddenWhenDenied() {
        setAuth("petr", "ROLE_USER");
        when(repository.hasModulePermission("petr", "lead", "p.can_delete")).thenReturn(false);
        PermissionService service = new PermissionService(repository);

        ApiException ex = assertThrows(ApiException.class,
                () -> service.require("lead", PermissionService.Action.DELETE));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(repository).hasModulePermission("petr", "lead", "p.can_delete");
    }

    @Test
    void unauthenticatedSystemUserHasNoModulePermission() {
        PermissionService service = new PermissionService(repository);

        assertFalse(service.hasPermission("lead", PermissionService.Action.READ));
        verifyNoInteractions(repository);
    }

    @Test
    void adminCanAccessAnyDiscussionWithoutRepositoryCheck() {
        setAuth("admin", "ROLE_ADMIN");
        PermissionService service = new PermissionService(repository);

        assertTrue(service.canAccessDiscussion(UUID.randomUUID(), null));
        verifyNoInteractions(repository);
    }

    @Test
    void discussionAccessIsScopedToCurrentUser() {
        setAuth("sales", "ROLE_USER");
        UUID leadId = UUID.randomUUID();
        UUID opportunityId = UUID.randomUUID();
        when(repository.canAccessDiscussion(leadId, opportunityId, "sales")).thenReturn(true);
        PermissionService service = new PermissionService(repository);

        assertTrue(service.canAccessDiscussion(leadId, opportunityId));
        verify(repository).canAccessDiscussion(leadId, opportunityId, "sales");
    }

    @Test
    void getPermissionMapTransformsRepositoryRows() {
        when(repository.findUserModulesWithPermissions("anna")).thenReturn(List.of(
                Map.of(
                        "code", "lead",
                        "canList", true,
                        "canRead", true,
                        "canCreate", false,
                        "canUpdate", true,
                        "canDelete", false
                )
        ));
        PermissionService service = new PermissionService(repository);

        Map<String, Map<String, Boolean>> map = service.getPermissionMap("anna");
        assertEquals(Map.of(
                "list", true,
                "read", true,
                "create", false,
                "update", true,
                "delete", false
        ), map.get("lead"));
    }

    private void setAuth(String username, String role) {
        var auth = new UsernamePasswordAuthenticationToken(
                username, null, List.of(new SimpleGrantedAuthority(role))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
