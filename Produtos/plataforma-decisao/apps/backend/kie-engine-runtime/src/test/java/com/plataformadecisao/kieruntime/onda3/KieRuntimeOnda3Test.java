package com.plataformadecisao.kieruntime.onda3;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.enrichment.ConnectorAuthType;
import com.plataformadecisao.core.enrichment.ConnectorBinding;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.ConnectorHttpMethod;
import com.plataformadecisao.core.enrichment.EnrichmentOutcome;
import com.plataformadecisao.core.enrichment.FallbackPolicy;
import com.plataformadecisao.kieruntime.async.application.service.KieAsyncEvaluationService;
import com.plataformadecisao.kieruntime.async.domain.model.KieAsyncEvaluationCommand;
import com.plataformadecisao.kieruntime.async.domain.port.KieAsyncResultPublisherPort;
import com.plataformadecisao.kieruntime.enrichment.application.service.KieEnrichmentService;
import com.plataformadecisao.kieruntime.enrichment.domain.exception.KieEnrichmentUnavailableException;
import com.plataformadecisao.kieruntime.enrichment.domain.port.KieConnectorHttpClientPort;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationCommand;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.EvaluateKieDmnUseCase;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KieRuntimeOnda3Test {

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-25T15:00:00Z");
        void advance(Duration d) { now = now.plus(d); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private static ConnectorDefinition connector(String key, FallbackPolicy policy, long version) {
        return new ConnectorDefinition(
                key, "Bureau", "https://api.vendor.com", "/score",
                ConnectorHttpMethod.POST, ConnectorAuthType.NONE, null,
                500, 60, policy, Map.of("extScore", 500),
                Map.of("cpf", "document"), Map.of("extScore", "score"), version
        );
    }

    @Test
    void kieAsyncEvaluationFiltersDeduplicatesAndValidatesReplyTopic() {
        KieRuntimeIdentity identity = new KieRuntimeIdentity(new EngineKey("dmn-credito"), "kie-1", Instant.now());
        EvaluateKieDmnUseCase evalUseCase = mock(EvaluateKieDmnUseCase.class);
        KieAsyncResultPublisherPort publisher = mock(KieAsyncResultPublisherPort.class);
        MutableClock clock = new MutableClock();

        KieAsyncEvaluationService service = new KieAsyncEvaluationService(
                identity, evalUseCase, publisher,
                "plataforma-decisao.decisions.evaluated.v1",
                Set.of("plataforma-decisao.decisions.evaluated.v1", "custom.dmn.reply"),
                clock
        );

        assertThatThrownBy(() -> service.process(null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.process(new KieAsyncEvaluationCommand("e0", "r0", "c0", "NATIVE", "dmn-credito", null, null, null, Map.of()))).isFalse();
        assertThat(service.process(new KieAsyncEvaluationCommand("e1", "r1", "c1", "APACHE_KIE_DMN", "other", null, null, null, Map.of()))).isFalse();
        assertThatThrownBy(() -> service.process(new KieAsyncEvaluationCommand(
                "e2", "r2", "c2", "APACHE_KIE_DMN", "dmn-credito", null, "evil.topic", null, Map.of())))
                .isInstanceOf(IllegalArgumentException.class);

        KieEvaluationOutcome outcome = new KieEvaluationOutcome(
                new EngineKey("dmn-credito"), "APACHE_KIE_DMN", 1, "kie-1",
                "https://ns", "model", false, 3.0, Map.of("dec", "OK"), List.of(), List.of(), "d1", "CHAMPION", List.of());
        when(evalUseCase.evaluate(any(KieEvaluationCommand.class))).thenReturn(outcome);

        KieAsyncEvaluationCommand cmd = new KieAsyncEvaluationCommand(
                "e3", "req-3", "c-3", "APACHE_KIE_DMN", "dmn-credito", "rk-1", "custom.dmn.reply", List.of("Aprovar"), Map.of("score", 700));
        assertThat(service.process(cmd)).isTrue();
        assertThat(service.process(cmd)).isFalse();
        verify(publisher, times(1)).publishCompleted("custom.dmn.reply", "APACHE_KIE_DMN:dmn-credito:rk-1", "req-3", "c-3", outcome);

        // Blank replyTopic uses default output topic and null routingKey falls back to correlationId
        KieAsyncEvaluationCommand defaultReply = new KieAsyncEvaluationCommand(
                "e4", "req-4", "c-4", "APACHE_KIE_DMN", "dmn-credito", null, " ", null, Map.of("score", 700));
        assertThat(service.process(defaultReply)).isTrue();
        verify(publisher).publishCompleted("plataforma-decisao.decisions.evaluated.v1", "APACHE_KIE_DMN:dmn-credito:c-4", "req-4", "c-4", outcome);

        clock.advance(Duration.ofMinutes(11));
        assertThat(service.process(cmd)).isTrue();
        verify(publisher, times(2)).publishCompleted("custom.dmn.reply", "APACHE_KIE_DMN:dmn-credito:rk-1", "req-3", "c-3", outcome);
    }

    @Test
    void kieEnrichmentCachesInvalidatesAndAppliesFailOpenAndFailClosed() {
        KieConnectorHttpClientPort client = mock(KieConnectorHttpClientPort.class);
        MutableClock clock = new MutableClock();
        KieEnrichmentService service = new KieEnrichmentService(client, clock);

        ConnectorDefinition v1 = connector("bureau-dmn", FallbackPolicy.FAIL_OPEN_DEFAULT, 1L);
        service.upsertDefinition(v1);
        service.replaceBindings(List.of(new ConnectorBinding("bureau-dmn", 0, true, Map.of("extScore", "score"))));

        // Disabled binding skips call
        service.replaceBindings(List.of(new ConnectorBinding("bureau-dmn", 0, false, Map.of("extScore", "score"))));
        assertThat(service.enrich(Map.of("cpf", "123")).enrichedInput()).doesNotContainKey("score");
        verify(client, never()).fetch(any(), any());

        // Empty fieldMappings skips call
        service.replaceBindings(List.of(new ConnectorBinding("bureau-dmn", 0, true, Map.of())));
        assertThat(service.enrich(Map.of("cpf", "123")).warnings()).isEmpty();
        verify(client, never()).fetch(any(), any());

        // Restore active binding
        service.replaceBindings(List.of(new ConnectorBinding("bureau-dmn", 0, true, Map.of("extScore", "score"))));

        assertThat(service.enrich(Map.of("score", 900, "cpf", "123")).enrichedInput()).containsEntry("score", 900);
        verify(client, never()).fetch(any(), any());

        // Verify miss populates mapped field directly
        when(client.fetch(eq(v1), eq(Map.of("document", "123")))).thenReturn(Map.of("extScore", 740));
        EnrichmentOutcome miss = service.enrich(Map.of("cpf", "123"));
        assertThat(miss.cacheHit()).isFalse();
        assertThat(miss.enrichedInput()).containsEntry("score", 740);

        EnrichmentOutcome hit = service.enrich(Map.of("cpf", "123"));
        assertThat(hit.cacheHit()).isTrue();
        assertThat(hit.enrichedInput()).containsEntry("score", 740);
        verify(client, times(1)).fetch(any(), any());

        // Version bump invalidates cache
        ConnectorDefinition v2 = connector("bureau-dmn", FallbackPolicy.FAIL_OPEN_DEFAULT, 2L);
        service.upsertDefinition(v2);
        when(client.fetch(eq(v2), any())).thenThrow(new RuntimeException("down"));
        EnrichmentOutcome failOpen = service.enrich(Map.of("cpf", "123"));
        assertThat(failOpen.fallbackApplied()).isTrue();
        assertThat(failOpen.warnings()).containsExactly("bureau-dmn:fallback_applied");
        assertThat(failOpen.enrichedInput()).containsEntry("score", 500);

        // Two more failures trip circuit breaker; 4th skips HTTP and still applies fallback
        service.enrich(Map.of("cpf", "123"));
        service.enrich(Map.of("cpf", "123"));
        EnrichmentOutcome openOut = service.enrich(Map.of("cpf", "123"));
        assertThat(openOut.fallbackApplied()).isTrue();
        assertThat(openOut.warnings()).containsExactly("bureau-dmn:fallback_applied");
        assertThat(openOut.enrichedInput()).containsEntry("score", 500);
        verify(client, times(3)).fetch(eq(v2), any());

        // Empty requestMapping forwards raw input and defaultValues direct key fills when mapping differs
        ConnectorDefinition rawInputConn = new ConnectorDefinition(
                "raw-conn", "Raw", "https://api.vendor.com", "/raw",
                ConnectorHttpMethod.POST, ConnectorAuthType.NONE, null,
                500, 0, FallbackPolicy.FAIL_OPEN_DEFAULT, Map.of("extra", "fallbackVal"),
                Map.of(), Map.of("extScore", "score"), 1L
        );
        service.upsertDefinition(rawInputConn);
        service.replaceBindings(List.of(new ConnectorBinding("raw-conn", 0, true, Map.of("extScore", "score"))));
        when(client.fetch(eq(rawInputConn), eq(Map.of("cpf", "555")))).thenThrow(new RuntimeException("boom"));
        EnrichmentOutcome rawFail = service.enrich(Map.of("cpf", "555"));
        assertThat(rawFail.enrichedInput()).containsEntry("extra", "fallbackVal");

        // FAIL_CLOSED throws KieEnrichmentUnavailableException
        ConnectorDefinition strict = connector("bureau-strict", FallbackPolicy.FAIL_CLOSED, 1L);
        service.upsertDefinition(strict);
        service.replaceBindings(List.of(new ConnectorBinding("bureau-strict", 0, true, Map.of("extScore", "score"))));
        when(client.fetch(eq(strict), any())).thenThrow(new RuntimeException("timeout"));
        assertThatThrownBy(() -> service.enrich(Map.of("cpf", "999")))
                .isInstanceOf(KieEnrichmentUnavailableException.class)
                .extracting(e -> ((KieEnrichmentUnavailableException) e).getCode())
                .isEqualTo("ENRICHMENT_UNAVAILABLE");

        service.removeDefinition("bureau-strict");
        assertThat(service.enrich(Map.of("cpf", "999")).fallbackApplied()).isFalse();
    }
}
