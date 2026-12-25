package com.plataformadecisao.gateway.routing;

import com.plataformadecisao.core.resilience.SimpleCircuitBreaker;
import com.plataformadecisao.gateway.routing.application.GatewayRoutingService;
import com.plataformadecisao.gateway.routing.domain.exception.GatewayExceptions;
import com.plataformadecisao.gateway.routing.domain.model.GatewayEngineType;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardRequest;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardResponse;
import com.plataformadecisao.gateway.routing.domain.model.GatewayRouteTarget;
import com.plataformadecisao.gateway.routing.domain.port.GatewayMetricsPort;
import com.plataformadecisao.gateway.routing.domain.port.RouteResolverPort;
import com.plataformadecisao.gateway.routing.domain.port.UpstreamEvaluationClientPort;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.longThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GatewayRoutingServiceTest {

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-25T12:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static long reasonableDuration() {
        return longThat(d -> d >= 0L && d < 60_000_000_000L);
    }

    @Test
    void validatesAllDomainRecordsAndBoundaries() {
        assertThatThrownBy(() -> GatewayEngineType.parse(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GatewayEngineType.parse("   ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(GatewayEngineType.parse("apache_kie_dmn")).isEqualTo(GatewayEngineType.APACHE_KIE_DMN);

        GatewayRouteTarget targetNullSource = new GatewayRouteTarget(
                GatewayEngineType.NATIVE, "motor-a", URI.create("http://localhost:8081"), null);
        assertThat(targetNullSource.source()).isEqualTo("static");
        GatewayRouteTarget targetBlankSource = new GatewayRouteTarget(
                GatewayEngineType.NATIVE, "motor-a", URI.create("http://localhost:8081"), "  ");
        assertThat(targetBlankSource.source()).isEqualTo("static");
        assertThatThrownBy(() -> new GatewayRouteTarget(GatewayEngineType.NATIVE, "", URI.create("http://localhost"), "s"))
                .isInstanceOf(IllegalArgumentException.class);

        GatewayForwardRequest reqNulls = new GatewayForwardRequest(
                GatewayEngineType.NATIVE, "motor-a", null, null, null, 50);
        assertThat(reqNulls.body()).isEmpty();
        assertThat(reqNulls.contentType()).isEqualTo("application/json");
        assertThat(reqNulls.correlationId()).isEqualTo("unknown");

        GatewayForwardRequest reqBlanks = new GatewayForwardRequest(
                GatewayEngineType.NATIVE, "motor-a", new byte[]{1, 2}, "  ", "  ", 30000);
        assertThat(reqBlanks.body()).containsExactly(1, 2);
        assertThat(reqBlanks.contentType()).isEqualTo("application/json");
        assertThat(reqBlanks.correlationId()).isEqualTo("unknown");

        assertThatThrownBy(() -> new GatewayForwardRequest(GatewayEngineType.NATIVE, "motor-a", new byte[0], "a", "b", 49))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GatewayForwardRequest(GatewayEngineType.NATIVE, "motor-a", new byte[0], "a", "b", 30001))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GatewayForwardRequest(GatewayEngineType.NATIVE, "", new byte[0], "a", "b", 1000))
                .isInstanceOf(IllegalArgumentException.class);

        GatewayForwardResponse respNulls = new GatewayForwardResponse(200, null, null, null, null);
        assertThat(respNulls.body()).isEmpty();
        assertThat(respNulls.contentType()).isEqualTo("application/json");
        assertThat(respNulls.targetEngine()).isEmpty();
        assertThat(respNulls.correlationId()).isEmpty();

        GatewayForwardResponse respBlankCt = new GatewayForwardResponse(200, new byte[]{9}, " ", "t", "c");
        assertThat(respBlankCt.contentType()).isEqualTo("application/json");
        assertThat(respBlankCt.body()).containsExactly(9);
    }

    @Test
    void routesSuccessfullyIncludingExactMaxPayloadBoundary() {
        GatewayRouteTarget target = new GatewayRouteTarget(
                GatewayEngineType.NATIVE, "motor-credito", URI.create("http://localhost:8081"), "static");
        RouteResolverPort resolver = mock(RouteResolverPort.class);
        UpstreamEvaluationClientPort upstream = mock(UpstreamEvaluationClientPort.class);
        GatewayMetricsPort metrics = mock(GatewayMetricsPort.class);

        when(resolver.resolve(GatewayEngineType.NATIVE, "motor-credito")).thenReturn(Optional.of(target));
        when(resolver.listRoutes()).thenReturn(List.of(target));
        when(upstream.forward(eq(target), any())).thenReturn(new GatewayForwardResponse(
                200, "{\"ok\":true}".getBytes(StandardCharsets.UTF_8), "application/json", "NATIVE:motor-credito", "corr-1"));

        GatewayRoutingService service = new GatewayRoutingService(
                resolver, upstream, metrics, 2, Duration.ofSeconds(10), 1, 5, Duration.ofSeconds(1), 1000, new MutableClock());

        byte[] exactMax = new byte[GatewayRoutingService.MAX_PAYLOAD_BYTES];
        GatewayForwardResponse res = service.routeEvaluate("native", "motor-credito", exactMax, "application/json", "corr-1");
        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.targetEngine()).isEqualTo("NATIVE:motor-credito");
        assertThat(service.listRoutes()).containsExactly(target);
        assertThat(service.getCircuitState(GatewayEngineType.APACHE_KIE_DMN, "unknown"))
                .isEqualTo(SimpleCircuitBreaker.State.CLOSED);

        verify(metrics).recordRequest(eq(GatewayEngineType.NATIVE), eq("motor-credito"), eq(200), reasonableDuration());
        verify(metrics).recordCircuitState(GatewayEngineType.NATIVE, "motor-credito", SimpleCircuitBreaker.State.CLOSED);
    }

    @Test
    void rejectsInvalidEngineTypeKeyOversizeAndMissingRoute() {
        RouteResolverPort resolver = mock(RouteResolverPort.class);
        UpstreamEvaluationClientPort upstream = mock(UpstreamEvaluationClientPort.class);
        GatewayMetricsPort metrics = mock(GatewayMetricsPort.class);
        GatewayRoutingService service = new GatewayRoutingService(
                resolver, upstream, metrics, 2, Duration.ofSeconds(10), 1, 5, Duration.ofSeconds(1), 1000, new MutableClock());

        assertThatThrownBy(() -> service.routeEvaluate("INVALID", "motor-ok", new byte[0], "application/json", "c1"))
                .isInstanceOf(GatewayExceptions.InvalidRequestException.class);
        assertThatThrownBy(() -> service.routeEvaluate("NATIVE", "../evil", new byte[0], "application/json", "c1"))
                .isInstanceOf(GatewayExceptions.InvalidRequestException.class);
        assertThatThrownBy(() -> service.routeEvaluate("NATIVE", null, new byte[0], "application/json", "c1"))
                .isInstanceOf(GatewayExceptions.InvalidRequestException.class);

        byte[] tooLarge = new byte[GatewayRoutingService.MAX_PAYLOAD_BYTES + 1];
        assertThatThrownBy(() -> service.routeEvaluate("NATIVE", "motor-ok", tooLarge, "application/json", "c1"))
                .isInstanceOf(GatewayExceptions.PayloadTooLargeException.class);
        verify(metrics).recordRequest(eq(GatewayEngineType.NATIVE), eq("motor-ok"), eq(413), reasonableDuration());

        when(resolver.resolve(GatewayEngineType.NATIVE, "motor-missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.routeEvaluate("NATIVE", "motor-missing", null, null, null))
                .isInstanceOf(GatewayExceptions.RouteNotFoundException.class);
        verify(metrics).recordRequest(eq(GatewayEngineType.NATIVE), eq("motor-missing"), eq(404), reasonableDuration());
    }

    @Test
    void isolatesCircuitBreakerTripsOn500ResetsOn499AndEnforcesRateLimit() {
        GatewayRouteTarget slow = new GatewayRouteTarget(
                GatewayEngineType.NATIVE, "motor-lento", URI.create("http://localhost:8091"), "static");
        GatewayRouteTarget healthy = new GatewayRouteTarget(
                GatewayEngineType.NATIVE, "motor-saudavel", URI.create("http://localhost:8092"), "static");

        RouteResolverPort resolver = mock(RouteResolverPort.class);
        UpstreamEvaluationClientPort upstream = mock(UpstreamEvaluationClientPort.class);
        GatewayMetricsPort metrics = mock(GatewayMetricsPort.class);

        when(resolver.resolve(GatewayEngineType.NATIVE, "motor-lento")).thenReturn(Optional.of(slow));
        when(resolver.resolve(GatewayEngineType.NATIVE, "motor-saudavel")).thenReturn(Optional.of(healthy));

        when(upstream.forward(eq(slow), any()))
                .thenThrow(new GatewayExceptions.GatewayTimeoutException("timeout", null))
                .thenThrow(new GatewayExceptions.UpstreamBadGatewayException("bad", null));
        when(upstream.forward(eq(healthy), any())).thenReturn(
                new GatewayForwardResponse(500, "{}".getBytes(StandardCharsets.UTF_8), "application/json", "NATIVE:motor-saudavel", "c1"),
                new GatewayForwardResponse(499, "{}".getBytes(StandardCharsets.UTF_8), "application/json", "NATIVE:motor-saudavel", "c2"),
                new GatewayForwardResponse(500, "{}".getBytes(StandardCharsets.UTF_8), "application/json", "NATIVE:motor-saudavel", "c3"),
                new GatewayForwardResponse(500, "{}".getBytes(StandardCharsets.UTF_8), "application/json", "NATIVE:motor-saudavel", "c4")
        );

        GatewayRoutingService service = new GatewayRoutingService(
                resolver, upstream, metrics, 2, Duration.ofSeconds(10), 1, 3, Duration.ofSeconds(1), 500, new MutableClock());

        assertThatThrownBy(() -> service.routeEvaluate("NATIVE", "motor-lento", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "c1"))
                .isInstanceOf(GatewayExceptions.GatewayTimeoutException.class);
        assertThatThrownBy(() -> service.routeEvaluate("NATIVE", "motor-lento", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "c2"))
                .isInstanceOf(GatewayExceptions.UpstreamBadGatewayException.class);

        assertThat(service.getCircuitState(GatewayEngineType.NATIVE, "motor-lento"))
                .isEqualTo(SimpleCircuitBreaker.State.OPEN);
        assertThatThrownBy(() -> service.routeEvaluate("NATIVE", "motor-lento", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "c3"))
                .isInstanceOf(GatewayExceptions.CircuitOpenException.class);
        assertThatThrownBy(() -> service.routeEvaluate("NATIVE", "motor-lento", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "c4"))
                .isInstanceOf(GatewayExceptions.RateLimitedException.class);

        verify(metrics).recordRequest(eq(GatewayEngineType.NATIVE), eq("motor-lento"), eq(504), reasonableDuration());
        verify(metrics).recordRequest(eq(GatewayEngineType.NATIVE), eq("motor-lento"), eq(502), reasonableDuration());
        verify(metrics).recordRequest(eq(GatewayEngineType.NATIVE), eq("motor-lento"), eq(503), reasonableDuration());
        verify(metrics).recordRequest(eq(GatewayEngineType.NATIVE), eq("motor-lento"), eq(429), reasonableDuration());
        verify(metrics).recordCircuitState(GatewayEngineType.NATIVE, "motor-lento", SimpleCircuitBreaker.State.CLOSED);
        verify(metrics, times(2)).recordCircuitState(GatewayEngineType.NATIVE, "motor-lento", SimpleCircuitBreaker.State.OPEN);

        // motor-saudavel: 500 (fail=1), 499 (reset=0), 500 (fail=1) -> STILL CLOSED!
        GatewayRoutingService healthyService = new GatewayRoutingService(
                resolver, upstream, metrics, 2, Duration.ofSeconds(10), 1, 10, Duration.ofSeconds(1), 500, new MutableClock());
        assertThat(healthyService.routeEvaluate("NATIVE", "motor-saudavel", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "c1").statusCode()).isEqualTo(500);
        assertThat(healthyService.routeEvaluate("NATIVE", "motor-saudavel", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "c2").statusCode()).isEqualTo(499);
        assertThat(healthyService.routeEvaluate("NATIVE", "motor-saudavel", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "c3").statusCode()).isEqualTo(500);
        assertThat(healthyService.getCircuitState(GatewayEngineType.NATIVE, "motor-saudavel")).isEqualTo(SimpleCircuitBreaker.State.CLOSED);
        // Second consecutive 500 trips OPEN
        assertThat(healthyService.routeEvaluate("NATIVE", "motor-saudavel", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "c4").statusCode()).isEqualTo(500);
        assertThat(healthyService.getCircuitState(GatewayEngineType.NATIVE, "motor-saudavel")).isEqualTo(SimpleCircuitBreaker.State.OPEN);
    }
}
