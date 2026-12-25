package com.plataformadecisao.controlplane.governance.application.service;

import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestInvalidStateException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestNotFoundException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestStaleException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.GovernanceForbiddenException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.SelfApprovalForbiddenException;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestStatus;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.governance.domain.model.PlatformRole;
import com.plataformadecisao.controlplane.governance.domain.port.out.ChangeRequestExecutorPort;
import com.plataformadecisao.controlplane.governance.domain.port.out.ChangeRequestRepositoryPort;
import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Orquestra o fluxo de aprovação 4-olhos (Maker-Checker) (US-021, RN-022).
 */
public class ChangeRequestManagementService {

    private final ChangeRequestRepositoryPort repository;
    private final ChangeRequestExecutorPort executor;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public ChangeRequestManagementService(
        ChangeRequestRepositoryPort repository,
        ChangeRequestExecutorPort executor,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.repository = Objects.requireNonNull(repository);
        this.executor = Objects.requireNonNull(executor);
        this.clock = Objects.requireNonNull(clock);
        this.idGenerator = Objects.requireNonNull(idGenerator);
    }

    public ChangeRequest createPending(
        String engineType,
        String engineKey,
        ChangeRequestType type,
        ActorPrincipal requester,
        Long targetDraftVersion,
        String targetChecksumSha256,
        Integer targetRollbackVersion,
        Map<String, Object> payloadSnapshot,
        StaticAnalysisSummary staticAnalysisSummary,
        String regressionRunId,
        String reason
    ) {
        ChangeRequest cr = new ChangeRequest(
            idGenerator.get(),
            engineType,
            engineKey,
            type,
            ChangeRequestStatus.PENDING_APPROVAL,
            requester.actorId(),
            requester.displayName(),
            null,
            null,
            targetDraftVersion,
            targetChecksumSha256,
            targetRollbackVersion,
            payloadSnapshot,
            staticAnalysisSummary,
            regressionRunId,
            reason,
            null,
            null,
            null,
            null,
            Instant.now(clock),
            null
        );
        return repository.save(cr);
    }

    public ChangeRequest approve(String id, ActorPrincipal approver, String comment, String correlationId) {
        if (!approver.hasRole(PlatformRole.APPROVER)) {
            throw new GovernanceForbiddenException("Papel APPROVER ou ADMIN é obrigatório para aprovar mudanças.");
        }
        ChangeRequest cr = getById(id);
        if (!cr.isPending()) {
            throw new ChangeRequestInvalidStateException(cr.id(), cr.status().name());
        }
        if (cr.requesterId().equalsIgnoreCase(approver.actorId())) {
            throw new SelfApprovalForbiddenException(approver.actorId());
        }
        if (!executor.isStillFresh(cr)) {
            throw new ChangeRequestStaleException(cr.id());
        }

        Instant now = Instant.now(clock);
        try {
            Integer resultVersion = executor.executeApproved(cr, approver, correlationId);
            return repository.save(cr.markExecuted(approver, comment, resultVersion, now));
        } catch (RuntimeException ex) {
            repository.save(cr.markFailed(approver, comment, ex.getMessage(), now));
            throw ex;
        }
    }

    public ChangeRequest reject(String id, ActorPrincipal approver, String reason) {
        if (!approver.hasRole(PlatformRole.APPROVER)) {
            throw new GovernanceForbiddenException("Papel APPROVER ou ADMIN é obrigatório para rejeitar mudanças.");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Justificativa de rejeição é obrigatória.");
        }
        ChangeRequest cr = getById(id);
        if (!cr.isPending()) {
            throw new ChangeRequestInvalidStateException(cr.id(), cr.status().name());
        }
        return repository.save(cr.markRejected(approver, reason.trim(), Instant.now(clock)));
    }

    public ChangeRequest cancel(String id, ActorPrincipal actor) {
        ChangeRequest cr = getById(id);
        if (!cr.isPending()) {
            throw new ChangeRequestInvalidStateException(cr.id(), cr.status().name());
        }
        if (!cr.requesterId().equalsIgnoreCase(actor.actorId()) && !actor.hasRole(PlatformRole.ADMIN)) {
            throw new GovernanceForbiddenException("Apenas o solicitante ou ADMIN pode cancelar a solicitação.");
        }
        return repository.save(cr.markCancelled(Instant.now(clock)));
    }

    public ChangeRequest getById(String id) {
        return repository.findById(id)
            .orElseThrow(() -> new ChangeRequestNotFoundException(id));
    }

    public List<ChangeRequest> listPage(
        ChangeRequestStatus status,
        String engineType,
        String engineKey,
        ChangeRequestType type,
        int page,
        int size
    ) {
        return repository.findPage(status, engineType, engineKey, type, Math.max(0, page), Math.min(100, Math.max(1, size)));
    }

    public long count(
        ChangeRequestStatus status,
        String engineType,
        String engineKey,
        ChangeRequestType type
    ) {
        return repository.count(status, engineType, engineKey, type);
    }
}
