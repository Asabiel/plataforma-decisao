package com.plataformadecisao.controlplane.regression.adapter.out.persistence;

import com.plataformadecisao.controlplane.regression.adapter.out.persistence.TestSuiteRunDocument.RunResultSubdocument;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenarioRunResult;
import com.plataformadecisao.controlplane.regression.domain.model.TestSuiteRun;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestSuiteRunRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftPersistenceMapper;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoTestSuiteRunRepositoryAdapter implements TestSuiteRunRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoTestSuiteRunRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public TestSuiteRun save(TestSuiteRun run) {
        TestSuiteRunDocument doc = new TestSuiteRunDocument();
        doc.setId(run.id());
        doc.setEngineType(run.engineType());
        doc.setEngineKey(run.engineKey());
        doc.setTarget(run.target());
        doc.setTargetVersion(run.targetVersion());
        doc.setTargetChecksumSha256(run.targetChecksumSha256());
        doc.setStatus(run.status());
        doc.setTotalScenarios(run.totalScenarios());
        doc.setPassedCount(run.passedCount());
        doc.setFailedCount(run.failedCount());
        doc.setDurationMs(run.durationMs());
        doc.setResults(run.results().stream().map(MongoTestSuiteRunRepositoryAdapter::toSubdoc).toList());
        doc.setExecutedBy(run.executedBy());
        doc.setExecutedAt(run.executedAt());
        return toDomain(mongoTemplate.save(doc));
    }

    @Override
    public Optional<TestSuiteRun> findLatestForTarget(String engineType, String engineKey, String target) {
        Query q = new Query(Criteria.where("engineType").is(engineType)
            .and("engineKey").is(engineKey)
            .and("target").is(target))
            .with(Sort.by(Sort.Direction.DESC, "executedAt"))
            .limit(1);
        return Optional.ofNullable(mongoTemplate.findOne(q, TestSuiteRunDocument.class))
            .map(MongoTestSuiteRunRepositoryAdapter::toDomain);
    }

    @Override
    public List<TestSuiteRun> findPage(String engineType, String engineKey, int page, int size) {
        Query q = new Query(Criteria.where("engineType").is(engineType)
            .and("engineKey").is(engineKey))
            .with(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "executedAt")));
        return mongoTemplate.find(q, TestSuiteRunDocument.class).stream()
            .map(MongoTestSuiteRunRepositoryAdapter::toDomain)
            .toList();
    }

    @Override
    public long count(String engineType, String engineKey) {
        Query q = new Query(Criteria.where("engineType").is(engineType)
            .and("engineKey").is(engineKey));
        return mongoTemplate.count(q, TestSuiteRunDocument.class);
    }

    private static RunResultSubdocument toSubdoc(TestScenarioRunResult r) {
        RunResultSubdocument sub = new RunResultSubdocument();
        sub.setScenarioId(r.scenarioId());
        sub.setScenarioName(r.scenarioName());
        sub.setPassed(r.passed());
        sub.setActualMatched(r.actualMatched());
        sub.setExpectedOutput(RuleDraftPersistenceMapper.toMongoMap(r.expectedOutput()));
        sub.setActualOutput(RuleDraftPersistenceMapper.toMongoMap(r.actualOutput()));
        sub.setFieldDiffs(r.fieldDiffs());
        sub.setErrorMessage(r.errorMessage());
        return sub;
    }

    private static TestSuiteRun toDomain(TestSuiteRunDocument doc) {
        List<TestScenarioRunResult> results = doc.getResults() == null ? List.of()
            : doc.getResults().stream().map(s -> new TestScenarioRunResult(
                s.getScenarioId(),
                s.getScenarioName(),
                s.isPassed(),
                s.getActualMatched(),
                RuleDraftPersistenceMapper.toDomainMap(s.getExpectedOutput()),
                RuleDraftPersistenceMapper.toDomainMap(s.getActualOutput()),
                s.getFieldDiffs(),
                s.getErrorMessage()
            )).toList();
        return new TestSuiteRun(
            doc.getId(),
            doc.getEngineType(),
            doc.getEngineKey(),
            doc.getTarget(),
            doc.getTargetVersion(),
            doc.getTargetChecksumSha256(),
            doc.getStatus(),
            doc.getTotalScenarios(),
            doc.getPassedCount(),
            doc.getFailedCount(),
            doc.getDurationMs(),
            results,
            doc.getExecutedBy(),
            doc.getExecutedAt()
        );
    }
}
