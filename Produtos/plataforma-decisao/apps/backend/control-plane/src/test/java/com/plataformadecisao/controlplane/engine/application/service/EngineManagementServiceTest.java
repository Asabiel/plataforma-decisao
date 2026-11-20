package com.plataformadecisao.controlplane.engine.application.service;

import static com.plataformadecisao.controlplane.engine.EngineFixtures.CREATED_AT;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.ENGINE_ID;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.ENGINE_KEY;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.UPDATED_AT;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.fullContract;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.minimalContract;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.persistedEngine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineAlreadyExistsException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException;
import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException.Violation;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePage;
import com.plataformadecisao.controlplane.engine.domain.port.in.CreateEngineUseCase.CreateEngineCommand;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase.ListEnginesQuery;
import com.plataformadecisao.controlplane.engine.domain.port.in.UpdateEngineUseCase.UpdateEngineCommand;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineContractCompatibilityPort;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class EngineManagementServiceTest {

    private static final EngineKey KEY = new EngineKey(ENGINE_KEY);

    private EngineRepositoryPort repository;
    private EngineContractCompatibilityPort contractCompatibilityPort;
    private EngineManagementService service;

    @BeforeEach
    void setUp() {
        repository = mock(EngineRepositoryPort.class);
        contractCompatibilityPort = mock(EngineContractCompatibilityPort.class);
        service = new EngineManagementService(
            repository,
            contractCompatibilityPort,
            Clock.fixed(CREATED_AT, ZoneOffset.UTC),
            () -> ENGINE_ID
        );
    }

    private static void assertMetadataViolation(Throwable thrown, String field) {
        assertThat(thrown).isInstanceOf(InvalidEngineMetadataException.class);
        assertThat(((InvalidEngineMetadataException) thrown).getField()).isEqualTo(field);
    }

    @Test
    void shouldRequireAllCollaborators() {
        Clock clock = Clock.systemUTC();
        Supplier<String> ids = () -> ENGINE_ID;

        assertThatThrownBy(() -> new EngineManagementService(null, contractCompatibilityPort, clock, ids))
            .isInstanceOf(NullPointerException.class).hasMessageContaining("repositoryPort");
        assertThatThrownBy(() -> new EngineManagementService(repository, null, clock, ids))
            .isInstanceOf(NullPointerException.class).hasMessageContaining("contractCompatibilityPort");
        assertThatThrownBy(() -> new EngineManagementService(repository, contractCompatibilityPort, null, ids))
            .isInstanceOf(NullPointerException.class).hasMessageContaining("clock");
        assertThatThrownBy(() -> new EngineManagementService(repository, contractCompatibilityPort, clock, null))
            .isInstanceOf(NullPointerException.class).hasMessageContaining("idGenerator");
    }

    @Nested
    @DisplayName("Criar motor")
    class Create {

        @Test
        @DisplayName("CT-01: Deve criar motor com id gerado, relógio injetado e sem versão publicada")
        void shouldCreateEngine() {
            when(repository.existsByEngineKey(KEY)).thenReturn(false);
            DecisionEngine stored = persistedEngine(0L, null);
            when(repository.save(any())).thenReturn(stored);

            DecisionEngine result = service.create(
                new CreateEngineCommand(KEY, "Elegibilidade de Crédito", "Desc", fullContract())
            );

            ArgumentCaptor<DecisionEngine> captor = ArgumentCaptor.forClass(DecisionEngine.class);
            verify(repository).save(captor.capture());
            DecisionEngine saved = captor.getValue();
            assertThat(saved.id()).isEqualTo(ENGINE_ID);
            assertThat(saved.engineKey()).isEqualTo(KEY);
            assertThat(saved.name()).isEqualTo("Elegibilidade de Crédito");
            assertThat(saved.description()).isEqualTo("Desc");
            assertThat(saved.contract()).isEqualTo(fullContract());
            assertThat(saved.latestPublishedVersion()).isNull();
            assertThat(saved.version()).isNull();
            assertThat(saved.createdAt()).isEqualTo(CREATED_AT);
            assertThat(saved.updatedAt()).isEqualTo(CREATED_AT);
            assertThat(result).isSameAs(stored);
        }

        @Test
        @DisplayName("CT-06: Deve recusar engineKey duplicado sem persistir")
        void shouldRejectDuplicateKey() {
            when(repository.existsByEngineKey(KEY)).thenReturn(true);
            CreateEngineCommand command = new CreateEngineCommand(KEY, "Motor", null, minimalContract());

            assertThatThrownBy(() -> service.create(command))
                .isInstanceOf(EngineAlreadyExistsException.class)
                .satisfies(ex -> assertThat(((EngineAlreadyExistsException) ex).getCode()).isEqualTo("RN-001"));
            verify(repository, never()).save(any());
        }

        @Test
        void shouldRejectNullCommand() {
            Throwable thrown = org.assertj.core.api.Assertions.catchThrowable(() -> service.create(null));

            assertMetadataViolation(thrown, "command");
        }
    }

    @Nested
    @DisplayName("Listar motores")
    class ListEngines {

        @Test
        @DisplayName("CT-02: Deve delegar a consulta paginada ao repositório")
        void shouldDelegateListing() {
            ListEnginesQuery query = new ListEnginesQuery(0, 20, null, null, "cred");
            EnginePage expected = new EnginePage(List.of(persistedEngine(0L, 2)), 0, 20, 1, 1);
            when(repository.findAll(query)).thenReturn(expected);

            assertThat(service.list(query)).isSameAs(expected);
        }

        @Test
        void shouldRejectNullQuery() {
            assertMetadataViolation(org.assertj.core.api.Assertions.catchThrowable(() -> service.list(null)), "query");
        }
    }

    @Nested
    @DisplayName("Consultar motor")
    class Get {

        @Test
        void shouldReturnExistingEngine() {
            DecisionEngine engine = persistedEngine(0L, null);
            when(repository.findByEngineKey(KEY)).thenReturn(Optional.of(engine));

            assertThat(service.getByKey(KEY)).isSameAs(engine);
        }

        @Test
        @DisplayName("CT-09: Deve lançar ENGINE_NOT_FOUND para engineKey inexistente")
        void shouldFailWhenMissing() {
            when(repository.findByEngineKey(KEY)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getByKey(KEY))
                .isInstanceOf(EngineNotFoundException.class)
                .hasMessageContaining(ENGINE_KEY);
        }

        @Test
        void shouldRejectNullKey() {
            assertMetadataViolation(
                org.assertj.core.api.Assertions.catchThrowable(() -> service.getByKey(null)), "engineKey");
        }
    }

    @Nested
    @DisplayName("Atualizar motor")
    class UpdateEngine {

        @Test
        @DisplayName("CT-03: Deve atualizar motor usando o relógio injetado e preservando identidade")
        void shouldUpdateEngine() {
            EngineManagementService laterService = new EngineManagementService(
                repository, contractCompatibilityPort, Clock.fixed(UPDATED_AT, ZoneOffset.UTC), () -> "nao-usado"
            );
            DecisionEngine current = persistedEngine(0L, null);
            when(repository.findByEngineKey(KEY)).thenReturn(Optional.of(current));
            DecisionEngine stored = persistedEngine(1L, null);
            when(repository.save(any())).thenReturn(stored);

            DecisionEngine result = laterService.update(
                new UpdateEngineCommand(KEY, "Elegibilidade PF", "Nova", minimalContract(), 0L)
            );

            verify(contractCompatibilityPort).ensureCompatibleWithActiveDraft(KEY, current.contract(), minimalContract());
            ArgumentCaptor<DecisionEngine> captor = ArgumentCaptor.forClass(DecisionEngine.class);
            verify(repository).save(captor.capture());
            DecisionEngine saved = captor.getValue();
            assertThat(saved.id()).isEqualTo(ENGINE_ID);
            assertThat(saved.engineKey()).isEqualTo(KEY);
            assertThat(saved.name()).isEqualTo("Elegibilidade PF");
            assertThat(saved.description()).isEqualTo("Nova");
            assertThat(saved.contract()).isEqualTo(minimalContract());
            assertThat(saved.version()).isZero();
            assertThat(saved.createdAt()).isEqualTo(CREATED_AT);
            assertThat(saved.updatedAt()).isEqualTo(UPDATED_AT);
            assertThat(result).isSameAs(stored);
        }

        @Test
        @DisplayName("CT-13: Deve recusar alteração incompatível de contrato quando houver rascunho ativo (RN-011)")
        void shouldRejectIncompatibleContractChange() {
            DecisionEngine current = persistedEngine(0L, null);
            when(repository.findByEngineKey(KEY)).thenReturn(Optional.of(current));
            doThrow(new IncompatibleContractChangeException(
                ENGINE_KEY,
                List.of(new Violation("rendaMensal", "Campo em uso no rascunho ativo."))
            )).when(contractCompatibilityPort)
                .ensureCompatibleWithActiveDraft(KEY, current.contract(), minimalContract());
            UpdateEngineCommand command = new UpdateEngineCommand(KEY, "Motor", null, minimalContract(), 0L);

            assertThatThrownBy(() -> service.update(command))
                .isInstanceOf(IncompatibleContractChangeException.class)
                .satisfies(ex -> {
                    IncompatibleContractChangeException err = (IncompatibleContractChangeException) ex;
                    assertThat(err.getCode()).isEqualTo("RN-011");
                    assertThat(err.getViolations()).hasSize(1);
                });
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("CT-10: Deve recusar versão obsoleta sem persistir")
        void shouldRejectStaleVersion() {
            when(repository.findByEngineKey(KEY)).thenReturn(Optional.of(persistedEngine(1L, null)));
            UpdateEngineCommand command = new UpdateEngineCommand(KEY, "Motor", null, minimalContract(), 0L);

            assertThatThrownBy(() -> service.update(command)).isInstanceOf(EngineConcurrencyException.class);
            verifyNoInteractions(contractCompatibilityPort);
            verify(repository, never()).save(any());
        }

        @Test
        void shouldFailWhenEngineMissing() {
            when(repository.findByEngineKey(KEY)).thenReturn(Optional.empty());
            UpdateEngineCommand command = new UpdateEngineCommand(KEY, "Motor", null, minimalContract(), 0L);

            assertThatThrownBy(() -> service.update(command)).isInstanceOf(EngineNotFoundException.class);
            verify(repository, never()).save(any());
        }

        @Test
        void shouldRejectNullCommand() {
            assertMetadataViolation(
                org.assertj.core.api.Assertions.catchThrowable(() -> service.update(null)), "command");
        }
    }
}
