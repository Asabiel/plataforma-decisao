package com.plataformadecisao.controlplane.tenant.domain.port.out;

import com.plataformadecisao.controlplane.tenant.domain.model.Tenant;
import java.util.List;
import java.util.Optional;

public interface TenantRepositoryPort {

    Tenant save(Tenant tenant);

    Optional<Tenant> findByTenantId(String tenantId);

    boolean existsByTenantId(String tenantId);

    List<Tenant> findAll();
}
