package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineAlreadyExistsException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEnginePage;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSortDirection;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase.ListKieEnginesQuery;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/**
 * Adapter de persistência MongoDB implementando {@link KieEngineRepositoryPort}.
 */
@Component
public class MongoKieEngineRepositoryAdapter implements KieEngineRepositoryPort {

    private final SpringDataKieEngineRepository repository;
    private final KieEnginePersistenceMapper mapper;

    public MongoKieEngineRepositoryAdapter(
        SpringDataKieEngineRepository repository,
        KieEnginePersistenceMapper mapper
    ) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public boolean existsByEngineKey(EngineKey engineKey) {
        return repository.existsByTenantIdAndEngineKey(TenantContextHolder.currentId(), engineKey.value());
    }

    @Override
    public KieEngine save(KieEngine engine) {
        try {
            KieEngineDocument document = mapper.toDocument(engine);
            document.setTenantId(TenantContextHolder.currentId());
            if (engine.version() != null && engine.id() != null) {
                repository.findById(engine.id()).ifPresent(existing -> {
                    document.setTenantId(existing.getTenantId() == null ? TenantContextHolder.currentId() : existing.getTenantId());
                    document.setPublishedVersionSequence(existing.getPublishedVersionSequence());
                    document.setConnectorBindings(existing.getConnectorBindings());
                });
            }
            KieEngineDocument saved = repository.save(document);
            return mapper.toDomain(saved);
        } catch (DuplicateKeyException ex) {
            throw new KieEngineAlreadyExistsException(engine.engineKey().value());
        } catch (OptimisticLockingFailureException ex) {
            throw new KieEngineConcurrencyException(engine.engineKey().value());
        }
    }

    @Override
    public Optional<KieEngine> findByEngineKey(EngineKey engineKey) {
        return repository.findByTenantIdAndEngineKey(TenantContextHolder.currentId(), engineKey.value()).map(mapper::toDomain);
    }

    @Override
    public KieEnginePage findAll(ListKieEnginesQuery query) {
        Sort.Direction direction = query.sortDirection() == KieSortDirection.ASC
            ? Sort.Direction.ASC
            : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(
            query.page(),
            query.size(),
            Sort.by(direction, query.sortField().propertyName())
        );

        String tenantId = TenantContextHolder.currentId();
        String term = query.search();
        Page<KieEngineDocument> result = term == null
            ? repository.findByTenantId(tenantId, pageable)
            : repository
                .findByTenantIdAndEngineKeyContainingIgnoreCaseOrTenantIdAndNameContainingIgnoreCaseOrTenantIdAndDescriptionContainingIgnoreCaseOrTenantIdAndModelNameContainingIgnoreCase(
                    tenantId, term,
                    tenantId, term,
                    tenantId, term,
                    tenantId, term,
                    pageable
                );

        return new KieEnginePage(
            result.getContent().stream().map(mapper::toDomain).toList(),
            result.getNumber(),
            result.getSize(),
            result.getTotalElements(),
            result.getTotalPages()
        );
    }
}
