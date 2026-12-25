package com.plataformadecisao.controlplane.backtest.adapter.out.persistence;

import com.plataformadecisao.controlplane.backtest.domain.model.BacktestDivergenceRecord;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestSourceType;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestStatus;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestRepositoryPort;
import com.plataformadecisao.core.backtest.BacktestImpactSummary;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class MongoBacktestRepositoryAdapter implements BacktestRepositoryPort {

    private static final String JOBS = "backtest_jobs";
    private static final String RESULTS = "backtest_results";

    private final MongoTemplate mongoTemplate;

    public MongoBacktestRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public BacktestJob insert(BacktestJob job) {
        return toDomain(mongoTemplate.insert(toDocument(job), JOBS));
    }

    @Override
    public Optional<BacktestJob> findById(String jobId) {
        return Optional.ofNullable(mongoTemplate.findById(jobId, BacktestJobDocument.class, JOBS))
            .map(MongoBacktestRepositoryAdapter::toDomain);
    }

    @Override
    public List<BacktestJob> findByEngine(String engineType, String engineKey, BacktestStatus status, int page, int size) {
        Query q = buildJobQuery(engineType, engineKey, status)
            .with(Sort.by(Sort.Direction.DESC, "createdAt"))
            .skip((long) page * size)
            .limit(size);
        return mongoTemplate.find(q, BacktestJobDocument.class, JOBS).stream()
            .map(MongoBacktestRepositoryAdapter::toDomain).toList();
    }

    @Override
    public long countByEngine(String engineType, String engineKey, BacktestStatus status) {
        return mongoTemplate.count(buildJobQuery(engineType, engineKey, status), BacktestJobDocument.class, JOBS);
    }

    @Override
    public Optional<BacktestJob> claimNextQueued(String jobId, Instant claimUntil, String claimOwner) {
        Query q = new Query()
            .addCriteria(Criteria.where("_id").is(jobId))
            .addCriteria(Criteria.where("status").is(BacktestStatus.QUEUED.name()))
            .addCriteria(Criteria.where("cancelRequested").is(false));
        Update u = new Update()
            .set("status", BacktestStatus.RUNNING.name())
            .set("claimUntil", claimUntil)
            .set("claimOwner", claimOwner);
        BacktestJobDocument doc = mongoTemplate.findAndModify(
            q, u, FindAndModifyOptions.options().returnNew(true), BacktestJobDocument.class, JOBS
        );
        return Optional.ofNullable(doc).map(MongoBacktestRepositoryAdapter::toDomain);
    }

    @Override
    public void updateProgress(String jobId, long processedRows, long changedRows, long errorRows) {
        Update u = new Update()
            .set("processedRows", processedRows)
            .set("changedRows", changedRows)
            .set("errorRows", errorRows);
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(jobId)), u, JOBS);
    }

    @Override
    public boolean isCancelRequested(String jobId) {
        BacktestJobDocument doc = mongoTemplate.findById(jobId, BacktestJobDocument.class, JOBS);
        return doc != null && doc.isCancelRequested();
    }

    @Override
    public boolean requestCancel(String jobId, Instant now) {
        Query q = new Query()
            .addCriteria(Criteria.where("_id").is(jobId))
            .addCriteria(Criteria.where("status").in(BacktestStatus.QUEUED.name(), BacktestStatus.RUNNING.name()));
        Update u = new Update()
            .set("cancelRequested", true)
            .set("status", BacktestStatus.CANCELLED.name())
            .set("completedAt", now)
            .unset("claimUntil")
            .unset("claimOwner");
        return mongoTemplate.updateFirst(q, u, JOBS).getModifiedCount() > 0;
    }

    @Override
    public void markCompleted(String jobId, long totalRows, long processedRows, long changedRows, long errorRows, BacktestImpactSummary summary, Instant completedAt) {
        Update u = new Update()
            .set("status", BacktestStatus.COMPLETED.name())
            .set("totalRows", totalRows)
            .set("processedRows", processedRows)
            .set("changedRows", changedRows)
            .set("errorRows", errorRows)
            .set("impactSummary", summary)
            .set("completedAt", completedAt)
            .unset("uploadFilePath")
            .unset("claimUntil")
            .unset("claimOwner");
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(jobId)), u, JOBS);
    }

    @Override
    public void markCancelled(String jobId, long processedRows, long changedRows, long errorRows, Instant completedAt) {
        Update u = new Update()
            .set("status", BacktestStatus.CANCELLED.name())
            .set("processedRows", processedRows)
            .set("changedRows", changedRows)
            .set("errorRows", errorRows)
            .set("completedAt", completedAt)
            .unset("uploadFilePath")
            .unset("claimUntil")
            .unset("claimOwner");
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(jobId)), u, JOBS);
    }

    @Override
    public void markFailed(String jobId, String errorMessage, Instant completedAt) {
        Update u = new Update()
            .set("status", BacktestStatus.FAILED.name())
            .set("errorMessage", errorMessage)
            .set("completedAt", completedAt)
            .unset("uploadFilePath")
            .unset("claimUntil")
            .unset("claimOwner");
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(jobId)), u, JOBS);
    }

    @Override
    public void saveResultsBatch(List<BacktestDivergenceRecord> records) {
        List<BacktestResultDocument> docs = records.stream().map(r -> {
            BacktestResultDocument d = new BacktestResultDocument();
            d.setId(r.id());
            d.setJobId(r.jobId());
            d.setRowIndex(r.rowIndex());
            d.setInputMasked(r.inputMasked());
            d.setBaselineOutput(r.baselineOutput());
            d.setCandidateOutput(r.candidateOutput());
            d.setChanged(r.changed());
            d.setErrorMessage(r.errorMessage());
            d.setFromValue(r.fromValue());
            d.setToValue(r.toValue());
            d.setExpiresAt(r.expiresAt());
            return d;
        }).toList();
        mongoTemplate.insert(docs, RESULTS);
    }

    @Override
    public List<BacktestDivergenceRecord> findResults(String jobId, String fromValue, String toValue, int page, int size) {
        Query q = buildResultQuery(jobId, fromValue, toValue)
            .with(Sort.by(Sort.Direction.ASC, "rowIndex"))
            .skip((long) page * size)
            .limit(size);
        return mongoTemplate.find(q, BacktestResultDocument.class, RESULTS).stream()
            .map(d -> new BacktestDivergenceRecord(
                d.getId(), d.getJobId(), d.getRowIndex(), d.getInputMasked(),
                d.getBaselineOutput(), d.getCandidateOutput(), d.isChanged(),
                d.getErrorMessage(), d.getFromValue(), d.getToValue(), d.getExpiresAt()
            )).toList();
    }

    @Override
    public long countResults(String jobId, String fromValue, String toValue) {
        return mongoTemplate.count(buildResultQuery(jobId, fromValue, toValue), BacktestResultDocument.class, RESULTS);
    }

    private static Query buildJobQuery(String engineType, String engineKey, BacktestStatus status) {
        Query q = new Query()
            .addCriteria(Criteria.where("engineType").is(engineType))
            .addCriteria(Criteria.where("engineKey").is(engineKey));
        if (status != null) {
            q.addCriteria(Criteria.where("status").is(status.name()));
        }
        return q;
    }

    private static Query buildResultQuery(String jobId, String fromValue, String toValue) {
        Query q = new Query().addCriteria(Criteria.where("jobId").is(jobId));
        if (fromValue != null && !fromValue.isBlank()) {
            q.addCriteria(Criteria.where("fromValue").is(fromValue.trim()));
        }
        if (toValue != null && !toValue.isBlank()) {
            q.addCriteria(Criteria.where("toValue").is(toValue.trim()));
        }
        return q;
    }

    private static BacktestJobDocument toDocument(BacktestJob j) {
        BacktestJobDocument d = new BacktestJobDocument();
        d.setId(j.id());
        d.setEngineType(j.engineType());
        d.setEngineKey(j.engineKey());
        d.setName(j.name());
        d.setStatus(j.status().name());
        d.setSourceType(j.sourceType().name());
        d.setBaselineVersion(j.baselineVersion());
        d.setCandidateTarget(j.candidateTarget());
        d.setCandidateVersion(j.candidateVersion());
        d.setCandidateChecksumSha256(j.candidateChecksumSha256());
        d.setPrimaryOutputField(j.primaryOutputField());
        d.setUploadFilePath(j.uploadFilePath());
        d.setTotalRows(j.totalRows());
        d.setProcessedRows(j.processedRows());
        d.setChangedRows(j.changedRows());
        d.setErrorRows(j.errorRows());
        d.setCancelRequested(j.cancelRequested());
        d.setImpactSummary(j.impactSummary());
        d.setErrorMessage(j.errorMessage());
        d.setCreatedBy(j.createdBy());
        d.setCreatedAt(j.createdAt());
        d.setCompletedAt(j.completedAt());
        d.setExpiresAt(j.expiresAt());
        return d;
    }

    private static BacktestJob toDomain(BacktestJobDocument d) {
        return new BacktestJob(
            d.getId(), d.getEngineType(), d.getEngineKey(), d.getName(),
            BacktestStatus.valueOf(d.getStatus()), BacktestSourceType.valueOf(d.getSourceType()),
            d.getBaselineVersion(), d.getCandidateTarget(), d.getCandidateVersion(),
            d.getCandidateChecksumSha256(), d.getPrimaryOutputField(), d.getUploadFilePath(),
            d.getTotalRows(), d.getProcessedRows(), d.getChangedRows(), d.getErrorRows(),
            d.isCancelRequested(), d.getImpactSummary(), d.getErrorMessage(),
            d.getCreatedBy(), d.getCreatedAt(), d.getCompletedAt(), d.getExpiresAt()
        );
    }
}
