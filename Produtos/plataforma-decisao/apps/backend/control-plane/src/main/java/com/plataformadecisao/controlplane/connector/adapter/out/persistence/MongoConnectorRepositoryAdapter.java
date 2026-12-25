package com.plataformadecisao.controlplane.connector.adapter.out.persistence;

import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions;
import com.plataformadecisao.controlplane.connector.domain.model.ConnectorDispatchStatus;
import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorRepositoryPort;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.ConnectorBindingSubdocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieEngineDocument;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.enrichment.ConnectorAuthType;
import com.plataformadecisao.core.enrichment.ConnectorBinding;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.ConnectorHttpMethod;
import com.plataformadecisao.core.enrichment.FallbackPolicy;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Repository
public class MongoConnectorRepositoryAdapter implements ConnectorRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoConnectorRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public ManagedConnector save(ManagedConnector connector) {
        try {
            ConnectorDocument saved = mongoTemplate.save(toDocument(connector));
            return toDomain(saved);
        } catch (OptimisticLockingFailureException ex) {
            throw new ConnectorExceptions.ConnectorConcurrencyException(
                    "Conflito de concorrência ao salvar conector " + connector.definition().connectorKey());
        }
    }

    @Override
    public Optional<ManagedConnector> findByKey(String connectorKey) {
        ConnectorDocument doc = mongoTemplate.findOne(
                Query.query(tenantCriteria().and("connectorKey").is(connectorKey)), ConnectorDocument.class);
        return doc == null ? Optional.empty() : Optional.of(toDomain(doc));
    }

    @Override
    public boolean existsByKey(String connectorKey) {
        return mongoTemplate.exists(
                Query.query(tenantCriteria().and("connectorKey").is(connectorKey)), ConnectorDocument.class);
    }

    @Override
    public void deleteByKey(String connectorKey) {
        mongoTemplate.remove(
                Query.query(tenantCriteria().and("connectorKey").is(connectorKey)), ConnectorDocument.class);
    }

    @Override
    public List<ManagedConnector> findAll(String search, int page, int size) {
        Query query = Query.query(buildSearchCriteria(search))
                .with(Sort.by(Sort.Direction.ASC, "connectorKey"))
                .skip((long) page * size)
                .limit(size);
        return mongoTemplate.find(query, ConnectorDocument.class).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long count(String search) {
        return mongoTemplate.count(Query.query(buildSearchCriteria(search)), ConnectorDocument.class);
    }

    @Override
    public List<ManagedConnector> claimPendingDispatches(String owner, Instant now, Instant leaseUntil, int limit, int maxAttempts) {
        List<ManagedConnector> claimed = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            Criteria eligible = new Criteria().andOperator(
                    Criteria.where("dispatchStatus").in(ConnectorDispatchStatus.PENDING.name(), ConnectorDispatchStatus.FAILED.name()),
                    Criteria.where("dispatchAttempts").lt(maxAttempts),
                    new Criteria().orOperator(
                            Criteria.where("claimUntil").is(null),
                            Criteria.where("claimUntil").lt(now)
                    )
            );
            Query query = Query.query(eligible).with(Sort.by(Sort.Direction.ASC, "updatedAt")).limit(1);
            Update update = new Update()
                    .set("claimOwner", owner)
                    .set("claimUntil", leaseUntil)
                    .inc("dispatchAttempts", 1);
            ConnectorDocument doc = mongoTemplate.findAndModify(
                    query, update, FindAndModifyOptions.options().returnNew(true), ConnectorDocument.class);
            if (doc == null) {
                break;
            }
            claimed.add(toDomain(doc));
        }
        return claimed;
    }

    @Override
    public void markPublished(String connectorKey, Instant now) {
        Query query = Query.query(Criteria.where("connectorKey").is(connectorKey));
        Update update = new Update()
                .set("dispatchStatus", ConnectorDispatchStatus.PUBLISHED.name())
                .set("claimUntil", null)
                .set("claimOwner", null)
                .set("updatedAt", now);
        mongoTemplate.updateFirst(query, update, ConnectorDocument.class);
    }

    @Override
    public void markFailed(String connectorKey, Instant now) {
        Query query = Query.query(Criteria.where("connectorKey").is(connectorKey));
        Update update = new Update()
                .set("dispatchStatus", ConnectorDispatchStatus.FAILED.name())
                .set("claimUntil", now.plusSeconds(15))
                .set("updatedAt", now);
        mongoTemplate.updateFirst(query, update, ConnectorDocument.class);
    }

    @Override
    public boolean isConnectorInUse(String connectorKey) {
        Query q = Query.query(tenantCriteria().and("connectorBindings.connectorKey").is(connectorKey));
        return mongoTemplate.exists(q, EngineDocument.class) || mongoTemplate.exists(q, KieEngineDocument.class);
    }

    @Override
    public boolean engineExists(String engineType, String engineKey) {
        Query q = Query.query(tenantCriteria().and("engineKey").is(engineKey));
        return "APACHE_KIE_DMN".equalsIgnoreCase(engineType)
                ? mongoTemplate.exists(q, KieEngineDocument.class)
                : mongoTemplate.exists(q, EngineDocument.class);
    }

    @Override
    public List<ConnectorBinding> getEngineBindings(String engineType, String engineKey) {
        Query q = Query.query(tenantCriteria().and("engineKey").is(engineKey));
        List<ConnectorBindingSubdocument> subs;
        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            KieEngineDocument doc = mongoTemplate.findOne(q, KieEngineDocument.class);
            subs = doc == null ? null : doc.getConnectorBindings();
        } else {
            EngineDocument doc = mongoTemplate.findOne(q, EngineDocument.class);
            subs = doc == null ? null : doc.getConnectorBindings();
        }
        if (subs == null) {
            return List.of();
        }
        return subs.stream()
                .map(s -> new ConnectorBinding(
                        s.getConnectorKey(),
                        s.getOrder() == null ? 0 : s.getOrder(),
                        s.getEnabled() == null || s.getEnabled(),
                        s.getFieldMappings()))
                .toList();
    }

    @Override
    public void saveEngineBindings(String engineType, String engineKey, List<ConnectorBinding> bindings) {
        List<ConnectorBindingSubdocument> subs = bindings.stream()
                .map(b -> new ConnectorBindingSubdocument(b.connectorKey(), b.order(), b.enabled(), b.fieldMappings()))
                .toList();
        Query q = Query.query(tenantCriteria().and("engineKey").is(engineKey));
        Update u = new Update().set("connectorBindings", subs);
        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            mongoTemplate.updateFirst(q, u, KieEngineDocument.class);
        } else {
            mongoTemplate.updateFirst(q, u, EngineDocument.class);
        }
    }

    @Override
    public Set<String> findNativeInputFieldNames(String engineKey) {
        EngineDocument doc = mongoTemplate.findOne(
                Query.query(tenantCriteria().and("engineKey").is(engineKey)), EngineDocument.class);
        if (doc == null || doc.getInputFields() == null) {
            return Set.of();
        }
        Set<String> names = new LinkedHashSet<>();
        for (EngineDocument.InputFieldSubdocument f : doc.getInputFields()) {
            if (f.getName() != null && !f.getName().isBlank()) {
                names.add(f.getName());
            }
        }
        return Set.copyOf(names);
    }

    private Criteria tenantCriteria() {
        return Criteria.where("tenantId").is(TenantContextHolder.currentId());
    }

    private Criteria buildSearchCriteria(String search) {
        Criteria base = tenantCriteria();
        if (search == null || search.isBlank()) {
            return base;
        }
        Pattern pattern = Pattern.compile(Pattern.quote(search.trim()), Pattern.CASE_INSENSITIVE);
        return base.orOperator(
                Criteria.where("connectorKey").regex(pattern),
                Criteria.where("name").regex(pattern)
        );
    }

    private ConnectorDocument toDocument(ManagedConnector c) {
        ConnectorDefinition d = c.definition();
        ConnectorDocument doc = new ConnectorDocument();
        doc.setId(c.id());
        doc.setTenantId(TenantContextHolder.currentId());
        doc.setConnectorKey(d.connectorKey());
        doc.setName(d.name());
        doc.setBaseUrl(d.baseUrl());
        doc.setPathTemplate(d.pathTemplate());
        doc.setHttpMethod(d.httpMethod().name());
        doc.setAuthType(d.authType().name());
        doc.setSecretEnvVarName(d.secretEnvVarName());
        doc.setTimeoutMs(d.timeoutMs());
        doc.setCacheTtlSeconds(d.cacheTtlSeconds());
        doc.setFallbackPolicy(d.fallbackPolicy().name());
        doc.setDefaultValues(d.defaultValues());
        doc.setRequestMapping(d.requestMapping());
        doc.setResponseMapping(d.responseMapping());
        doc.setConfigVersion(d.configVersion());
        doc.setDispatchStatus(c.dispatchStatus().name());
        doc.setDispatchAttempts(c.dispatchAttempts());
        doc.setClaimUntil(c.claimUntil());
        doc.setClaimOwner(c.claimOwner());
        doc.setVersion(c.version());
        doc.setCreatedAt(c.createdAt());
        doc.setUpdatedAt(c.updatedAt());
        return doc;
    }

    private ManagedConnector toDomain(ConnectorDocument doc) {
        ConnectorDefinition def = new ConnectorDefinition(
                doc.getConnectorKey(),
                doc.getName(),
                doc.getBaseUrl(),
                doc.getPathTemplate(),
                ConnectorHttpMethod.valueOf(doc.getHttpMethod()),
                ConnectorAuthType.valueOf(doc.getAuthType()),
                doc.getSecretEnvVarName(),
                doc.getTimeoutMs(),
                doc.getCacheTtlSeconds(),
                FallbackPolicy.valueOf(doc.getFallbackPolicy()),
                doc.getDefaultValues(),
                doc.getRequestMapping(),
                doc.getResponseMapping(),
                doc.getConfigVersion()
        );
        return new ManagedConnector(
                doc.getId(),
                def,
                ConnectorDispatchStatus.valueOf(doc.getDispatchStatus()),
                doc.getDispatchAttempts(),
                doc.getClaimUntil(),
                doc.getClaimOwner(),
                doc.getVersion(),
                doc.getCreatedAt(),
                doc.getUpdatedAt()
        );
    }
}
