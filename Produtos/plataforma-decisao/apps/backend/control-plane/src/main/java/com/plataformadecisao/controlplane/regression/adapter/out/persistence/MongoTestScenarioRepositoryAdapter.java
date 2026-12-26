package com.plataformadecisao.controlplane.regression.adapter.out.persistence;

import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestScenarioRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftPersistenceMapper;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoTestScenarioRepositoryAdapter implements TestScenarioRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoTestScenarioRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public TestScenario save(TestScenario scenario) {
        TestScenarioDocument doc = new TestScenarioDocument();
        doc.setId(scenario.id());
        doc.setTenantId(TenantContextHolder.currentId());
        doc.setEngineType(scenario.engineType());
        doc.setEngineKey(scenario.engineKey());
        doc.setName(scenario.name());
        doc.setDescription(scenario.description());
        doc.setInput(RuleDraftPersistenceMapper.toMongoMap(scenario.input()));
        doc.setExpectedOutput(RuleDraftPersistenceMapper.toMongoMap(scenario.expectedOutput()));
        doc.setExpectedMatched(scenario.expectedMatched());
        doc.setEnabled(scenario.enabled());
        doc.setSourceFormat(scenario.sourceFormat());
        doc.setVersion(scenario.version());
        doc.setCreatedBy(scenario.createdBy());
        doc.setCreatedAt(scenario.createdAt());
        doc.setUpdatedAt(scenario.updatedAt());
        TestScenarioDocument saved = mongoTemplate.save(doc);
        return toDomain(saved);
    }

    @Override
    public Optional<TestScenario> findById(String engineType, String engineKey, String scenarioId) {
        Query q = new Query(Criteria.where("_id").is(scenarioId)
            .and("tenantId").is(TenantContextHolder.currentId())
            .and("engineType").is(engineType)
            .and("engineKey").is(engineKey));
        return Optional.ofNullable(mongoTemplate.findOne(q, TestScenarioDocument.class))
            .map(MongoTestScenarioRepositoryAdapter::toDomain);
    }

    @Override
    public boolean existsByName(String engineType, String engineKey, String name) {
        Query q = new Query(Criteria.where("tenantId").is(TenantContextHolder.currentId())
            .and("engineType").is(engineType)
            .and("engineKey").is(engineKey)
            .and("name").is(name));
        return mongoTemplate.exists(q, TestScenarioDocument.class);
    }

    @Override
    public List<TestScenario> findEnabled(String engineType, String engineKey) {
        Query q = new Query(Criteria.where("tenantId").is(TenantContextHolder.currentId())
            .and("engineType").is(engineType)
            .and("engineKey").is(engineKey)
            .and("enabled").is(true))
            .with(Sort.by(Sort.Direction.ASC, "name"));
        return mongoTemplate.find(q, TestScenarioDocument.class).stream()
            .map(MongoTestScenarioRepositoryAdapter::toDomain)
            .toList();
    }

    @Override
    public List<TestScenario> findPage(String engineType, String engineKey, Boolean enabledFilter, int page, int size) {
        Criteria criteria = Criteria.where("tenantId").is(TenantContextHolder.currentId())
            .and("engineType").is(engineType)
            .and("engineKey").is(engineKey);
        if (enabledFilter != null) {
            criteria = criteria.and("enabled").is(enabledFilter);
        }
        Query q = new Query(criteria)
            .with(PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name")));
        return mongoTemplate.find(q, TestScenarioDocument.class).stream()
            .map(MongoTestScenarioRepositoryAdapter::toDomain)
            .toList();
    }

    @Override
    public long count(String engineType, String engineKey, Boolean enabledFilter) {
        Criteria criteria = Criteria.where("tenantId").is(TenantContextHolder.currentId())
            .and("engineType").is(engineType)
            .and("engineKey").is(engineKey);
        if (enabledFilter != null) {
            criteria = criteria.and("enabled").is(enabledFilter);
        }
        return mongoTemplate.count(new Query(criteria), TestScenarioDocument.class);
    }

    @Override
    public void deleteById(String engineType, String engineKey, String scenarioId) {
        Query q = new Query(Criteria.where("_id").is(scenarioId)
            .and("tenantId").is(TenantContextHolder.currentId())
            .and("engineType").is(engineType)
            .and("engineKey").is(engineKey));
        mongoTemplate.remove(q, TestScenarioDocument.class);
    }

    private static TestScenario toDomain(TestScenarioDocument doc) {
        return new TestScenario(
            doc.getId(),
            doc.getEngineType(),
            doc.getEngineKey(),
            doc.getName(),
            doc.getDescription(),
            RuleDraftPersistenceMapper.toDomainMap(doc.getInput()),
            RuleDraftPersistenceMapper.toDomainMap(doc.getExpectedOutput()),
            doc.getExpectedMatched(),
            doc.isEnabled(),
            doc.getSourceFormat(),
            doc.getVersion(),
            doc.getCreatedBy(),
            doc.getCreatedAt(),
            doc.getUpdatedAt()
        );
    }
}
