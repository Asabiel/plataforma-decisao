package com.plataformadecisao.controlplane.mlregistry.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieEngineDocument;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelAlreadyExistsException;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModel;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelOutboxEvent;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelVersion;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.EngineMlBindingRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelOutboxRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelVersionRepositoryPort;
import com.plataformadecisao.core.ml.MlFieldSchema;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.MlModelStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class MongoMlRegistryAdapter implements
    MlModelRepositoryPort,
    MlModelVersionRepositoryPort,
    EngineMlBindingRepositoryPort,
    MlModelOutboxRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoMlRegistryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Document("ml_models")
    @CompoundIndex(name = "idx_ml_models_tenant_key_unique", def = "{'tenantId': 1, 'modelKey': 1}", unique = true)
    public static class MlModelDoc {
        @Id public String id;
        public String tenantId;
        public String modelKey;
        public String name;
        public String description;
        public String format;
        public String status;
        public int latestVersion;
        public String createdBy;
        @Version public Long version;
        public Instant createdAt;
        public Instant updatedAt;
    }

    @Document("ml_model_versions")
    @CompoundIndex(name = "idx_ml_versions_tenant_key_ver_unique", def = "{'tenantId': 1, 'modelKey': 1, 'versionNumber': 1}", unique = true)
    public static class MlModelVersionDoc {
        @Id public String id;
        public String tenantId;
        public String modelKey;
        public int versionNumber;
        public String format;
        public String checksumSha256;
        public long sizeBytes;
        public String artifactStorageId;
        public List<MlFieldSchema> inputSchema;
        public List<MlFieldSchema> outputSchema;
        public String algorithmName;
        public String releaseNotes;
        public String uploadedBy;
        public Instant uploadedAt;
    }

    @Document("engine_ml_bindings")
    @CompoundIndex(name = "idx_engine_ml_bindings_unique", def = "{'tenantId': 1, 'engineType': 1, 'engineKey': 1}", unique = true)
    public static class EngineMlBindingsDoc {
        @Id public String id;
        public String tenantId;
        public String engineType;
        public String engineKey;
        public List<MlBindingSubdoc> bindings;
        public String updatedBy;
        public Instant updatedAt;
        @Version public Long version;
    }

    public static class MlBindingSubdoc {
        public String bindingId;
        public String modelKey;
        public int modelVersion;
        public String format;
        public Map<String, String> inputMapping;
        public Map<String, String> outputMapping;
        public boolean enabled;
        public boolean failClosed;
    }

    @Document("ml_model_outbox")
    @CompoundIndex(name = "idx_ml_outbox_status", def = "{'status': 1, 'createdAt': 1}")
    public static class MlOutboxDoc {
        @Id public String id;
        public String tenantId;
        public String modelKey;
        public int versionNumber;
        public String format;
        public String checksumSha256;
        public long sizeBytes;
        public String status;
        public int attempts;
        public Instant createdAt;
        public Instant publishedAt;
    }

    @Override
    public MlModel save(MlModel m) {
        MlModelDoc doc = new MlModelDoc();
        doc.id = m.id();
        doc.tenantId = m.tenantId();
        doc.modelKey = m.modelKey();
        doc.name = m.name();
        doc.description = m.description();
        doc.format = m.format().name();
        doc.status = m.status().name();
        doc.latestVersion = m.latestVersion();
        doc.createdBy = m.createdBy();
        doc.version = m.version();
        doc.createdAt = m.createdAt();
        doc.updatedAt = m.updatedAt();
        try {
            MlModelDoc saved = mongoTemplate.save(doc);
            return toModel(saved);
        } catch (DuplicateKeyException ex) {
            throw new MlModelAlreadyExistsException(m.modelKey());
        }
    }

    @Override
    public Optional<MlModel> findByKey(String tenantId, String modelKey) {
        MlModelDoc doc = mongoTemplate.findOne(
            Query.query(Criteria.where("tenantId").is(tenantId).and("modelKey").is(modelKey)),
            MlModelDoc.class
        );
        return doc == null ? Optional.empty() : Optional.of(toModel(doc));
    }

    @Override
    public boolean existsByKey(String tenantId, String modelKey) {
        return mongoTemplate.exists(
            Query.query(Criteria.where("tenantId").is(tenantId).and("modelKey").is(modelKey)),
            MlModelDoc.class
        );
    }

    @Override
    public List<MlModel> findAllByTenant(String tenantId) {
        Query q = Query.query(Criteria.where("tenantId").is(tenantId)).with(Sort.by(Sort.Direction.ASC, "modelKey"));
        return mongoTemplate.find(q, MlModelDoc.class).stream().map(this::toModel).toList();
    }

    @Override
    public MlModelVersion save(MlModelVersion v) {
        MlModelVersionDoc doc = new MlModelVersionDoc();
        doc.id = v.id();
        doc.tenantId = v.tenantId();
        doc.modelKey = v.modelKey();
        doc.versionNumber = v.versionNumber();
        doc.format = v.format().name();
        doc.checksumSha256 = v.checksumSha256();
        doc.sizeBytes = v.sizeBytes();
        doc.artifactStorageId = v.artifactStorageId();
        doc.inputSchema = v.inputSchema();
        doc.outputSchema = v.outputSchema();
        doc.algorithmName = v.algorithmName();
        doc.releaseNotes = v.releaseNotes();
        doc.uploadedBy = v.uploadedBy();
        doc.uploadedAt = v.uploadedAt();
        return toVersion(mongoTemplate.save(doc));
    }

    @Override
    public Optional<MlModelVersion> findByKeyAndVersion(String tenantId, String modelKey, int versionNumber) {
        MlModelVersionDoc doc = mongoTemplate.findOne(
            Query.query(Criteria.where("tenantId").is(tenantId).and("modelKey").is(modelKey).and("versionNumber").is(versionNumber)),
            MlModelVersionDoc.class
        );
        return doc == null ? Optional.empty() : Optional.of(toVersion(doc));
    }

    @Override
    public List<MlModelVersion> findAllByKey(String tenantId, String modelKey) {
        Query q = Query.query(Criteria.where("tenantId").is(tenantId).and("modelKey").is(modelKey))
            .with(Sort.by(Sort.Direction.DESC, "versionNumber"));
        return mongoTemplate.find(q, MlModelVersionDoc.class).stream().map(this::toVersion).toList();
    }

    @Override
    public boolean engineExists(String tenantId, String engineType, String engineKey) {
        Query q = Query.query(Criteria.where("tenantId").is(tenantId).and("engineKey").is(engineKey));
        return "APACHE_KIE_DMN".equalsIgnoreCase(engineType)
            ? mongoTemplate.exists(q, KieEngineDocument.class)
            : mongoTemplate.exists(q, EngineDocument.class);
    }

    @Override
    public List<MlModelBinding> getBindings(String tenantId, String engineType, String engineKey) {
        EngineMlBindingsDoc doc = mongoTemplate.findOne(
            Query.query(Criteria.where("tenantId").is(tenantId).and("engineType").is(engineType).and("engineKey").is(engineKey)),
            EngineMlBindingsDoc.class
        );
        if (doc == null || doc.bindings == null) {
            return List.of();
        }
        return doc.bindings.stream().map(s -> new MlModelBinding(
            s.bindingId, s.modelKey, s.modelVersion, MlModelFormat.valueOf(s.format),
            s.inputMapping, s.outputMapping, s.enabled, s.failClosed
        )).toList();
    }

    @Override
    public void saveBindings(String tenantId, String engineType, String engineKey, List<MlModelBinding> bindings, String actor, Instant now) {
        EngineMlBindingsDoc existing = mongoTemplate.findOne(
            Query.query(Criteria.where("tenantId").is(tenantId).and("engineType").is(engineType).and("engineKey").is(engineKey)),
            EngineMlBindingsDoc.class
        );
        EngineMlBindingsDoc doc = existing == null ? new EngineMlBindingsDoc() : existing;
        doc.tenantId = tenantId;
        doc.engineType = engineType;
        doc.engineKey = engineKey;
        doc.bindings = bindings.stream().map(b -> {
            MlBindingSubdoc s = new MlBindingSubdoc();
            s.bindingId = b.bindingId();
            s.modelKey = b.modelKey();
            s.modelVersion = b.modelVersion();
            s.format = b.format().name();
            s.inputMapping = b.inputMapping();
            s.outputMapping = b.outputMapping();
            s.enabled = b.enabled();
            s.failClosed = b.failClosed();
            return s;
        }).toList();
        doc.updatedBy = actor;
        doc.updatedAt = now;
        mongoTemplate.save(doc);
    }

    @Override
    public boolean isModelInUse(String tenantId, String modelKey) {
        return mongoTemplate.exists(
            Query.query(Criteria.where("tenantId").is(tenantId)
                .and("bindings").elemMatch(Criteria.where("modelKey").is(modelKey).and("enabled").is(true))),
            EngineMlBindingsDoc.class
        );
    }

    @Override
    public MlModelOutboxEvent save(MlModelOutboxEvent e) {
        MlOutboxDoc doc = new MlOutboxDoc();
        doc.id = e.id();
        doc.tenantId = e.tenantId();
        doc.modelKey = e.modelKey();
        doc.versionNumber = e.versionNumber();
        doc.format = e.format().name();
        doc.checksumSha256 = e.checksumSha256();
        doc.sizeBytes = e.sizeBytes();
        doc.status = e.status();
        doc.attempts = e.attempts();
        doc.createdAt = e.createdAt();
        doc.publishedAt = e.publishedAt();
        MlOutboxDoc saved = mongoTemplate.save(doc);
        return toOutbox(saved);
    }

    @Override
    public List<MlModelOutboxEvent> findPending(int limit) {
        Query q = Query.query(Criteria.where("status").in("PENDING", "FAILED").and("attempts").lt(5))
            .with(Sort.by(Sort.Direction.ASC, "createdAt"))
            .limit(limit);
        return mongoTemplate.find(q, MlOutboxDoc.class).stream().map(this::toOutbox).toList();
    }

    @Override
    public void markPublished(String id, Instant now) {
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(id)),
            new Update().set("status", "PUBLISHED").set("publishedAt", now),
            MlOutboxDoc.class
        );
    }

    @Override
    public void markFailed(String id, int nextAttempts) {
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(id)),
            new Update().set("status", "FAILED").set("attempts", nextAttempts),
            MlOutboxDoc.class
        );
    }

    private MlModel toModel(MlModelDoc d) {
        return new MlModel(
            d.id, d.tenantId, d.modelKey, d.name, d.description,
            MlModelFormat.valueOf(d.format), MlModelStatus.valueOf(d.status),
            d.latestVersion, d.createdBy, d.version, d.createdAt, d.updatedAt
        );
    }

    private MlModelVersion toVersion(MlModelVersionDoc d) {
        return new MlModelVersion(
            d.id, d.tenantId, d.modelKey, d.versionNumber, MlModelFormat.valueOf(d.format),
            d.checksumSha256, d.sizeBytes, d.artifactStorageId, d.inputSchema, d.outputSchema,
            d.algorithmName, d.releaseNotes, d.uploadedBy, d.uploadedAt
        );
    }

    private MlModelOutboxEvent toOutbox(MlOutboxDoc d) {
        return new MlModelOutboxEvent(
            d.id, d.tenantId, d.modelKey, d.versionNumber, MlModelFormat.valueOf(d.format),
            d.checksumSha256, d.sizeBytes, d.status, d.attempts, d.createdAt, d.publishedAt
        );
    }
}
