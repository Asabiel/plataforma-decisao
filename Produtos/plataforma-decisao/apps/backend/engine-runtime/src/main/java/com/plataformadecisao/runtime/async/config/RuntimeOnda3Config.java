package com.plataformadecisao.runtime.async.config;

import com.plataformadecisao.runtime.async.application.service.AsyncEvaluationService;
import com.plataformadecisao.runtime.async.domain.port.AsyncResultPublisherPort;
import com.plataformadecisao.runtime.enrichment.adapter.out.http.JdkEnrichmentHttpClientAdapter;
import com.plataformadecisao.runtime.enrichment.application.service.EnrichmentService;
import com.plataformadecisao.runtime.enrichment.domain.port.ConnectorHttpClientPort;
import com.plataformadecisao.runtime.evaluation.application.service.RuntimeEvaluationService;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.port.in.EvaluateDecisionUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Configuration
public class RuntimeOnda3Config {

    @Bean
    ConnectorHttpClientPort connectorHttpClientPort(
            @Value("${app.connectors.allowed-hosts:}") String allowedHostsRaw,
            @Value("${app.connectors.allow-http-local:false}") boolean allowHttpLocal,
            JsonMapper jsonMapper
    ) {
        Set<String> hosts = parseCsv(allowedHostsRaw);
        return new JdkEnrichmentHttpClientAdapter(hosts, allowHttpLocal, jsonMapper);
    }

    @Bean
    EnrichmentService enrichmentService(
            ConnectorHttpClientPort connectorHttpClientPort,
            RuntimeEvaluationService runtimeEvaluationService
    ) {
        EnrichmentService service = new EnrichmentService(connectorHttpClientPort, Clock.systemUTC());
        runtimeEvaluationService.configureEnrichment(service);
        return service;
    }

    @Bean
    AsyncEvaluationService asyncEvaluationService(
            RuntimeIdentity identity,
            EvaluateDecisionUseCase evaluateDecisionUseCase,
            AsyncResultPublisherPort publisher,
            @Value("${app.kafka.topics.decisions-evaluated:plataforma-decisao.decisions.evaluated.v1}") String outputTopic,
            @Value("${app.async-evaluation.allowed-reply-topics:plataforma-decisao.decisions.evaluated.v1}") String allowedReplyTopicsRaw
    ) {
        Set<String> allowed = parseCsv(allowedReplyTopicsRaw);
        return new AsyncEvaluationService(identity, evaluateDecisionUseCase, publisher, outputTopic, allowed, Clock.systemUTC());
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
