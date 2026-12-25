package com.plataformadecisao.controlplane.regression.domain.port.out;

import com.plataformadecisao.controlplane.regression.domain.model.TestSuiteRun;
import java.util.List;
import java.util.Optional;

public interface TestSuiteRunRepositoryPort {

    TestSuiteRun save(TestSuiteRun run);

    Optional<TestSuiteRun> findLatestForTarget(String engineType, String engineKey, String target);

    List<TestSuiteRun> findPage(String engineType, String engineKey, int page, int size);

    long count(String engineType, String engineKey);
}
