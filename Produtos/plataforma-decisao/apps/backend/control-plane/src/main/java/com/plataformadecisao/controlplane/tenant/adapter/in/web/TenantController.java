package com.plataformadecisao.controlplane.tenant.adapter.in.web;

import com.plataformadecisao.controlplane.tenant.application.service.TenantManagementService;
import com.plataformadecisao.controlplane.tenant.application.service.TenantManagementService.CreateTenantCommand;
import com.plataformadecisao.controlplane.tenant.domain.model.Tenant;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenants")
public class TenantController {

    private final TenantManagementService service;

    public TenantController(TenantManagementService service) {
        this.service = service;
    }

    public record CreateTenantRequest(@NotBlank String tenantId, @NotBlank String displayName, String description) {
    }

    public record UpdateTenantStatusRequest(boolean active) {
    }

    public record TenantResponse(
        String tenantId,
        String displayName,
        String description,
        boolean active,
        Instant createdAt,
        Instant updatedAt
    ) {
        static TenantResponse from(Tenant t) {
            return new TenantResponse(t.tenantId().value(), t.displayName(), t.description(), t.active(), t.createdAt(), t.updatedAt());
        }
    }

    @GetMapping
    List<TenantResponse> list() {
        return service.listAll().stream().map(TenantResponse::from).toList();
    }

    @GetMapping("/{tenantId}")
    TenantResponse get(@PathVariable String tenantId) {
        return TenantResponse.from(service.get(tenantId));
    }

    @PostMapping
    ResponseEntity<TenantResponse> create(@Valid @RequestBody CreateTenantRequest request) {
        Tenant created = service.create(new CreateTenantCommand(request.tenantId(), request.displayName(), request.description()));
        return ResponseEntity.status(HttpStatus.CREATED).body(TenantResponse.from(created));
    }

    @PatchMapping("/{tenantId}")
    TenantResponse updateStatus(@PathVariable String tenantId, @RequestBody UpdateTenantStatusRequest request) {
        return TenantResponse.from(service.updateStatus(tenantId, request.active()));
    }
}
