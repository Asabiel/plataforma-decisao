package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnModelSummaryResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnPublicationDispatchResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnSnapshotResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnVersionSummaryResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.PublishKieDmnRequest;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnVersionSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieVersionsPage;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapeia contratos HTTP de publicação imutável de snapshots DMN para domínio e DTOs de resposta.
 */
@Component
public class KieDmnPublicationWebMapper {

    public PublishKieDmnCommand toCommand(
        String engineKey,
        PublishKieDmnRequest request,
        String idempotencyKey,
        String actorId,
        String correlationId
    ) {
        return new PublishKieDmnCommand(
            engineKey,
            request.expectedDraftVersion(),
            request.releaseNotes(),
            idempotencyKey,
            actorId,
            correlationId
        );
    }

    public KieDmnSnapshotResponse toSnapshotResponse(KieDmnSnapshot snapshot) {
        KieDmnModelSummaryResponse summary = new KieDmnModelSummaryResponse(
            snapshot.modelSummary().modelNamespace(),
            snapshot.modelSummary().modelName(),
            snapshot.modelSummary().decisionNames(),
            snapshot.modelSummary().inputDataNames()
        );
        KieDmnPublicationDispatchResponse dispatch = new KieDmnPublicationDispatchResponse(
            snapshot.publicationDispatch().eventId(),
            snapshot.publicationDispatch().status(),
            snapshot.publicationDispatch().attempts(),
            snapshot.publicationDispatch().lastAttemptAt(),
            snapshot.publicationDispatch().publishedToKafkaAt(),
            snapshot.publicationDispatch().lastError()
        );
        return new KieDmnSnapshotResponse(
            snapshot.id(),
            snapshot.engineKey().value(),
            snapshot.versionNumber(),
            snapshot.dmnXml(),
            summary,
            snapshot.xmlSizeBytes(),
            snapshot.checksumSha256(),
            snapshot.releaseNotes(),
            snapshot.publishedBy(),
            snapshot.publishedAt(),
            dispatch,
            snapshot.rollbackOfVersion(),
            snapshot.rollbackReason(),
            snapshot.staticAnalysisSummary(),
            snapshot.approvedBy(),
            snapshot.auditPolicy(),
            snapshot.promotedFromExperimentId()
        );
    }

    public PagedResponse<KieDmnVersionSummaryResponse> toVersionsPage(PublishedKieVersionsPage page) {
        List<KieDmnVersionSummaryResponse> items = page.items().stream()
            .map(KieDmnPublicationWebMapper::toSummaryResponse)
            .toList();
        return new PagedResponse<>(
            items,
            page.page(),
            page.size(),
            page.totalElements(),
            page.totalPages()
        );
    }

    private static KieDmnVersionSummaryResponse toSummaryResponse(KieDmnVersionSummary summary) {
        return new KieDmnVersionSummaryResponse(
            summary.snapshotId(),
            summary.engineKey(),
            summary.versionNumber(),
            summary.modelNamespace(),
            summary.modelName(),
            summary.decisionCount(),
            summary.xmlSizeBytes(),
            summary.checksumSha256(),
            summary.releaseNotes(),
            summary.publishedBy(),
            summary.publishedAt(),
            summary.dispatchStatus(),
            summary.publishedToKafkaAt(),
            summary.rollbackOfVersion(),
            summary.rollbackReason(),
            summary.staticAnalysisSummary(),
            summary.approvedBy()
        );
    }
}
