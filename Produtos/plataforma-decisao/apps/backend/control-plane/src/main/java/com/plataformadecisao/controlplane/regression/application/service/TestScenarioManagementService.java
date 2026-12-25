package com.plataformadecisao.controlplane.regression.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.DuplicateScenarioNameException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.ScenarioConcurrencyException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.ScenarioNotFoundException;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestScenarioRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.evaluation.InputPayloadValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Gerencia CRUD de cenários de teste de regressão por motor (US-020, RN-021).
 */
public class TestScenarioManagementService {

    public static final String ENGINE_TYPE_NATIVE = "NATIVE";
    public static final String ENGINE_TYPE_KIE = "APACHE_KIE_DMN";

    private final TestScenarioRepositoryPort scenarioRepository;
    private final EngineRepositoryPort engineRepository;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public TestScenarioManagementService(
        TestScenarioRepositoryPort scenarioRepository,
        EngineRepositoryPort engineRepository,
        KieEngineRepositoryPort kieEngineRepository,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.scenarioRepository = Objects.requireNonNull(scenarioRepository);
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.kieEngineRepository = Objects.requireNonNull(kieEngineRepository);
        this.clock = Objects.requireNonNull(clock);
        this.idGenerator = Objects.requireNonNull(idGenerator);
    }

    public TestScenario create(
        String engineType,
        String engineKey,
        String name,
        String description,
        Map<String, Object> input,
        Map<String, Object> expectedOutput,
        Boolean expectedMatched,
        boolean enabled,
        String sourceFormat,
        String actorId
    ) {
        EngineKey key = new EngineKey(engineKey);
        validateEngineAndInput(engineType, key, input);
        String normalizedName = normalizeName(name);
        if (scenarioRepository.existsByName(engineType, key.value(), normalizedName)) {
            throw new DuplicateScenarioNameException(normalizedName);
        }
        Instant now = Instant.now(clock);
        TestScenario scenario = new TestScenario(
            idGenerator.get(),
            engineType,
            key.value(),
            normalizedName,
            normalizeDescription(description),
            input,
            expectedOutput,
            expectedMatched,
            enabled,
            sourceFormat,
            null,
            actorId,
            now,
            now
        );
        return scenarioRepository.save(scenario);
    }

    public TestScenario update(
        String engineType,
        String engineKey,
        String scenarioId,
        String name,
        String description,
        Map<String, Object> input,
        Map<String, Object> expectedOutput,
        Boolean expectedMatched,
        boolean enabled,
        Long expectedVersion
    ) {
        EngineKey key = new EngineKey(engineKey);
        validateEngineAndInput(engineType, key, input);
        TestScenario existing = scenarioRepository.findById(engineType, key.value(), scenarioId)
            .orElseThrow(() -> new ScenarioNotFoundException(scenarioId));
        if (expectedVersion == null || !Objects.equals(existing.version(), expectedVersion)) {
            throw new ScenarioConcurrencyException(scenarioId);
        }
        String normalizedName = normalizeName(name);
        if (!existing.name().equalsIgnoreCase(normalizedName)
            && scenarioRepository.existsByName(engineType, key.value(), normalizedName)) {
            throw new DuplicateScenarioNameException(normalizedName);
        }
        TestScenario updated = new TestScenario(
            existing.id(),
            existing.engineType(),
            existing.engineKey(),
            normalizedName,
            normalizeDescription(description),
            input,
            expectedOutput,
            expectedMatched,
            enabled,
            existing.sourceFormat(),
            existing.version(),
            existing.createdBy(),
            existing.createdAt(),
            Instant.now(clock)
        );
        return scenarioRepository.save(updated);
    }

    public List<TestScenario> listPage(String engineType, String engineKey, Boolean enabledFilter, int page, int size) {
        EngineKey key = new EngineKey(engineKey);
        ensureEngineExists(engineType, key);
        validatePagination(page, size);
        return scenarioRepository.findPage(engineType, key.value(), enabledFilter, page, size);
    }

    public long count(String engineType, String engineKey, Boolean enabledFilter) {
        EngineKey key = new EngineKey(engineKey);
        return scenarioRepository.count(engineType, key.value(), enabledFilter);
    }

    public List<TestScenario> listAllForExport(String engineType, String engineKey) {
        EngineKey key = new EngineKey(engineKey);
        ensureEngineExists(engineType, key);
        return scenarioRepository.findPage(engineType, key.value(), null, 0, 500);
    }

    public void delete(String engineType, String engineKey, String scenarioId) {
        EngineKey key = new EngineKey(engineKey);
        ensureEngineExists(engineType, key);
        scenarioRepository.findById(engineType, key.value(), scenarioId)
            .orElseThrow(() -> new ScenarioNotFoundException(scenarioId));
        scenarioRepository.deleteById(engineType, key.value(), scenarioId);
    }

    private void validateEngineAndInput(String engineType, EngineKey key, Map<String, Object> input) {
        if (ENGINE_TYPE_NATIVE.equals(engineType)) {
            DecisionEngine engine = engineRepository.findByEngineKey(key)
                .orElseThrow(() -> new EngineNotFoundException(key.value()));
            InputPayloadValidator.validateAndNormalize(input == null ? Map.of() : input, engine.contract());
        } else if (ENGINE_TYPE_KIE.equals(engineType)) {
            kieEngineRepository.findByEngineKey(key)
                .orElseThrow(() -> new KieEngineNotFoundException(key.value()));
        } else {
            throw new InvalidScenarioException("VALIDATION_ERROR", "engineType inválido: " + engineType);
        }
    }

    private void ensureEngineExists(String engineType, EngineKey key) {
        if (ENGINE_TYPE_NATIVE.equals(engineType)) {
            engineRepository.findByEngineKey(key).orElseThrow(() -> new EngineNotFoundException(key.value()));
        } else if (ENGINE_TYPE_KIE.equals(engineType)) {
            kieEngineRepository.findByEngineKey(key).orElseThrow(() -> new KieEngineNotFoundException(key.value()));
        } else {
            throw new InvalidScenarioException("VALIDATION_ERROR", "engineType inválido: " + engineType);
        }
    }

    private static String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidScenarioException("VALIDATION_ERROR", "Nome do cenário é obrigatório.");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 120) {
            throw new InvalidScenarioException("VALIDATION_ERROR", "Nome do cenário deve ter no máximo 120 caracteres.");
        }
        return trimmed;
    }

    private static String normalizeDescription(String desc) {
        if (desc == null || desc.isBlank()) {
            return null;
        }
        String trimmed = desc.trim();
        return trimmed.length() > 500 ? trimmed.substring(0, 500) : trimmed;
    }

    private static void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidScenarioException("VALIDATION_ERROR", "Paginação inválida (page >= 0, 1 <= size <= 100).");
        }
    }
}
