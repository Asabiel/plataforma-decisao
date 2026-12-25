package com.plataformadecisao.controlplane.regression.domain.port.out;

import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import java.util.List;
import java.util.Optional;

public interface TestScenarioRepositoryPort {

    TestScenario save(TestScenario scenario);

    Optional<TestScenario> findById(String engineType, String engineKey, String scenarioId);

    boolean existsByName(String engineType, String engineKey, String name);

    List<TestScenario> findEnabled(String engineType, String engineKey);

    List<TestScenario> findPage(String engineType, String engineKey, Boolean enabledFilter, int page, int size);

    long count(String engineType, String engineKey, Boolean enabledFilter);

    void deleteById(String engineType, String engineKey, String scenarioId);
}
