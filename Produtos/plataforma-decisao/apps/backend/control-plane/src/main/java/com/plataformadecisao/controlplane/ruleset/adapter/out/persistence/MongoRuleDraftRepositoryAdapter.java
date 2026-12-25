package com.plataformadecisao.controlplane.ruleset.adapter.out.persistence;

import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

/**
 * Adapter de persistência MongoDB implementando {@link RuleDraftRepositoryPort}.
 */
@Component
public class MongoRuleDraftRepositoryAdapter implements RuleDraftRepositoryPort {

    private final SpringDataRuleDraftRepository repository;
    private final RuleDraftPersistenceMapper mapper;

    public MongoRuleDraftRepositoryAdapter(
        SpringDataRuleDraftRepository repository,
        RuleDraftPersistenceMapper mapper
    ) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public Optional<RuleDraft> findByEngineKey(EngineKey engineKey) {
        return repository.findByTenantIdAndEngineKey(TenantContextHolder.currentId(), engineKey.value()).map(mapper::toDomain);
    }

    @Override
    public RuleDraft save(RuleDraft draft) {
        try {
            RuleDraftDocument doc = mapper.toDocument(draft);
            doc.setTenantId(TenantContextHolder.currentId());
            RuleDraftDocument saved = repository.save(doc);
            return mapper.toDomain(saved);
        } catch (DuplicateKeyException | OptimisticLockingFailureException ex) {
            throw new RuleDraftConcurrencyException(draft.engineKey().value());
        }
    }
}
