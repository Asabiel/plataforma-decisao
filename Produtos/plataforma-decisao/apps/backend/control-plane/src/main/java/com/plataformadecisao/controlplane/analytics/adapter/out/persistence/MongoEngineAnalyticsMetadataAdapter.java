package com.plataformadecisao.controlplane.analytics.adapter.out.persistence;

import com.plataformadecisao.controlplane.analytics.domain.port.EngineAnalyticsMetadataPort;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EnginePersistenceMapper;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnSnapshotDocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieEngineDocument;
import com.plataformadecisao.controlplane.publication.adapter.out.persistence.RuleSnapshotDocument;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.audit.AuditPolicy;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
public class MongoEngineAnalyticsMetadataAdapter implements EngineAnalyticsMetadataPort {

    private final MongoTemplate mongoTemplate;

    public MongoEngineAnalyticsMetadataAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Optional<EngineAnalyticsMetadata> findMetadata(String engineType, String engineKey) {
        String tenantId = TenantContextHolder.currentId();
        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            KieEngineDocument doc = mongoTemplate.findOne(
                    Query.query(Criteria.where("tenantId").is(tenantId).and("engineKey").is(engineKey)),
                    KieEngineDocument.class);
            if (doc == null) {
                return Optional.empty();
            }
            return Optional.of(toKieMetadata(doc));
        }
        EngineDocument doc = mongoTemplate.findOne(
                Query.query(Criteria.where("tenantId").is(tenantId).and("engineKey").is(engineKey)),
                EngineDocument.class);
        if (doc == null) {
            return Optional.empty();
        }
        return Optional.of(toNativeMetadata(doc));
    }

    @Override
    public List<EngineAnalyticsMetadata> findAllWithDriftEnabled() {
        List<EngineAnalyticsMetadata> result = new ArrayList<>();
        Query enabledQuery = Query.query(Criteria.where("driftPolicy.enabled").is(true));
        for (EngineDocument doc : mongoTemplate.find(enabledQuery, EngineDocument.class)) {
            result.add(toNativeMetadata(doc));
        }
        for (KieEngineDocument doc : mongoTemplate.find(enabledQuery, KieEngineDocument.class)) {
            result.add(toKieMetadata(doc));
        }
        return result;
    }

    @Override
    public List<PublishedRuleRef> findLatestPublishedRules(String engineType, String engineKey) {
        String tenantId = TenantContextHolder.currentId();
        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            Query q = Query.query(Criteria.where("tenantId").is(tenantId).and("engineKey").is(engineKey))
                    .with(Sort.by(Sort.Direction.DESC, "versionNumber"))
                    .limit(1);
            KieDmnSnapshotDocument snap = mongoTemplate.findOne(q, KieDmnSnapshotDocument.class);
            if (snap == null || snap.getModelSummary() == null || snap.getModelSummary().getDecisionNames() == null) {
                return List.of();
            }
            return snap.getModelSummary().getDecisionNames().stream()
                    .map(name -> new PublishedRuleRef(name, name, true))
                    .toList();
        }
        Query q = Query.query(Criteria.where("tenantId").is(tenantId).and("engineKey").is(engineKey))
                .with(Sort.by(Sort.Direction.DESC, "versionNumber"))
                .limit(1);
        RuleSnapshotDocument snap = mongoTemplate.findOne(q, RuleSnapshotDocument.class);
        if (snap == null || snap.getRules() == null) {
            return List.of();
        }
        return snap.getRules().stream()
                .map(r -> new PublishedRuleRef(r.id(), r.description() != null ? r.description() : r.id(), r.enabled()))
                .toList();
    }

    private static EngineAnalyticsMetadata toNativeMetadata(EngineDocument doc) {
        AuditPolicy audit = EnginePersistenceMapper.toAuditPolicy(doc.getAuditPolicy());
        Set<String> pii = new LinkedHashSet<>(audit.maskedFields());
        if (doc.getOutputFields() != null) {
            doc.getOutputFields().stream()
                    .filter(f -> Boolean.TRUE.equals(f.getPii()))
                    .map(EngineDocument.OutputFieldSubdocument::getName)
                    .forEach(pii::add);
        }
        return new EngineAnalyticsMetadata(
                "NATIVE", doc.getEngineKey(),
                EnginePersistenceMapper.toDriftPolicy(doc.getDriftPolicy()),
                audit.sampleRate(), pii);
    }

    private static EngineAnalyticsMetadata toKieMetadata(KieEngineDocument doc) {
        AuditPolicy audit = EnginePersistenceMapper.toAuditPolicy(doc.getAuditPolicy());
        Set<String> pii = new LinkedHashSet<>(audit.maskedFields());
        return new EngineAnalyticsMetadata(
                "APACHE_KIE_DMN", doc.getEngineKey(),
                EnginePersistenceMapper.toDriftPolicy(doc.getDriftPolicy()),
                audit.sampleRate(), pii);
    }
}
