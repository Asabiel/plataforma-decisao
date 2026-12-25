package com.plataformadecisao.runtime.ml.config;

import com.plataformadecisao.runtime.evaluation.application.service.RuntimeEvaluationService;
import com.plataformadecisao.runtime.ml.application.service.MlModelExecutionService;
import com.plataformadecisao.runtime.ml.domain.port.MlArtifactFetchPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MlRuntimeBeanConfig {

    @Bean
    MlModelExecutionService mlModelExecutionService(
        RuntimeEvaluationService evaluationService,
        @Value("${app.runtime.tenant-id:default}") String tenantId,
        @Value("${app.runtime.engine-key:default}") String engineKey
    ) {
        MlModelExecutionService service = new MlModelExecutionService(MlArtifactFetchPort.NOOP, tenantId, engineKey);
        evaluationService.configureMlModels(service);
        return service;
    }
}
