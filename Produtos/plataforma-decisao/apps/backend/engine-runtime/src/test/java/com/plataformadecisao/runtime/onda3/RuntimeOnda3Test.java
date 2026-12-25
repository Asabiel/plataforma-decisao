package com.plataformadecisao.runtime.onda3;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.enrichment.ConnectorAuthType;
import com.plataformadecisao.core.enrichment.ConnectorBinding;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.ConnectorHttpMethod;
import com.plataformadecisao.core.enrichment.EnrichmentOutcome;
import com.plataformadecisao.core.enrichment.FallbackPolicy;
import com.plataformadecisao.runtime.async.application.service.AsyncEvaluationService;
import com.plataformadecisao.runtime.async.domain.model.AsyncEvaluationCommand;
import com.plataformadecisao.runtime.async.domain.port.AsyncResultPublisherPort;
import com.plataformadecisao.runtime.enrichment.application.service.EnrichmentService;
import com.plataformadecisao.runtime.enrichment.domain.exception.EnrichmentUnavailableException;
import com.plataformadecisao.runtime.enrichment.domain.port.ConnectorHttpClientPort;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.port.in.EvaluateDecisionUseCase;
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

class RuntimeOnda3Test {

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
    void asyncEvaluationFiltersByEngineDeduplicatesAndValidatesReplyTopic() {
        RuntimeIdentity identity = new RuntimeIdentity(new EngineKey("motor-credito"), "inst-1", Instant.now());
        EvaluateDecisionUseCase evalUseCase = mock(EvaluateDecisionUseCase.class);
        AsyncResultPublisherPort publisher = mock(AsyncResultPublisherPort.class);
        MutableClock clock = new MutableClock();

        AsyncEvaluationService service = new AsyncEvaluationService(
                identity, evalUseCase, publisher,
                "plataforma-decisao.decisions.evaluated.v1",
                Set.of("plataforma-decisao.decisions.evaluated.v1", "custom.reply"),
                clock
        );

        assertThatThrownBy(() -> service.process(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.process(new AsyncEvaluationCommand("", "r", "c", "NATIVE", "motor-credito", null, null, Map.of())))
                .isInstanceOf(IllegalArgumentException.class);

        // Wrong engineType or engineKey ignored (RN-007)
        assertThat(service.process(new AsyncEvaluationCommand("e0", "r0", "c0", "APACHE_KIE_DMN", "motor-credito", null, null, Map.of()))).isFalse();
        assertThat(service.process(new AsyncEvaluationCommand("e1", "r1", "c1", "NATIVE", "outro-motor", null, null, Map.of()))).isFalse();

        // Disallowed replyTopic rejected
        assertThatThrownBy(() -> service.process(new AsyncEvaluationCommand(
                "e2", "r2", "c2", "NATIVE", "motor-credito", null, "evil.topic", Map.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("replyTopic");

        // Valid event processed and deduplicated
        RuntimeEvaluationOutcome outcome = new RuntimeEvaluationOutcome(
                new EngineKey("motor-credito"), 1, true, false, "rule-1",
                Map.of("decision", "APROVADO"), 2.5, "inst-1", "dec-1", "CHAMPION", List.of("w1"));
        when(evalUseCase.evaluate(eq(Map.of("score", 800)), eq("rk-1"), eq("c-3"))).thenReturn(outcome);

        AsyncEvaluationCommand valid = new AsyncEvaluationCommand(
                "e3", "req-3", "c-3", "NATIVE", "motor-credito", "rk-1", "custom.reply", Map.of("score", 800));
        assertThat(service.process(valid)).isTrue();
        assertThat(service.process(valid)).isFalse(); // duplicate

        verify(publisher, times(1)).publishCompleted("custom.reply", "NATIVE:motor-credito:rk-1", "req-3", "c-3", outcome);

        // After TTL, same eventId can process again
        clock.advance(Duration.ofMinutes(11));
        assertThat(service.process(valid)).isTrue();
        verify(publisher, times(2)).publishCompleted("custom.reply", "NATIVE:motor-credito:rk-1", "req-3", "c-3", outcome);
    }

    @Test
    void enrichmentSkipsWhenPresentCachesInvalidatesOnVersionAndHandlesFallback() {
        ConnectorHttpClientPort client = mock(ConnectorHttpClientPort.class);
        MutableClock clock = new MutableClock();
        EnrichmentService service = new EnrichmentService(client, clock);

        ConnectorDefinition v1 = connector("bureau-score", FallbackPolicy.FAIL_OPEN_DEFAULT, 1L);
        service.upsertDefinition(v1);
        service.replaceBindings(List.of(new ConnectorBinding("bureau-score", 0, true, Map.of("extScore", "score"))));

        // Skip when already present
        EnrichmentOutcome skipped = service.enrich(Map.of("score", 900, "cpf", "123"));
        assertThat(skipped.enrichedInput()).containsEntry("score", 900);
        verify(client, never()).fetch(any(), any());

        // Miss -> calls client, caches result
        when(client.fetch(eq(v1), eq(Map.of("document", "123")))).thenReturn(Map.of("extScore", 760));
        EnrichmentOutcome miss = service.enrich(Map.of("cpf", "123"));
        assertThat(miss.cacheHit()).isFalse();
        assertThat(miss.enrichedInput()).containsEntry("score", 760);

        // Hit -> uses cache
        EnrichmentOutcome hit = service.enrich(Map.of("cpf", "123"));
        assertThat(hit.cacheHit()).isTrue();
        assertThat(hit.enrichedInput()).containsEntry("score", 760);
        verify(client, times(1)).fetch(any(), any());

        // Version bump invalidates cache
        ConnectorDefinition v2 = connector("bureau-score", FallbackPolicy.FAIL_OPEN_DEFAULT, 2L);
        service.upsertDefinition(v2);
        when(client.fetch(eq(v2), any())).thenThrow(new RuntimeException("503 down"));

        EnrichmentOutcome failOpen = service.enrich(Map.of("cpf", "123"));
        assertThat(failOpen.fallbackApplied()).isTrue();
        assertThat(failOpen.warnings()).containsExactly("bureau-score:fallback_applied");
        assertThat(failOpen.enrichedInput()).containsEntry("score", 500);

        // Trip circuit breaker (3 failures) and verify OPEN fallback
        service.enrich(Map.of("cpf", "123"));
        service.enrich(Map.of("cpf", "123"));
        EnrichmentOutcome openFallback = service.enrich(Map.of("cpf", "123"));
        assertThat(openFallback.fallbackApplied()).isTrue();
        verify(client, times(3)).fetch(eq(v2), any()); // 4th call blocked by OPEN breaker

        // FAIL_CLOSED throws EnrichmentUnavailableException
        ConnectorDefinition strict = connector("bureau-strict", FallbackPolicy.FAIL_CLOSED, 1L);
        service.upsertDefinition(strict);
        service.replaceBindings(List.of(new ConnectorBinding("bureau-strict", 0, true, Map.of("extScore", "score"))));
        when(client.fetch(eq(strict), any())).thenThrow(new RuntimeException("timeout"));
        assertThatThrownBy(() -> service.enrich(Map.of("cpf", "999")))
                .isInstanceOf(EnrichmentUnavailableException.class)
                .extracting(e -> ((EnrichmentUnavailableException) e).getCode())
                .isEqualTo("ENRICHMENT_UNAVAILABLE");

        // Disabled binding & removed definition
        service.removeDefinition("bureau-strict");
        assertThat(service.enrich(Map.of("cpf", "999")).fallbackApplied()).isFalse();
        service.upsertDefinition(strict);
        service.replaceBindings(List.of(new ConnectorBinding("bureau-strict", 0, false, Map.of("extScore", "score"))));
        assertThat(service.enrich(Map.of("cpf", "999")).warnings()).isEmpty();
    }
}
