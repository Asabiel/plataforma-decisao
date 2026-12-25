package com.plataformadecisao.controlplane.governance.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.adapter.in.web.GlobalExceptionHandler;
import com.plataformadecisao.controlplane.governance.application.service.ChangeRequestManagementService;
import com.plataformadecisao.controlplane.governance.config.OidcSecurityConfig;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.SelfApprovalForbiddenException;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestStatus;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {AuthController.class, ChangeRequestController.class})
@TestPropertySource(properties = {
    "app.security.enabled=true",
    "app.security.roles-claim=realm_access.roles",
    "app.security.oidc.issuer-uri=https://idp.local/realms/pd",
    "app.security.oidc.client-id=pd-portal"
})
@Import({OidcSecurityConfig.class, GlobalExceptionHandler.class, CorrelationIdFilter.class})
class GovernanceSecurityControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private ChangeRequestManagementService changeRequestService;

    @Test
    @DisplayName("GET /api/v1/auth/config é público e /api/v1/auth/me exige JWT (401 sem token)")
    void deveExigirAutenticacao() throws Exception {
        mockMvc.perform(get("/api/v1/auth/config"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.securityEnabled").value(true))
            .andExpect(jsonPath("$.clientId").value("pd-portal"));

        mockMvc.perform(get("/api/v1/auth/me"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Deve ignorar X-Actor-Id e extrair identidade/papéis exclusivamente do JWT")
    void deveIgnorarHeaderXActorId() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                .header("X-Actor-Id", "spoofed-admin")
                .with(jwt()
                    .jwt(j -> j
                        .subject("sub-1")
                        .claim("preferred_username", "alice")
                        .claim("name", "Alice Silva")
                        .claim("realm_access", Map.of("roles", List.of("AUTHOR"))))
                    .authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.actorId").value("alice"))
            .andExpect(jsonPath("$.roles[0]").value("AUTHOR"));
    }

    @Test
    @DisplayName("Deve negar approve para AUTHOR (403) e mapear autoaprovação para 403 SELF_APPROVAL_FORBIDDEN")
    void deveAplicarRbacEAutoaprovacao() throws Exception {
        mockMvc.perform(post("/api/v1/change-requests/cr-1/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"ok\"}")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
            .andExpect(status().isForbidden());

        when(changeRequestService.approve(eq("cr-1"), any(), any(), any()))
            .thenThrow(new SelfApprovalForbiddenException("alice"));

        mockMvc.perform(post("/api/v1/change-requests/cr-1/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"self\"}")
                .with(jwt()
                    .jwt(j -> j.claim("preferred_username", "alice")
                        .claim("realm_access", Map.of("roles", List.of("APPROVER"))))
                    .authorities(new SimpleGrantedAuthority("ROLE_APPROVER"))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("SELF_APPROVAL_FORBIDDEN"));

        ChangeRequest cr = new ChangeRequest(
            "cr-2", "NATIVE", "credito-pf", ChangeRequestType.PUBLISH_NATIVE,
            ChangeRequestStatus.EXECUTED, "alice", "Alice", "bob", "Bob",
            2L, "sha", null, Map.of(), null, null, "ok", "aprovado", 3, null, 1L,
            Instant.parse("2026-12-24T12:00:00Z"), Instant.parse("2026-12-24T12:01:00Z")
        );
        when(changeRequestService.approve(eq("cr-2"), any(), any(), any())).thenReturn(cr);

        mockMvc.perform(post("/api/v1/change-requests/cr-2/approve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"aprovado\"}")
                .with(jwt()
                    .jwt(j -> j.claim("preferred_username", "bob")
                        .claim("realm_access", Map.of("roles", List.of("APPROVER"))))
                    .authorities(new SimpleGrantedAuthority("ROLE_APPROVER"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("EXECUTED"))
            .andExpect(jsonPath("$.approverId").value("bob"));
    }
}
