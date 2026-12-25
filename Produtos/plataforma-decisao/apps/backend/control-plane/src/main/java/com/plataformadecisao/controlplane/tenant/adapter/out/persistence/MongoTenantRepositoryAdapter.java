package com.plataformadecisao.controlplane.tenant.adapter.out.persistence;

import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantAlreadyExistsException;
import com.plataformadecisao.controlplane.tenant.domain.model.Tenant;
import com.plataformadecisao.controlplane.tenant.domain.port.out.TenantRepositoryPort;
import com.plataformadecisao.core.tenant.TenantId;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoTenantRepositoryAdapter implements TenantRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoTenantRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Tenant save(Tenant tenant) {
        try {
            TenantDocument doc = new TenantDocument();
            doc.setId(tenant.id());
            doc.setTenantId(tenant.tenantId().value());
            doc.setDisplayName(tenant.displayName());
            doc.setDescription(tenant.description());
            doc.setActive(tenant.active());
            doc.setVersion(tenant.version());
            doc.setCreatedAt(tenant.createdAt());
            doc.setUpdatedAt(tenant.updatedAt());
            TenantDocument saved = mongoTemplate.save(doc);
            return toDomain(saved);
        } catch (DuplicateKeyException ex) {
            throw new TenantAlreadyExistsException(tenant.tenantId().value());
        }
    }

    @Override
    public Optional<Tenant> findByTenantId(String tenantId) {
        TenantDocument doc = mongoTemplate.findOne(
            Query.query(Criteria.where("tenantId").is(tenantId)),
            TenantDocument.class
        );
        return doc == null ? Optional.empty() : Optional.of(toDomain(doc));
    }

    @Override
    public boolean existsByTenantId(String tenantId) {
        return mongoTemplate.exists(
            Query.query(Criteria.where("tenantId").is(tenantId)),
            TenantDocument.class
        );
    }

    @Override
    public List<Tenant> findAll() {
        Query q = new Query().with(Sort.by(Sort.Direction.ASC, "tenantId"));
        return mongoTemplate.find(q, TenantDocument.class).stream().map(this::toDomain).toList();
    }

    private Tenant toDomain(TenantDocument doc) {
        return new Tenant(
            doc.getId(),
            new TenantId(doc.getTenantId()),
            doc.getDisplayName(),
            doc.getDescription(),
            doc.isActive(),
            doc.getVersion(),
            doc.getCreatedAt(),
            doc.getUpdatedAt()
        );
    }
}
