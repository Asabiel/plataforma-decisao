package com.plataformadecisao.controlplane.tenant.adapter.in.web;

import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.tenant.TenantId;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Resolve e valida {@code X-Tenant-Id} por requisição, com enforcement *fail-closed* contra claims JWT
 * quando {@code app.security.enabled=true} (US-030, RN-031).
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class TenantContextFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Tenant-Id";

    private final boolean securityEnabled;
    private final boolean strictJwtClaim;

    public TenantContextFilter(
        @Value("${app.security.enabled:false}") boolean securityEnabled,
        @Value("${app.tenant.strict-jwt-claim:true}") boolean strictJwtClaim
    ) {
        this.securityEnabled = securityEnabled;
        this.strictJwtClaim = strictJwtClaim;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String rawHeader = request.getHeader(HEADER_NAME);
        TenantId resolved;
        try {
            resolved = TenantId.ofNullable(rawHeader);
        } catch (IllegalArgumentException ex) {
            writeProblem(response, HttpServletResponse.SC_BAD_REQUEST, "INVALID_TENANT_ID", ex.getMessage());
            return;
        }

        if (securityEnabled && strictJwtClaim) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth && !isTenantAllowed(jwtAuth.getToken(), resolved.value())) {
                writeProblem(
                    response,
                    HttpServletResponse.SC_FORBIDDEN,
                    "TENANT_ACCESS_DENIED",
                    "Acesso negado ao tenant '" + resolved.value() + "'."
                );
                return;
            }
        }

        TenantContextHolder.set(resolved);
        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
        }
    }

    static boolean isTenantAllowed(Jwt jwt, String requestedTenantId) {
        Set<String> allowed = new LinkedHashSet<>();
        String single = jwt.getClaimAsString("tenant_id");
        if (single != null && !single.isBlank()) {
            allowed.add(single.trim());
        }
        Object multi = jwt.getClaims().get("tenant_ids");
        if (multi instanceof Collection<?> items) {
            for (Object item : items) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    allowed.add(String.valueOf(item).trim());
                }
            }
        }
        if (allowed.isEmpty()) {
            return TenantId.DEFAULT.value().equals(requestedTenantId);
        }
        return allowed.contains("*") || allowed.contains(requestedTenantId);
    }

    private void writeProblem(HttpServletResponse response, int status, String code, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(
            "{\"title\":\"Tenant inválido ou não autorizado\",\"status\":" + status
                + ",\"code\":\"" + code + "\",\"detail\":\"" + detail.replace("\"", "'") + "\"}"
        );
    }
}
