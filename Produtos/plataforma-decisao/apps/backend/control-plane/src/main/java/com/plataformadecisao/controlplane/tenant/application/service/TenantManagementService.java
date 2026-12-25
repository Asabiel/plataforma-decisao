package com.plataformadecisao.controlplane.tenant.application.service;

import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.InvalidTenantException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantAlreadyExistsException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantNotFoundException;
import com.plataformadecisao.controlplane.tenant.domain.model.Tenant;
import com.plataformadecisao.controlplane.tenant.domain.port.out.TenantRepositoryPort;
import com.plataformadecisao.core.tenant.TenantId;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Serviço de gestão de tenants lógicos (US-030, RN-031).
 */
public class TenantManagementService {

    private final TenantRepositoryPort repository;
    private final Clock clock;

    public TenantManagementService(TenantRepositoryPort repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public record CreateTenantCommand(String tenantId, String displayName, String description) {
    }

    public List<Tenant> listAll() {
        return repository.findAll();
    }

    public Tenant get(String rawTenantId) {
        TenantId tenantId = parse(rawTenantId);
        return repository.findByTenantId(tenantId.value())
            .orElseThrow(() -> new TenantNotFoundException(tenantId.value()));
    }

    public Tenant create(CreateTenantCommand command) {
        if (command == null) {
            throw new InvalidTenantException("Dados do tenant não podem ser nulos.");
        }
        TenantId tenantId = parse(command.tenantId());
        if (repository.existsByTenantId(tenantId.value())) {
            throw new TenantAlreadyExistsException(tenantId.value());
        }
        Instant now = clock.instant();
        Tenant tenant = new Tenant(null, tenantId, command.displayName(), command.description(), true, null, now, now);
        return repository.save(tenant);
    }

    public Tenant updateStatus(String rawTenantId, boolean active) {
        TenantId tenantId = parse(rawTenantId);
        if (TenantId.DEFAULT.equals(tenantId) && !active) {
            throw new InvalidTenantException("O tenant 'default' não pode ser desativado.");
        }
        Tenant existing = repository.findByTenantId(tenantId.value())
            .orElseThrow(() -> new TenantNotFoundException(tenantId.value()));
        return repository.save(existing.withActive(active, clock.instant()));
    }

    private TenantId parse(String raw) {
        try {
            return new TenantId(raw == null ? "" : raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new InvalidTenantException(ex.getMessage());
        }
    }
}
