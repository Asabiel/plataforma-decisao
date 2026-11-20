package com.plataformadecisao.controlplane.engine.domain.model;

import static com.plataformadecisao.controlplane.engine.EngineFixtures.CREATED_AT;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.ENGINE_ID;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.ENGINE_KEY;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.UPDATED_AT;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.fullContract;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.minimalContract;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.persistedEngine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineAlreadyExistsException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException;
import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException.Violation;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DecisionEngineTest {

    private static final EngineKey KEY = new EngineKey(ENGINE_KEY);

    private static DecisionEngine build(
        String id,
        EngineKey key,
        String name,
        String description,
        EngineContract contract,
        Integer published,
        Long version,
        Instant createdAt,
        Instant updatedAt
    ) {
        return new DecisionEngine(id, key, name, description, contract, published, version, createdAt, updatedAt);
    }

    private static void assertMetadataViolation(ThrowingCallable action, String expectedField) {
        assertThatThrownBy(action)
            .isInstanceOf(InvalidEngineMetadataException.class)
            .satisfies(ex -> {
                InvalidEngineMetadataException err = (InvalidEngineMetadataException) ex;
                assertThat(err.getCode()).isEqualTo("VALIDATION_ERROR");
                assertThat(err.getField()).isEqualTo(expectedField);
            });
    }

    @Nested
    @DisplayName("Criação do agregado")
    class Creation {

        @Test
        @DisplayName("CT-01: Deve criar motor novo sem versão publicada, sem versão de controle e com datas iguais")
        void shouldCreateNewEngine() {
            DecisionEngine engine = DecisionEngine.createNew(
                "  " + ENGINE_ID + "  ", KEY, "  Elegibilidade de Crédito  ", "  Avalia crédito  ",
                fullContract(), CREATED_AT
            );

            assertThat(engine.id()).isEqualTo(ENGINE_ID);
            assertThat(engine.engineKey()).isEqualTo(KEY);
            assertThat(engine.name()).isEqualTo("Elegibilidade de Crédito");
            assertThat(engine.description()).isEqualTo("Avalia crédito");
            assertThat(engine.contract()).isEqualTo(fullContract());
            assertThat(engine.latestPublishedVersion()).isNull();
            assertThat(engine.version()).isNull();
            assertThat(engine.createdAt()).isEqualTo(CREATED_AT);
            assertThat(engine.updatedAt()).isEqualTo(CREATED_AT);
        }

        @ParameterizedTest(name = "Descrição [{0}] deve ser normalizada para nulo")
        @ValueSource(strings = {"", "   "})
        void shouldNormalizeBlankDescriptionToNull(String blank) {
            DecisionEngine engine = DecisionEngine.createNew(ENGINE_ID, KEY, "Motor", blank, minimalContract(), CREATED_AT);

            assertThat(engine.description()).isNull();
        }

        @Test
        void shouldAcceptNullDescription() {
            DecisionEngine engine = DecisionEngine.createNew(ENGINE_ID, KEY, "Motor", null, minimalContract(), CREATED_AT);

            assertThat(engine.description()).isNull();
        }

        @Test
        @DisplayName("Deve aceitar nome com exatamente 3 e 100 caracteres e descrição com 500")
        void shouldAcceptBoundaryLengths() {
            DecisionEngine min = DecisionEngine.createNew(ENGINE_ID, KEY, "abc", null, minimalContract(), CREATED_AT);
            DecisionEngine max = DecisionEngine.createNew(
                ENGINE_ID, KEY, "n".repeat(100), "d".repeat(500), minimalContract(), CREATED_AT
            );

            assertThat(min.name()).isEqualTo("abc");
            assertThat(max.name()).hasSize(100);
            assertThat(max.description()).hasSize(500);
        }

        @Test
        @DisplayName("Deve rejeitar nome nulo, com 2 ou com 101 caracteres")
        void shouldRejectInvalidNames() {
            assertMetadataViolation(
                () -> DecisionEngine.createNew(ENGINE_ID, KEY, null, null, minimalContract(), CREATED_AT), "name");
            assertMetadataViolation(
                () -> DecisionEngine.createNew(ENGINE_ID, KEY, " ab ", null, minimalContract(), CREATED_AT), "name");
            assertMetadataViolation(
                () -> DecisionEngine.createNew(ENGINE_ID, KEY, "n".repeat(101), null, minimalContract(), CREATED_AT),
                "name");
        }

        @Test
        void shouldRejectDescriptionAbove500Characters() {
            assertMetadataViolation(
                () -> DecisionEngine.createNew(ENGINE_ID, KEY, "Motor", "d".repeat(501), minimalContract(), CREATED_AT),
                "description");
        }

        @Test
        void shouldRejectMissingIdentityAndContract() {
            assertMetadataViolation(
                () -> build(null, KEY, "Motor", null, minimalContract(), null, 0L, CREATED_AT, CREATED_AT), "id");
            assertMetadataViolation(
                () -> build("   ", KEY, "Motor", null, minimalContract(), null, 0L, CREATED_AT, CREATED_AT), "id");
            assertMetadataViolation(
                () -> build(ENGINE_ID, null, "Motor", null, minimalContract(), null, 0L, CREATED_AT, CREATED_AT),
                "engineKey");
            assertMetadataViolation(
                () -> build(ENGINE_ID, KEY, "Motor", null, null, null, 0L, CREATED_AT, CREATED_AT), "contract");
        }

        @Test
        @DisplayName("Deve validar versão publicada (>= 1) e versão de controle (>= 0) nas fronteiras")
        void shouldValidateVersionBoundaries() {
            assertMetadataViolation(
                () -> build(ENGINE_ID, KEY, "Motor", null, minimalContract(), 0, 0L, CREATED_AT, CREATED_AT),
                "latestPublishedVersion");
            assertMetadataViolation(
                () -> build(ENGINE_ID, KEY, "Motor", null, minimalContract(), -1, 0L, CREATED_AT, CREATED_AT),
                "latestPublishedVersion");
            assertMetadataViolation(
                () -> build(ENGINE_ID, KEY, "Motor", null, minimalContract(), null, -1L, CREATED_AT, CREATED_AT),
                "version");

            DecisionEngine valid = build(ENGINE_ID, KEY, "Motor", null, minimalContract(), 1, 0L, CREATED_AT, CREATED_AT);

            assertThat(valid.latestPublishedVersion()).isEqualTo(1);
            assertThat(valid.version()).isZero();
        }

        @Test
        void shouldRejectMissingTimestamps() {
            assertMetadataViolation(
                () -> build(ENGINE_ID, KEY, "Motor", null, minimalContract(), null, 0L, null, CREATED_AT),
                "timestamps");
            assertMetadataViolation(
                () -> build(ENGINE_ID, KEY, "Motor", null, minimalContract(), null, 0L, CREATED_AT, null),
                "timestamps");
        }
    }

    @Nested
    @DisplayName("Atualização com controle otimista")
    class Update {

        @Test
        @DisplayName("CT-03: Deve atualizar metadados/contrato preservando identidade, versão e criação")
        void shouldUpdatePreservingIdentity() {
            DecisionEngine current = persistedEngine(0L, 2);

            DecisionEngine updated = current.update(
                " Elegibilidade PF ", " Nova descrição ", minimalContract(), 0L, UPDATED_AT
            );

            assertThat(updated.id()).isEqualTo(ENGINE_ID);
            assertThat(updated.engineKey()).isEqualTo(KEY);
            assertThat(updated.name()).isEqualTo("Elegibilidade PF");
            assertThat(updated.description()).isEqualTo("Nova descrição");
            assertThat(updated.contract()).isEqualTo(minimalContract());
            assertThat(updated.latestPublishedVersion()).isEqualTo(2);
            assertThat(updated.version()).isZero();
            assertThat(updated.createdAt()).isEqualTo(CREATED_AT);
            assertThat(updated.updatedAt()).isEqualTo(UPDATED_AT);
        }

        @Test
        void shouldRejectNullOrNegativeExpectedVersion() {
            DecisionEngine current = persistedEngine(0L, null);

            assertMetadataViolation(
                () -> current.update("Motor", null, minimalContract(), null, UPDATED_AT), "version");
            assertMetadataViolation(
                () -> current.update("Motor", null, minimalContract(), -1L, UPDATED_AT), "version");
        }

        @Test
        @DisplayName("CT-10: Deve recusar atualização com versão obsoleta")
        void shouldRejectStaleVersion() {
            DecisionEngine current = persistedEngine(1L, null);

            assertThatThrownBy(() -> current.update("Motor", null, minimalContract(), 0L, UPDATED_AT))
                .isInstanceOf(EngineConcurrencyException.class)
                .hasMessageContaining(ENGINE_KEY)
                .satisfies(ex -> assertThat(((EngineConcurrencyException) ex).getCode())
                    .isEqualTo("OPTIMISTIC_LOCK_CONFLICT"));
        }

        @Test
        void shouldRejectUpdateOfUnpersistedEngine() {
            DecisionEngine notPersisted = persistedEngine(null, null);

            assertThatThrownBy(() -> notPersisted.update("Motor", null, minimalContract(), 0L, UPDATED_AT))
                .isInstanceOf(EngineConcurrencyException.class);
        }
    }

    @Test
    @DisplayName("RN-002: Contrato com exatamente 1 entrada e 1 saída é válido para publicação")
    void shouldBeValidForPublicationWithMinimalContract() {
        DecisionEngine engine = DecisionEngine.createNew(ENGINE_ID, KEY, "Motor", null, minimalContract(), CREATED_AT);

        assertThat(engine.hasValidContractForPublication()).isTrue();
    }

    @Test
    void enginePageShouldDefendAgainstNullAndMutation() {
        List<DecisionEngine> source = new ArrayList<>(List.of(persistedEngine(0L, null)));

        EnginePage empty = new EnginePage(null, 0, 20, 0, 0);
        EnginePage page = new EnginePage(source, 1, 10, 11, 2);
        source.clear();

        assertThat(empty.items()).isEmpty();
        assertThat(page.items()).hasSize(1);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(10);
        assertThat(page.totalElements()).isEqualTo(11);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThatThrownBy(() -> page.items().add(persistedEngine(0L, null)))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void sortFieldsShouldExposePersistencePropertyNames() {
        assertThat(EngineSortField.CREATED_AT.propertyName()).isEqualTo("createdAt");
        assertThat(EngineSortField.NAME.propertyName()).isEqualTo("name");
        assertThat(EngineSortField.ENGINE_KEY.propertyName()).isEqualTo("engineKey");
        assertThat(SortDirection.values()).containsExactly(SortDirection.ASC, SortDirection.DESC);
    }

    @Test
    void domainExceptionsShouldExposeStableCodes() {
        EngineAlreadyExistsException exists = new EngineAlreadyExistsException(ENGINE_KEY);
        EngineNotFoundException notFound = new EngineNotFoundException(ENGINE_KEY);

        assertThat(exists.getCode()).isEqualTo("RN-001");
        assertThat(exists.getMessage()).contains(ENGINE_KEY).contains("RN-001");
        assertThat(notFound.getCode()).isEqualTo("ENGINE_NOT_FOUND");
        assertThat(notFound.getMessage()).contains(ENGINE_KEY);

        List<Violation> source = new ArrayList<>(List.of(new Violation("rendaMensal", "Em uso no rascunho")));
        IncompatibleContractChangeException incompatible = new IncompatibleContractChangeException(ENGINE_KEY, source);
        source.clear();
        IncompatibleContractChangeException emptyViolations = new IncompatibleContractChangeException(ENGINE_KEY, null);

        assertThat(incompatible.getCode()).isEqualTo("RN-011");
        assertThat(incompatible.getMessage()).contains(ENGINE_KEY).contains("RN-011");
        assertThat(incompatible.getViolations()).containsExactly(new Violation("rendaMensal", "Em uso no rascunho"));
        assertThat(emptyViolations.getViolations()).isEmpty();
    }
}
