package com.plataformadecisao.controlplane.regression.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.DuplicateScenarioNameException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.ScenarioConcurrencyException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.ScenarioNotFoundException;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestScenarioRepositoryPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TestScenarioManagementServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito-pf");
    private static final EngineContract CONTRACT = new EngineContract(
        List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "Score")),
        List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "Decisão"))
    );

    private TestScenarioRepositoryPort scenarioRepository;
    private EngineRepositoryPort engineRepository;
    private KieEngineRepositoryPort kieEngineRepository;
    private TestScenarioManagementService service;

    @BeforeEach
    void setUp() {
        scenarioRepository = mock(TestScenarioRepositoryPort.class);
        engineRepository = mock(EngineRepositoryPort.class);
        kieEngineRepository = mock(KieEngineRepositoryPort.class);
        service = new TestScenarioManagementService(
            scenarioRepository, engineRepository, kieEngineRepository,
            Clock.fixed(NOW, ZoneOffset.UTC), () -> "sc-1"
        );
        when(scenarioRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private DecisionEngine nativeEngine() {
        return new DecisionEngine("e1", KEY, "Crédito", "Desc", CONTRACT, null, 0L, NOW, NOW);
    }

    private KieEngine kieEngine() {
        return new KieEngine("k1", KEY, EngineType.APACHE_KIE_DMN, "DMN", "Desc", "https://pd.local/ns", "m", null, 0L, NOW, NOW);
    }

    @Test
    @DisplayName("Deve criar, atualizar com controle otimista e excluir cenário nativo")
    void deveCrudNativo() {
        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(nativeEngine()));
        when(scenarioRepository.existsByName("NATIVE", "credito-pf", "Aprovado alto")).thenReturn(false);

        TestScenario created = service.create(
            "NATIVE", "credito-pf", "  Aprovado alto  ", "Desc",
            Map.of("score", 800), Map.of("decisao", "APROVADO"), true, true, "MANUAL", "ana"
        );
        assertThat(created.id()).isEqualTo("sc-1");
        assertThat(created.name()).isEqualTo("Aprovado alto");

        TestScenario persisted = new TestScenario(
            "sc-1", "NATIVE", "credito-pf", "Aprovado alto", "Desc",
            Map.of("score", 800), Map.of("decisao", "APROVADO"), true, true, "MANUAL", 2L, "ana", NOW, NOW
        );
        when(scenarioRepository.findById("NATIVE", "credito-pf", "sc-1")).thenReturn(Optional.of(persisted));

        assertThatThrownBy(() -> service.update("NATIVE", "credito-pf", "sc-1", "Novo", null,
            Map.of("score", 750), Map.of("decisao", "APROVADO"), true, true, 1L))
            .isInstanceOf(ScenarioConcurrencyException.class);

        TestScenario updated = service.update("NATIVE", "credito-pf", "sc-1", "Novo", "nova desc",
            Map.of("score", 750), Map.of("decisao", "APROVADO"), true, false, 2L);
        assertThat(updated.name()).isEqualTo("Novo");
        assertThat(updated.description()).isEqualTo("nova desc");
        assertThat(updated.enabled()).isFalse();

        // Update mantendo o mesmo nome e descrição em branco -> null
        TestScenario sameName = service.update("NATIVE", "credito-pf", "sc-1", "Aprovado alto", "   ",
            Map.of("score", 750), Map.of("decisao", "APROVADO"), true, true, 2L);
        assertThat(sameName.description()).isNull();

        // Descrição longa (> 500) é truncada para 500 caracteres
        String longDesc = "x".repeat(520);
        TestScenario truncated = service.update("NATIVE", "credito-pf", "sc-1", "Aprovado alto", longDesc,
            Map.of("score", 750), Map.of("decisao", "APROVADO"), true, true, 2L);
        assertThat(truncated.description()).hasSize(500);

        // Renomear para nome já existente deve falhar
        when(scenarioRepository.existsByName("NATIVE", "credito-pf", "Duplicado")).thenReturn(true);
        assertThatThrownBy(() -> service.update("NATIVE", "credito-pf", "sc-1", "Duplicado", null,
            Map.of("score", 750), Map.of("decisao", "APROVADO"), true, true, 2L))
            .isInstanceOf(DuplicateScenarioNameException.class);

        when(scenarioRepository.findById("NATIVE", "credito-pf", "sc-404")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update("NATIVE", "credito-pf", "sc-404", "X", null,
            Map.of("score", 750), Map.of("decisao", "APROVADO"), true, true, 0L))
            .isInstanceOf(ScenarioNotFoundException.class);

        // Listagem e contagem válidas
        when(scenarioRepository.findPage("NATIVE", "credito-pf", true, 0, 1)).thenReturn(List.of(persisted));
        assertThat(service.listPage("NATIVE", "credito-pf", true, 0, 1)).hasSize(1);
        when(scenarioRepository.findPage("NATIVE", "credito-pf", null, 0, 100)).thenReturn(List.of(persisted));
        assertThat(service.listPage("NATIVE", "credito-pf", null, 0, 100)).hasSize(1);
        when(scenarioRepository.count("NATIVE", "credito-pf", true)).thenReturn(5L);
        assertThat(service.count("NATIVE", "credito-pf", true)).isEqualTo(5L);

        service.delete("NATIVE", "credito-pf", "sc-1");
        verify(scenarioRepository).deleteById("NATIVE", "credito-pf", "sc-1");
    }

    @Test
    @DisplayName("Deve rejeitar duplicidade, paginação inválida, motor ausente e tipo inválido")
    void deveRejeitarErrosDeValidacao() {
        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(nativeEngine()));
        when(scenarioRepository.existsByName("NATIVE", "credito-pf", "Dup")).thenReturn(true);

        assertThatThrownBy(() -> service.create("NATIVE", "credito-pf", "Dup", null,
            Map.of("score", 500), Map.of("decisao", "REPROVADO"), true, true, "MANUAL", "ana"))
            .isInstanceOf(DuplicateScenarioNameException.class);

        assertThatThrownBy(() -> service.create("NATIVE", "credito-pf", "   ", null,
            Map.of("score", 500), Map.of("decisao", "REPROVADO"), true, true, "MANUAL", "ana"))
            .isInstanceOf(InvalidScenarioException.class);

        assertThatThrownBy(() -> service.create("NATIVE", "credito-pf", "n".repeat(121), null,
            Map.of("score", 500), Map.of("decisao", "REPROVADO"), true, true, "MANUAL", "ana"))
            .isInstanceOf(InvalidScenarioException.class);

        // Input inválido frente ao contrato nativo
        assertThatThrownBy(() -> service.create("NATIVE", "credito-pf", "Invalido", null,
            Map.of("score", "nao-numero"), Map.of("decisao", "REPROVADO"), true, true, "MANUAL", "ana"))
            .isInstanceOf(RuntimeException.class);

        assertThatThrownBy(() -> service.listPage("NATIVE", "credito-pf", null, -1, 10))
            .isInstanceOf(InvalidScenarioException.class);
        assertThatThrownBy(() -> service.listPage("NATIVE", "credito-pf", null, 0, 0))
            .isInstanceOf(InvalidScenarioException.class);
        assertThatThrownBy(() -> service.listPage("NATIVE", "credito-pf", null, 0, 200))
            .isInstanceOf(InvalidScenarioException.class);

        when(scenarioRepository.findById("NATIVE", "credito-pf", "missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete("NATIVE", "credito-pf", "missing"))
            .isInstanceOf(ScenarioNotFoundException.class);

        when(kieEngineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(kieEngine()));
        assertThat(service.listAllForExport("APACHE_KIE_DMN", "credito-pf")).isEmpty();

        when(kieEngineRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.listAllForExport("APACHE_KIE_DMN", "credito-pf"))
            .isInstanceOf(KieEngineNotFoundException.class);

        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.listAllForExport("NATIVE", "credito-pf"))
            .isInstanceOf(EngineNotFoundException.class);

        assertThatThrownBy(() -> service.listAllForExport("INVALID", "credito-pf"))
            .isInstanceOf(InvalidScenarioException.class);
    }
}
