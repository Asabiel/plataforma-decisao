package com.plataformadecisao.kieruntime.ml.config;

import com.plataformadecisao.kieruntime.evaluation.application.service.KieRuntimeEvaluationService;
import com.plataformadecisao.kieruntime.ml.application.service.KieMlModelExecutionService;
import com.plataformadecisao.kieruntime.ml.domain.port.KieMlArtifactFetchPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class KieMlRuntimeBeanConfig {

    @Bean
    KieMlModelExecutionService kieMlModelExecutionService(
        KieMlArtifactFetchPort fetchPort,
        KieRuntimeEvaluationService evaluationService,
        @Value("${app.runtime.tenant-id:default}") String tenantId,
        @Value("${app.runtime.engine-key:default}") String engineKey
    ) {
        KieMlModelExecutionService service = new KieMlModelExecutionService(fetchPort, tenantId, engineKey);
        evaluationService.configureMlModels(service);
        return service;
    }

    @Bean
    KieMlArtifactFetchPort kieMlArtifactFetchPort() {
        return KieMlArtifactFetchPort.NOOP;
    }
}
