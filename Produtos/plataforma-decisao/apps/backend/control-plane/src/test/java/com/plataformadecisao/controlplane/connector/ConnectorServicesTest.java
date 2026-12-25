package com.plataformadecisao.controlplane.connector;

import com.plataformadecisao.controlplane.connector.application.service.ConnectorBindingService;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorConnectivityTestService;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorManagementService;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorOutboxRelay;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions;
import com.plataformadecisao.controlplane.connector.domain.model.ConnectorDispatchStatus;
import com.plataformadecisao.controlplane.connector.domain.model.ConnectorTestResult;
import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorProbePort;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorRepositoryPort;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorUpdatedPublisherPort;
import com.plataformadecisao.core.enrichment.ConnectorAuthType;
import com.plataformadecisao.core.enrichment.ConnectorBinding;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.ConnectorHttpMethod;
import com.plataformadecisao.core.enrichment.FallbackPolicy;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConnectorServicesTest {

    private static final Instant NOW = Instant.parse("2026-12-25T15:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static ConnectorDefinition sampleDef(String key, String baseUrl) {
        return new ConnectorDefinition(
                key, "Bureau Score", baseUrl, "/v1/score",
                ConnectorHttpMethod.POST, ConnectorAuthType.BEARER_ENV, "BUREAU_TOKEN",
                500, 60, FallbackPolicy.FAIL_OPEN_DEFAULT,
                Map.of("score", 500), Map.of("cpf", "cpf"), Map.of("score", "score"), 1L
        );
    }

    @Test
    void managementServiceHandlesCrudSsrfConcurrencyAndInUse() {
        ConnectorRepositoryPort repo = mock(ConnectorRepositoryPort.class);
        ConnectorManagementService service = new ConnectorManagementService(
                repo, Set.of("api.vendor.com"), false, CLOCK);

        ConnectorDefinition def = sampleDef("bureau-score", "https://api.vendor.com");
        when(repo.existsByKey("bureau-score")).thenReturn(false);
        when(repo.save(any())).thenAnswer(inv -> {
            ManagedConnector arg = inv.getArgument(0);
            if (arg.version() == null) {
                return new ManagedConnector(
                        arg.id(), arg.definition(), arg.dispatchStatus(), arg.dispatchAttempts(),
                        arg.claimUntil(), arg.claimOwner(), 0L, arg.createdAt(), arg.updatedAt());
            }
            return arg;
        });

        ManagedConnector created = service.create(def);
        assertThat(created.definition().connectorKey()).isEqualTo("bureau-score");
        assertThat(created.definition().configVersion()).isEqualTo(1L);
        assertThat(created.dispatchStatus()).isEqualTo(ConnectorDispatchStatus.PENDING);

        // SSRF blocked
        assertThatThrownBy(() -> service.create(sampleDef("evil-conn", "https://evil.internal")))
                .isInstanceOf(ConnectorExceptions.SsrfPolicyViolationException.class);

        // Duplicate blocked
        when(repo.existsByKey("bureau-score")).thenReturn(true);
        assertThatThrownBy(() -> service.create(def))
                .isInstanceOf(ConnectorExceptions.ConnectorAlreadyExistsException.class);

        // Update bumps configVersion and checks optimistic lock, path match, missing, and SSRF
        when(repo.findByKey("bureau-score")).thenReturn(Optional.of(created));
        ManagedConnector updated = service.update("bureau-score", def, 0L);
        assertThat(updated.definition().configVersion()).isEqualTo(2L);
        assertThatThrownBy(() -> service.update("bureau-score", def, 9L))
                .isInstanceOf(ConnectorExceptions.ConnectorConcurrencyException.class);
        assertThatThrownBy(() -> service.update("bureau-score", sampleDef("other-key", "https://api.vendor.com"), 0L))
                .isInstanceOf(ConnectorExceptions.InvalidConnectorException.class);
        assertThatThrownBy(() -> service.update("bureau-score", sampleDef("bureau-score", "https://evil.internal"), 0L))
                .isInstanceOf(ConnectorExceptions.SsrfPolicyViolationException.class);
        when(repo.findByKey("nope")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update("nope", sampleDef("nope", "https://api.vendor.com"), 0L))
                .isInstanceOf(ConnectorExceptions.ConnectorNotFoundException.class);

        assertThat(new ConnectorExceptions.ConnectorNotFoundException("m").getCode()).isEqualTo("CONNECTOR_NOT_FOUND");
        assertThat(new ConnectorExceptions.ConnectorAlreadyExistsException("m").getCode()).isEqualTo("CONNECTOR_ALREADY_EXISTS");
        assertThat(new ConnectorExceptions.ConnectorConcurrencyException("m").getCode()).isEqualTo("OPTIMISTIC_LOCK_CONFLICT");
        assertThat(new ConnectorExceptions.ConnectorInUseException("m").getCode()).isEqualTo("CONNECTOR_IN_USE");
        assertThat(new ConnectorExceptions.SsrfPolicyViolationException("m").getCode()).isEqualTo("SSRF_POLICY_VIOLATION");
        assertThat(new ConnectorExceptions.InvalidConnectorException("m").getCode()).isEqualTo("INVALID_CONNECTOR");
        assertThat(new ConnectorExceptions.InvalidBindingException("m").getCode()).isEqualTo("INVALID_BINDING");

        // Get & list & count
        assertThat(service.get("bureau-score")).isEqualTo(created);
        when(repo.findByKey("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get("missing")).isInstanceOf(ConnectorExceptions.ConnectorNotFoundException.class);
        when(repo.findAll("bur", 0, 10)).thenReturn(List.of(created));
        when(repo.count("bur")).thenReturn(1L);
        assertThat(service.list("bur", 0, 10)).containsExactly(created);
        assertThat(service.count("bur")).isEqualTo(1L);

        // Delete blocked when in use
        when(repo.isConnectorInUse("bureau-score")).thenReturn(true);
        assertThatThrownBy(() -> service.delete("bureau-score"))
                .isInstanceOf(ConnectorExceptions.ConnectorInUseException.class);
        when(repo.isConnectorInUse("bureau-score")).thenReturn(false);
        service.delete("bureau-score");
        verify(repo).deleteByKey("bureau-score");
        when(repo.existsByKey("ghost")).thenReturn(false);
        assertThatThrownBy(() -> service.delete("ghost"))
                .isInstanceOf(ConnectorExceptions.ConnectorNotFoundException.class);
    }

    @Test
    void bindingServiceValidatesEngineExistenceConnectorAndRn003InputFields() {
        ConnectorRepositoryPort repo = mock(ConnectorRepositoryPort.class);
        ConnectorBindingService service = new ConnectorBindingService(repo);

        when(repo.engineExists("NATIVE", "missing")).thenReturn(false);
        assertThatThrownBy(() -> service.getBindings("NATIVE", "missing"))
                .isInstanceOf(ConnectorExceptions.InvalidBindingException.class);
        assertThatThrownBy(() -> service.replaceBindings("NATIVE", "missing", List.of()))
                .isInstanceOf(ConnectorExceptions.InvalidBindingException.class);

        when(repo.engineExists("NATIVE", "motor-a")).thenReturn(true);
        when(repo.findNativeInputFieldNames("motor-a")).thenReturn(Set.of("score", "renda"));
        when(repo.existsByKey("bureau-a")).thenReturn(true);
        when(repo.existsByKey("bureau-b")).thenReturn(true);

        List<ConnectorBinding> bindings = List.of(
                new ConnectorBinding("bureau-b", 2, true, Map.of("ext", "renda")),
                new ConnectorBinding("bureau-a", 1, true, Map.of("extScore", "score"))
        );
        List<ConnectorBinding> saved = service.replaceBindings("NATIVE", "motor-a", bindings);
        assertThat(saved.get(0).connectorKey()).isEqualTo("bureau-a");
        assertThat(saved.get(1).connectorKey()).isEqualTo("bureau-b");
        verify(repo).saveEngineBindings("NATIVE", "motor-a", saved);

        // Unknown target field violates RN-003
        assertThatThrownBy(() -> service.replaceBindings("NATIVE", "motor-a", List.of(
                new ConnectorBinding("bureau-a", 0, true, Map.of("ext", "campoInexistente")))))
                .isInstanceOf(ConnectorExceptions.InvalidBindingException.class)
                .hasMessageContaining("RN-003");

        // Empty mapping rejected
        assertThatThrownBy(() -> service.replaceBindings("NATIVE", "motor-a", List.of(
                new ConnectorBinding("bureau-a", 0, true, Map.of()))))
                .isInstanceOf(ConnectorExceptions.InvalidBindingException.class);

        // Missing connector rejected
        when(repo.existsByKey("unknown-conn")).thenReturn(false);
        assertThatThrownBy(() -> service.replaceBindings("NATIVE", "motor-a", List.of(
                new ConnectorBinding("unknown-conn", 0, true, Map.of("a", "score")))))
                .isInstanceOf(ConnectorExceptions.InvalidBindingException.class);

        when(repo.getEngineBindings("NATIVE", "motor-a")).thenReturn(saved);
        assertThat(service.getBindings("NATIVE", "motor-a")).isEqualTo(saved);
    }

    @Test
    void connectivityTestAndOutboxRelayWorkCorrectly() {
        ConnectorRepositoryPort repo = mock(ConnectorRepositoryPort.class);
        ConnectorProbePort probe = mock(ConnectorProbePort.class);
        ConnectorConnectivityTestService testService = new ConnectorConnectivityTestService(
                repo, probe, Set.of("api.vendor.com"), false);

        ManagedConnector c1 = new ManagedConnector("1", sampleDef("bureau-a", "https://api.vendor.com"),
                ConnectorDispatchStatus.PENDING, 0, null, null, 0L, NOW, NOW);
        when(repo.findByKey("bureau-a")).thenReturn(Optional.of(c1));
        when(probe.executeProbe(eq(c1.definition()), eq(Map.of("cpf", "123"))))
                .thenReturn(new ConnectorTestResult("OK", 12L, 200, Map.of("score", 780), null));

        ConnectorTestResult result = testService.testConnector("bureau-a", Map.of("cpf", "123"));
        assertThat(result.status()).isEqualTo("OK");
        assertThat(result.mappedOutput()).containsEntry("score", 780);

        when(repo.findByKey("missing-probe")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> testService.testConnector("missing-probe", null))
                .isInstanceOf(ConnectorExceptions.ConnectorNotFoundException.class);

        ManagedConnector evil = new ManagedConnector("e", sampleDef("evil-probe", "https://evil.internal"),
                ConnectorDispatchStatus.PENDING, 0, null, null, 0L, NOW, NOW);
        when(repo.findByKey("evil-probe")).thenReturn(Optional.of(evil));
        assertThatThrownBy(() -> testService.testConnector("evil-probe", null))
                .isInstanceOf(ConnectorExceptions.SsrfPolicyViolationException.class);

        // Outbox relay
        ConnectorUpdatedPublisherPort publisher = mock(ConnectorUpdatedPublisherPort.class);
        ManagedConnector c2 = new ManagedConnector("2", sampleDef("bureau-b", "https://api.vendor.com"),
                ConnectorDispatchStatus.PENDING, 0, null, null, 0L, NOW, NOW);
        when(repo.claimPendingDispatches(eq("cp"), eq(NOW), eq(NOW.plus(Duration.ofSeconds(30))), eq(20), eq(5)))
                .thenReturn(List.of(c1, c2));
        doThrow(new RuntimeException("kafka down")).when(publisher).publish(c2, false);

        ConnectorOutboxRelay relay = new ConnectorOutboxRelay(repo, publisher, CLOCK, "cp", Duration.ofSeconds(30), 5, 20);
        assertThat(relay.relayPending()).isEqualTo(1);
        verify(repo).markPublished("bureau-a", NOW);
        verify(repo).markFailed("bureau-b", NOW);
    }
}
