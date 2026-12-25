package com.plataformadecisao.controlplane.engine.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineAlreadyExistsException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePage;
import com.plataformadecisao.controlplane.engine.domain.model.SortDirection;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase.ListEnginesQuery;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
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
 * Adapter de persistência MongoDB implementando {@link EngineRepositoryPort}.
 */
@Component
public class MongoEngineRepositoryAdapter implements EngineRepositoryPort {

    private final SpringDataEngineRepository repository;
    private final EnginePersistenceMapper mapper;

    public MongoEngineRepositoryAdapter(
        SpringDataEngineRepository repository,
        EnginePersistenceMapper mapper
    ) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public boolean existsByEngineKey(EngineKey engineKey) {
        return repository.existsByTenantIdAndEngineKey(TenantContextHolder.currentId(), engineKey.value());
    }

    @Override
    public DecisionEngine save(DecisionEngine engine) {
        try {
            EngineDocument document = mapper.toDocument(engine);
            document.setTenantId(TenantContextHolder.currentId());
            if (engine.version() != null && engine.id() != null) {
                repository.findById(engine.id()).ifPresent(existing -> {
                    document.setTenantId(existing.getTenantId() == null ? TenantContextHolder.currentId() : existing.getTenantId());
                    document.setPublishedVersionSequence(existing.getPublishedVersionSequence());
                    document.setConnectorBindings(existing.getConnectorBindings());
                });
            }
            EngineDocument saved = repository.save(document);
            return mapper.toDomain(saved);
        } catch (DuplicateKeyException ex) {
            throw new EngineAlreadyExistsException(engine.engineKey().value());
        } catch (OptimisticLockingFailureException ex) {
            throw new EngineConcurrencyException(engine.engineKey().value());
        }
    }

    @Override
    public Optional<DecisionEngine> findByEngineKey(EngineKey engineKey) {
        return repository.findByTenantIdAndEngineKey(TenantContextHolder.currentId(), engineKey.value()).map(mapper::toDomain);
    }

    @Override
    public EnginePage findAll(ListEnginesQuery query) {
        Sort.Direction direction = query.sortDirection() == SortDirection.ASC
            ? Sort.Direction.ASC
            : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(
            query.page(),
            query.size(),
            Sort.by(direction, query.sortField().propertyName())
        );

        String tenantId = TenantContextHolder.currentId();
        Page<EngineDocument> result = query.search() == null
            ? repository.findByTenantId(tenantId, pageable)
            : repository.findByTenantIdAndEngineKeyContainingIgnoreCaseOrTenantIdAndNameContainingIgnoreCase(
                tenantId,
                query.search(),
                tenantId,
                query.search(),
                pageable
            );

        return new EnginePage(
            result.getContent().stream().map(mapper::toDomain).toList(),
            result.getNumber(),
            result.getSize(),
            result.getTotalElements(),
            result.getTotalPages()
        );
    }
}
