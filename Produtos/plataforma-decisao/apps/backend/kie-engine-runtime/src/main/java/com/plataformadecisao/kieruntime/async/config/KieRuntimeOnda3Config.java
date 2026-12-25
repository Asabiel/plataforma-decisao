package com.plataformadecisao.kieruntime.async.config;

import com.plataformadecisao.kieruntime.async.application.service.KieAsyncEvaluationService;
import com.plataformadecisao.kieruntime.async.domain.port.KieAsyncResultPublisherPort;
import com.plataformadecisao.kieruntime.enrichment.adapter.out.http.JdkKieEnrichmentHttpClientAdapter;
import com.plataformadecisao.kieruntime.enrichment.application.service.KieEnrichmentService;
import com.plataformadecisao.kieruntime.enrichment.domain.port.KieConnectorHttpClientPort;
import com.plataformadecisao.kieruntime.evaluation.application.service.KieRuntimeEvaluationService;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.EvaluateKieDmnUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Configuration
public class KieRuntimeOnda3Config {

    @Bean
    KieConnectorHttpClientPort kieConnectorHttpClientPort(
            @Value("${app.connectors.allowed-hosts:}") String allowedHostsRaw,
            @Value("${app.connectors.allow-http-local:false}") boolean allowHttpLocal,
            JsonMapper jsonMapper
    ) {
        return new JdkKieEnrichmentHttpClientAdapter(parseCsv(allowedHostsRaw), allowHttpLocal, jsonMapper);
    }

    @Bean
    KieEnrichmentService kieEnrichmentService(
            KieConnectorHttpClientPort httpClientPort,
            KieRuntimeEvaluationService evaluationService
    ) {
        KieEnrichmentService service = new KieEnrichmentService(httpClientPort, Clock.systemUTC());
        evaluationService.configureEnrichment(service);
        return service;
    }

    @Bean
    KieAsyncEvaluationService kieAsyncEvaluationService(
            KieRuntimeIdentity identity,
            EvaluateKieDmnUseCase evaluateUseCase,
            KieAsyncResultPublisherPort publisher,
            @Value("${app.kafka.topics.decisions-evaluated:plataforma-decisao.decisions.evaluated.v1}") String outputTopic,
            @Value("${app.async-evaluation.allowed-reply-topics:plataforma-decisao.decisions.evaluated.v1}") String allowedReplyTopicsRaw
    ) {
        return new KieAsyncEvaluationService(identity, evaluateUseCase, publisher, outputTopic, parseCsv(allowedReplyTopicsRaw), Clock.systemUTC());
    }

    private static Set<String> parseCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }
}
