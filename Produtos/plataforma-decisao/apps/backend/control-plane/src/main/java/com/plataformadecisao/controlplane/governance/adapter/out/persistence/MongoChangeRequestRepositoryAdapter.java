package com.plataformadecisao.controlplane.governance.adapter.out.persistence;

import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestStatus;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.governance.domain.port.out.ChangeRequestRepositoryPort;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoChangeRequestRepositoryAdapter implements ChangeRequestRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoChangeRequestRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public ChangeRequest save(ChangeRequest request) {
        ChangeRequestDocument doc = new ChangeRequestDocument();
        doc.setId(request.id());
        doc.setEngineType(request.engineType());
        doc.setEngineKey(request.engineKey());
        doc.setType(request.type().name());
        doc.setStatus(request.status().name());
        doc.setRequesterId(request.requesterId());
        doc.setRequesterName(request.requesterName());
        doc.setApproverId(request.approverId());
        doc.setApproverName(request.approverName());
        doc.setTargetDraftVersion(request.targetDraftVersion());
        doc.setTargetChecksumSha256(request.targetChecksumSha256());
        doc.setTargetRollbackVersion(request.targetRollbackVersion());
        doc.setPayloadSnapshot(request.payloadSnapshot());
        doc.setStaticAnalysisSummary(request.staticAnalysisSummary());
        doc.setRegressionRunId(request.regressionRunId());
        doc.setReason(request.reason());
        doc.setDecisionComment(request.decisionComment());
        doc.setResultVersionNumber(request.resultVersionNumber());
        doc.setFailureReason(request.failureReason());
        doc.setVersion(request.version());
        doc.setCreatedAt(request.createdAt());
        doc.setDecidedAt(request.decidedAt());
        return toDomain(mongoTemplate.save(doc));
    }

    @Override
    public Optional<ChangeRequest> findById(String id) {
        return Optional.ofNullable(mongoTemplate.findById(id, ChangeRequestDocument.class))
            .map(MongoChangeRequestRepositoryAdapter::toDomain);
    }

    @Override
    public List<ChangeRequest> findPage(
        ChangeRequestStatus status, String engineType, String engineKey, ChangeRequestType type, int page, int size
    ) {
        Query q = new Query(buildCriteria(status, engineType, engineKey, type))
            .with(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return mongoTemplate.find(q, ChangeRequestDocument.class).stream()
            .map(MongoChangeRequestRepositoryAdapter::toDomain)
            .toList();
    }

    @Override
    public long count(ChangeRequestStatus status, String engineType, String engineKey, ChangeRequestType type) {
        return mongoTemplate.count(new Query(buildCriteria(status, engineType, engineKey, type)), ChangeRequestDocument.class);
    }

    private static Criteria buildCriteria(
        ChangeRequestStatus status, String engineType, String engineKey, ChangeRequestType type
    ) {
        Criteria criteria = new Criteria();
        if (status != null) {
            criteria = criteria.and("status").is(status.name());
        }
        if (engineType != null && !engineType.isBlank()) {
            criteria = criteria.and("engineType").is(engineType.trim());
        }
        if (engineKey != null && !engineKey.isBlank()) {
            criteria = criteria.and("engineKey").is(engineKey.trim());
        }
        if (type != null) {
            criteria = criteria.and("type").is(type.name());
        }
        return criteria;
    }

    private static ChangeRequest toDomain(ChangeRequestDocument doc) {
        return new ChangeRequest(
            doc.getId(),
            doc.getEngineType(),
            doc.getEngineKey(),
            ChangeRequestType.valueOf(doc.getType()),
            ChangeRequestStatus.valueOf(doc.getStatus()),
            doc.getRequesterId(),
            doc.getRequesterName(),
            doc.getApproverId(),
            doc.getApproverName(),
            doc.getTargetDraftVersion(),
            doc.getTargetChecksumSha256(),
            doc.getTargetRollbackVersion(),
            doc.getPayloadSnapshot(),
            doc.getStaticAnalysisSummary(),
            doc.getRegressionRunId(),
            doc.getReason(),
            doc.getDecisionComment(),
            doc.getResultVersionNumber(),
            doc.getFailureReason(),
            doc.getVersion(),
            doc.getCreatedAt(),
            doc.getDecidedAt()
        );
    }
}
