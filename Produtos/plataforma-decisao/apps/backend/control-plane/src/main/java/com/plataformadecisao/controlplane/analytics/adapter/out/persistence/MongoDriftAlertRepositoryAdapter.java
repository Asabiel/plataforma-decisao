package com.plataformadecisao.controlplane.analytics.adapter.out.persistence;

import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlert;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlertStatus;
import com.plataformadecisao.controlplane.analytics.domain.port.DriftAlertRepositoryPort;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class MongoDriftAlertRepositoryAdapter implements DriftAlertRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoDriftAlertRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public DriftAlert save(DriftAlert alert) {
        DriftAlertDocument doc = new DriftAlertDocument();
        doc.setId(alert.id());
        doc.setEngineType(alert.engineType());
        doc.setEngineKey(alert.engineKey());
        doc.setMetricName(alert.metricName());
        doc.setFieldValue(alert.fieldValue());
        doc.setBaselinePercent(alert.baselinePercent());
        doc.setCurrentPercent(alert.currentPercent());
        doc.setDeltaPercent(alert.deltaPercent());
        doc.setSampleCount(alert.sampleCount());
        doc.setStatus(alert.status().name());
        doc.setDetectedAt(alert.detectedAt());
        doc.setAcknowledgedBy(alert.acknowledgedBy());
        doc.setAcknowledgedAt(alert.acknowledgedAt());
        doc.setNote(alert.note());
        return toDomain(mongoTemplate.save(doc));
    }

    @Override
    public Optional<DriftAlert> findByIdAndEngine(String alertId, String engineType, String engineKey) {
        Query query = Query.query(Criteria.where("_id").is(alertId)
                .and("engineType").is(engineType)
                .and("engineKey").is(engineKey));
        DriftAlertDocument doc = mongoTemplate.findOne(query, DriftAlertDocument.class);
        return doc == null ? Optional.empty() : Optional.of(toDomain(doc));
    }

    @Override
    public boolean existsOpenAlert(String engineType, String engineKey, String metricName, String fieldValue) {
        Query query = Query.query(Criteria.where("engineType").is(engineType)
                .and("engineKey").is(engineKey)
                .and("metricName").is(metricName)
                .and("fieldValue").is(fieldValue)
                .and("status").is(DriftAlertStatus.OPEN.name()));
        return mongoTemplate.exists(query, DriftAlertDocument.class);
    }

    @Override
    public List<DriftAlert> findByEngine(String engineType, String engineKey, DriftAlertStatus status, int page, int size) {
        Criteria criteria = buildCriteria(engineType, engineKey, status);
        Query query = Query.query(criteria)
                .with(Sort.by(Sort.Direction.DESC, "detectedAt"))
                .skip((long) page * size)
                .limit(size);
        return mongoTemplate.find(query, DriftAlertDocument.class).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countByEngine(String engineType, String engineKey, DriftAlertStatus status) {
        return mongoTemplate.count(Query.query(buildCriteria(engineType, engineKey, status)), DriftAlertDocument.class);
    }

    @Override
    public long countAllOpen(String engineType, String engineKey) {
        return countByEngine(engineType, engineKey, DriftAlertStatus.OPEN);
    }

    private Criteria buildCriteria(String engineType, String engineKey, DriftAlertStatus status) {
        Criteria c = Criteria.where("engineType").is(engineType).and("engineKey").is(engineKey);
        if (status != null) {
            c = c.and("status").is(status.name());
        }
        return c;
    }

    private DriftAlert toDomain(DriftAlertDocument doc) {
        return new DriftAlert(
                doc.getId(),
                doc.getEngineType(),
                doc.getEngineKey(),
                doc.getMetricName(),
                doc.getFieldValue(),
                doc.getBaselinePercent(),
                doc.getCurrentPercent(),
                doc.getDeltaPercent(),
                doc.getSampleCount(),
                DriftAlertStatus.valueOf(doc.getStatus()),
                doc.getDetectedAt(),
                doc.getAcknowledgedBy(),
                doc.getAcknowledgedAt(),
                doc.getNote()
        );
    }
}
