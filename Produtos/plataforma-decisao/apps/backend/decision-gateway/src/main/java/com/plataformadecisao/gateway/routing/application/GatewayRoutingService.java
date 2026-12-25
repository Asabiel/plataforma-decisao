package com.plataformadecisao.gateway.routing.application;

import com.plataformadecisao.core.resilience.SimpleCircuitBreaker;
import com.plataformadecisao.core.resilience.SimpleRateLimiter;
import com.plataformadecisao.gateway.routing.domain.exception.GatewayExceptions;
import com.plataformadecisao.gateway.routing.domain.model.GatewayEngineType;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardRequest;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardResponse;
import com.plataformadecisao.gateway.routing.domain.model.GatewayRouteTarget;
import com.plataformadecisao.gateway.routing.domain.port.GatewayMetricsPort;
import com.plataformadecisao.gateway.routing.domain.port.RouteResolverPort;
import com.plataformadecisao.gateway.routing.domain.port.UpstreamEvaluationClientPort;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Orquestração stateless de roteamento com validação RN-001, limite de payload,
 * rate limiter e circuit breaker isolado por (engineType, engineKey) (US-025, RN-026).
 */
public class GatewayRoutingService {

    public static final int MAX_PAYLOAD_BYTES = 65_536;
    private static final Pattern ENGINE_KEY_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$");

    private final RouteResolverPort routeResolver;
    private final UpstreamEvaluationClientPort upstreamClient;
    private final GatewayMetricsPort metricsPort;
    private final int failureThreshold;
    private final Duration openDuration;
    private final int halfOpenMaxCalls;
    private final int rateLimitPerWindow;
    private final Duration rateLimitWindow;
    private final int defaultTimeoutMs;
    private final Clock clock;

    private final ConcurrentHashMap<String, SimpleCircuitBreaker> breakers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, SimpleRateLimiter> limiters = new ConcurrentHashMap<>();

    public GatewayRoutingService(
            RouteResolverPort routeResolver,
            UpstreamEvaluationClientPort upstreamClient,
            GatewayMetricsPort metricsPort,
            int failureThreshold,
            Duration openDuration,
            int halfOpenMaxCalls,
            int rateLimitPerWindow,
            Duration rateLimitWindow,
            int defaultTimeoutMs,
            Clock clock
    ) {
        this.routeResolver = Objects.requireNonNull(routeResolver, "routeResolver é obrigatório");
        this.upstreamClient = Objects.requireNonNull(upstreamClient, "upstreamClient é obrigatório");
        this.metricsPort = Objects.requireNonNull(metricsPort, "metricsPort é obrigatório");
        this.failureThreshold = failureThreshold;
        this.openDuration = openDuration;
        this.halfOpenMaxCalls = halfOpenMaxCalls;
        this.rateLimitPerWindow = rateLimitPerWindow;
        this.rateLimitWindow = rateLimitWindow;
        this.defaultTimeoutMs = defaultTimeoutMs;
        this.clock = Objects.requireNonNull(clock, "clock é obrigatório");
    }

    public GatewayForwardResponse routeEvaluate(
            String rawEngineType,
            String engineKey,
            byte[] body,
            String contentType,
            String correlationId
    ) {
        long startedAt = System.nanoTime();
        GatewayEngineType engineType = parseEngineType(rawEngineType);
        validateEngineKey(engineKey);

        byte[] payload = body == null ? new byte[0] : body;
        if (payload.length > MAX_PAYLOAD_BYTES) {
            metricsPort.recordRequest(engineType, engineKey, 413, System.nanoTime() - startedAt);
            throw new GatewayExceptions.PayloadTooLargeException("Payload excede o limite de " + MAX_PAYLOAD_BYTES + " bytes");
        }

        GatewayRouteTarget target = routeResolver.resolve(engineType, engineKey)
                .orElseThrow(() -> {
                    metricsPort.recordRequest(engineType, engineKey, 404, System.nanoTime() - startedAt);
                    return new GatewayExceptions.RouteNotFoundException(
                            "Rota não configurada para " + engineType + ":" + engineKey);
                });

        String routeKey = target.routeKey();
        SimpleRateLimiter limiter = limiters.computeIfAbsent(routeKey,
                k -> new SimpleRateLimiter(rateLimitPerWindow, rateLimitWindow, clock));
        if (!limiter.tryAcquire()) {
            metricsPort.recordRequest(engineType, engineKey, 429, System.nanoTime() - startedAt);
            throw new GatewayExceptions.RateLimitedException("Limite de taxa excedido para " + routeKey);
        }

        SimpleCircuitBreaker breaker = breakers.computeIfAbsent(routeKey,
                k -> new SimpleCircuitBreaker(failureThreshold, openDuration, halfOpenMaxCalls, clock));
        if (!breaker.allowRequest()) {
            metricsPort.recordCircuitState(engineType, engineKey, breaker.getState());
            metricsPort.recordRequest(engineType, engineKey, 503, System.nanoTime() - startedAt);
            throw new GatewayExceptions.CircuitOpenException("Circuit breaker aberto para " + routeKey);
        }

        GatewayForwardRequest request = new GatewayForwardRequest(
                engineType, engineKey, payload, contentType, correlationId, defaultTimeoutMs);
        try {
            GatewayForwardResponse response = upstreamClient.forward(target, request);
            if (response.statusCode() >= 500) {
                breaker.recordFailure();
            } else {
                breaker.recordSuccess();
            }
            metricsPort.recordCircuitState(engineType, engineKey, breaker.getState());
            metricsPort.recordRequest(engineType, engineKey, response.statusCode(), System.nanoTime() - startedAt);
            return new GatewayForwardResponse(
                    response.statusCode(),
                    response.body(),
                    response.contentType(),
                    routeKey,
                    request.correlationId()
            );
        } catch (GatewayExceptions.GatewayTimeoutException ex) {
            breaker.recordFailure();
            metricsPort.recordCircuitState(engineType, engineKey, breaker.getState());
            metricsPort.recordRequest(engineType, engineKey, 504, System.nanoTime() - startedAt);
            throw ex;
        } catch (GatewayExceptions.UpstreamBadGatewayException ex) {
            breaker.recordFailure();
            metricsPort.recordCircuitState(engineType, engineKey, breaker.getState());
            metricsPort.recordRequest(engineType, engineKey, 502, System.nanoTime() - startedAt);
            throw ex;
        }
    }

    public List<GatewayRouteTarget> listRoutes() {
        return routeResolver.listRoutes();
    }

    public SimpleCircuitBreaker.State getCircuitState(GatewayEngineType engineType, String engineKey) {
        SimpleCircuitBreaker breaker = breakers.get(engineType.name() + ":" + engineKey);
        return breaker == null ? SimpleCircuitBreaker.State.CLOSED : breaker.getState();
    }

    private GatewayEngineType parseEngineType(String rawEngineType) {
        try {
            return GatewayEngineType.parse(rawEngineType);
        } catch (IllegalArgumentException ex) {
            throw new GatewayExceptions.InvalidRequestException(
                    "engineType inválido: '" + rawEngineType + "'. Valores aceitos: NATIVE, APACHE_KIE_DMN");
        }
    }

    private void validateEngineKey(String engineKey) {
        if (engineKey == null || !ENGINE_KEY_PATTERN.matcher(engineKey).matches()) {
            throw new GatewayExceptions.InvalidRequestException(
                    "engineKey inválido; deve estar em kebab-case (3 a 64 caracteres)");
        }
    }
}
