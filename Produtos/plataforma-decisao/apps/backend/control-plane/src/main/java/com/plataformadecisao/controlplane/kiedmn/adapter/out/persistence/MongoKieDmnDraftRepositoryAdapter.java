package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

/**
 * Adapter MongoDB implementando {@link KieDmnDraftRepositoryPort}.
 */
@Component
public class MongoKieDmnDraftRepositoryAdapter implements KieDmnDraftRepositoryPort {

    private final SpringDataKieDmnDraftRepository repository;
    private final KieDmnDraftPersistenceMapper mapper;

    public MongoKieDmnDraftRepositoryAdapter(
        SpringDataKieDmnDraftRepository repository,
        KieDmnDraftPersistenceMapper mapper
    ) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public Optional<KieDmnDraft> findByEngineKey(EngineKey engineKey) {
        return repository.findByTenantIdAndEngineKey(TenantContextHolder.currentId(), engineKey.value()).map(mapper::toDomain);
    }

    @Override
    public KieDmnDraft save(KieDmnDraft draft) {
        try {
            KieDmnDraftDocument doc = mapper.toDocument(draft);
            doc.setTenantId(TenantContextHolder.currentId());
            KieDmnDraftDocument saved = repository.save(doc);
            return mapper.toDomain(saved);
        } catch (DuplicateKeyException | OptimisticLockingFailureException ex) {
            throw new KieDmnDraftConcurrencyException(draft.engineKey().value());
        }
    }
}
