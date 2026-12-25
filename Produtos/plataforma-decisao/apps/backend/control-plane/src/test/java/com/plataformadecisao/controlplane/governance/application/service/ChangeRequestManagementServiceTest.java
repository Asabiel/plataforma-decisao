package com.plataformadecisao.controlplane.governance.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChangeRequestManagementServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private static final ActorPrincipal AUTHOR = new ActorPrincipal("alice", "Alice", Set.of(PlatformRole.AUTHOR));
    private static final ActorPrincipal APPROVER = new ActorPrincipal("bob", "Bob", Set.of(PlatformRole.APPROVER));
    private static final ActorPrincipal ADMIN = new ActorPrincipal("carol", "Carol", Set.of(PlatformRole.ADMIN));
    private static final ActorPrincipal ALICE_APPROVER = new ActorPrincipal("alice", "Alice", Set.of(PlatformRole.AUTHOR, PlatformRole.APPROVER));

    private ChangeRequestRepositoryPort repository;
    private ChangeRequestExecutorPort executor;
    private ChangeRequestManagementService service;

    @BeforeEach
    void setUp() {
        repository = mock(ChangeRequestRepositoryPort.class);
        executor = mock(ChangeRequestExecutorPort.class);
        service = new ChangeRequestManagementService(repository, executor, Clock.fixed(NOW, ZoneOffset.UTC), () -> "cr-1");
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private ChangeRequest pending() {
        return service.createPending("NATIVE", "credito-pf", ChangeRequestType.PUBLISH_NATIVE,
            AUTHOR, 3L, "sha", null, Map.of("releaseNotes", "v3"), null, "run-1", "Promoção");
    }

    @Test
    @DisplayName("Deve aprovar e executar mudança quando aprovador é distinto do solicitante")
    void deveAprovarEExecutar() {
        ChangeRequest cr = pending();
        when(repository.findById("cr-1")).thenReturn(Optional.of(cr));
        when(executor.isStillFresh(cr)).thenReturn(true);
        when(executor.executeApproved(cr, APPROVER, "corr-1")).thenReturn(4);

        ChangeRequest executed = service.approve("cr-1", APPROVER, "Aprovado", "corr-1");

        assertThat(executed.status()).isEqualTo(ChangeRequestStatus.EXECUTED);
        assertThat(executed.resultVersionNumber()).isEqualTo(4);
        assertThat(executed.approverId()).isEqualTo("bob");
    }

    @Test
    @DisplayName("Deve proibir autoaprovação mesmo com papel APPROVER/ADMIN (RN-022)")
    void deveProibirAutoaprovacao() {
        ChangeRequest cr = pending();
        when(repository.findById("cr-1")).thenReturn(Optional.of(cr));

        assertThatThrownBy(() -> service.approve("cr-1", ALICE_APPROVER, "self", "corr-1"))
            .isInstanceOf(SelfApprovalForbiddenException.class);
    }

    @Test
    @DisplayName("Deve exigir papel APPROVER, estado PENDING e frescor (stale check)")
    void deveValidarRegrasDeAprovacao() {
        ChangeRequest cr = pending();
        when(repository.findById("cr-1")).thenReturn(Optional.of(cr));

        assertThatThrownBy(() -> service.approve("cr-1", AUTHOR, "ok", "corr-1"))
            .isInstanceOf(GovernanceForbiddenException.class);

        when(executor.isStillFresh(cr)).thenReturn(false);
        assertThatThrownBy(() -> service.approve("cr-1", APPROVER, "ok", "corr-1"))
            .isInstanceOf(ChangeRequestStaleException.class);

        ChangeRequest rejected = service.reject("cr-1", ADMIN, "Faltam evidências");
        assertThat(rejected.status()).isEqualTo(ChangeRequestStatus.REJECTED);

        when(repository.findById("cr-1")).thenReturn(Optional.of(rejected));
        assertThatThrownBy(() -> service.approve("cr-1", APPROVER, "ok", "corr-1"))
            .isInstanceOf(ChangeRequestInvalidStateException.class);
    }

    @Test
    @DisplayName("Deve marcar FAILED se executor falhar e permitir cancelamento por solicitante ou ADMIN")
    void deveTratarFalhaECancelamento() {
        ChangeRequest cr = pending();
        when(repository.findById("cr-1")).thenReturn(Optional.of(cr));
        when(executor.isStillFresh(cr)).thenReturn(true);
        when(executor.executeApproved(cr, APPROVER, "corr-1")).thenThrow(new IllegalStateException("Kafka indisponível"));

        assertThatThrownBy(() -> service.approve("cr-1", APPROVER, "ok", "corr-1"))
            .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> service.cancel("cr-1", APPROVER))
            .isInstanceOf(GovernanceForbiddenException.class);

        ChangeRequest cancelled = service.cancel("cr-1", AUTHOR);
        assertThat(cancelled.status()).isEqualTo(ChangeRequestStatus.CANCELLED);

        when(repository.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getById("missing"))
            .isInstanceOf(ChangeRequestNotFoundException.class);

        assertThatThrownBy(() -> service.reject("cr-1", APPROVER, "  "))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
