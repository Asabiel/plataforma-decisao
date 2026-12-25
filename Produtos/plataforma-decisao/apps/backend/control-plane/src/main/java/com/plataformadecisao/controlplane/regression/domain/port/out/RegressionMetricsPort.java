package com.plataformadecisao.controlplane.regression.domain.port.out;

import com.plataformadecisao.controlplane.regression.domain.model.TestSuiteRun;

public interface RegressionMetricsPort {

    void recordRun(TestSuiteRun run);
}
