package com.plataformadecisao.controlplane.ai.config;

import com.plataformadecisao.controlplane.ai.application.service.AiAuthoringService;
import com.plataformadecisao.controlplane.ai.application.service.CounterfactualService;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.AiAuditRepositoryPort;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.LlmProviderPort;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class AiBeanConfig {

    @Bean
    AiAuthoringService aiAuthoringService(
        EngineRepositoryPort engineRepo,
        KieEngineRepositoryPort kieEngineRepo,
        DmnModelValidatorPort dmnValidator,
        LlmProviderPort llmProvider,
        AiAuditRepositoryPort auditRepo,
        JsonMapper jsonMapper,
        @Value("${app.ai.rate-limit-per-minute:10}") int rateLimitPerMinute,
        Clock clock
    ) {
        return new AiAuthoringService(engineRepo, kieEngineRepo, dmnValidator, llmProvider, auditRepo, jsonMapper, rateLimitPerMinute, clock);
    }

    @Bean
    CounterfactualService counterfactualService(
        EngineRepositoryPort engineRepo,
        RuleDraftRepositoryPort draftRepo,
        RuleSnapshotRepositoryPort snapshotRepo,
        KieDmnDraftRepositoryPort kieDraftRepo,
        KieDmnSnapshotRepositoryPort kieSnapshotRepo,
        KieDmnEvaluatorPort kieEvaluator
    ) {
        return new CounterfactualService(engineRepo, draftRepo, snapshotRepo, kieDraftRepo, kieSnapshotRepo, kieEvaluator);
    }
}
