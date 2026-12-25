package com.plataformadecisao.runtime.enrichment.application.service;

import com.plataformadecisao.core.enrichment.ConnectorBinding;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.EnrichmentOutcome;
import com.plataformadecisao.core.enrichment.FallbackPolicy;
import com.plataformadecisao.core.resilience.BoundedTtlCache;
import com.plataformadecisao.core.resilience.SimpleCircuitBreaker;
import com.plataformadecisao.runtime.enrichment.domain.exception.EnrichmentUnavailableException;
import com.plataformadecisao.runtime.enrichment.domain.port.ConnectorHttpClientPort;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Enriquecimento pré-avaliação com skip-if-present, cache TTL bounded,
 * circuit breaker isolado por conector e fallback explícito (US-027, RN-028).
 */
public class EnrichmentService {

    public static final int MAX_CACHE_ENTRIES = 10_000;
    public static final EnrichmentService NOOP = new EnrichmentService(null, Clock.systemUTC());

    private final ConnectorHttpClientPort httpClient;
    private final Clock clock;
    private final ConcurrentHashMap<String, ConnectorDefinition> definitions = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<ConnectorBinding> bindings = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, BoundedTtlCache<String, Map<String, Object>>> caches = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, SimpleCircuitBreaker> breakers = new ConcurrentHashMap<>();

    public EnrichmentService(ConnectorHttpClientPort httpClient, Clock clock) {
        this.httpClient = httpClient;
        this.clock = Objects.requireNonNull(clock);
    }

    public void upsertDefinition(ConnectorDefinition definition) {
        Objects.requireNonNull(definition);
        ConnectorDefinition prev = definitions.put(definition.connectorKey(), definition);
        if (prev != null && prev.configVersion() != definition.configVersion()) {
            BoundedTtlCache<String, Map<String, Object>> oldCache = caches.remove(definition.connectorKey());
            if (oldCache != null) {
                oldCache.invalidateAll();
            }
        }
    }

    public void removeDefinition(String connectorKey) {
        definitions.remove(connectorKey);
        caches.remove(connectorKey);
        breakers.remove(connectorKey);
    }

    public void replaceBindings(List<ConnectorBinding> newBindings) {
        bindings.clear();
        if (newBindings != null && !newBindings.isEmpty()) {
            List<ConnectorBinding> sorted = newBindings.stream()
                    .sorted(Comparator.comparingInt(ConnectorBinding::order).thenComparing(ConnectorBinding::connectorKey))
                    .toList();
            bindings.addAll(sorted);
        }
    }

    public EnrichmentOutcome enrich(Map<String, Object> rawInput) {
        if (httpClient == null || bindings.isEmpty()) {
            return new EnrichmentOutcome(rawInput == null ? Map.of() : rawInput, List.of(), false, false, null);
        }
        Map<String, Object> enriched = new LinkedHashMap<>();
        if (rawInput != null) {
            enriched.putAll(rawInput);
        }
        List<String> warnings = new ArrayList<>();
        boolean anyCacheHit = false;
        boolean anyFallback = false;
        String lastKey = null;

        for (ConnectorBinding binding : bindings) {
            if (!binding.enabled()) {
                continue;
            }
            ConnectorDefinition def = definitions.get(binding.connectorKey());
            if (def == null) {
                continue;
            }
            if (allTargetsPresent(enriched, binding.fieldMappings())) {
                continue;
            }
            lastKey = def.connectorKey();
            Map<String, Object> requestPayload = buildRequestPayload(enriched, def.requestMapping());
            String cacheKey = def.connectorKey() + ":" + def.configVersion() + ":" + requestPayload;

            BoundedTtlCache<String, Map<String, Object>> cache = caches.computeIfAbsent(
                    def.connectorKey(),
                    k -> new BoundedTtlCache<>(MAX_CACHE_ENTRIES, Duration.ofSeconds(def.cacheTtlSeconds()), clock)
            );
            Optional<Map<String, Object>> cached = def.cacheTtlSeconds() > 0 ? cache.get(cacheKey) : Optional.empty();
            if (cached.isPresent()) {
                anyCacheHit = true;
                applyMappedFields(enriched, cached.get(), binding.fieldMappings());
                continue;
            }

            SimpleCircuitBreaker breaker = breakers.computeIfAbsent(
                    def.connectorKey(),
                    k -> new SimpleCircuitBreaker(3, Duration.ofSeconds(15), 1, clock)
            );
            if (!breaker.allowRequest()) {
                anyFallback = true;
                handleFailure(def, binding, enriched, warnings, "Circuit breaker aberto para conector " + def.connectorKey());
                continue;
            }

            try {
                Map<String, Object> fetched = httpClient.fetch(def, requestPayload);
                breaker.recordSuccess();
                if (def.cacheTtlSeconds() > 0 && fetched != null) {
                    cache.put(cacheKey, fetched, Duration.ofSeconds(def.cacheTtlSeconds()));
                }
                applyMappedFields(enriched, fetched, binding.fieldMappings());
            } catch (Exception ex) {
                breaker.recordFailure();
                anyFallback = true;
                handleFailure(def, binding, enriched, warnings,
                        "Falha ao consultar conector " + def.connectorKey() + ": " + ex.getMessage());
            }
        }
        return new EnrichmentOutcome(enriched, warnings, anyCacheHit, anyFallback, lastKey);
    }

    private void handleFailure(
            ConnectorDefinition def,
            ConnectorBinding binding,
            Map<String, Object> enriched,
            List<String> warnings,
            String reason
    ) {
        if (def.fallbackPolicy() == FallbackPolicy.FAIL_CLOSED) {
            throw new EnrichmentUnavailableException(reason);
        }
        warnings.add(def.connectorKey() + ":fallback_applied");
        if (def.defaultValues() != null) {
            applyMappedFields(enriched, def.defaultValues(), binding.fieldMappings());
            def.defaultValues().forEach((k, v) -> {
                if (enriched.get(k) == null && v != null) {
                    enriched.put(k, v);
                }
            });
        }
    }

    private boolean allTargetsPresent(Map<String, Object> input, Map<String, String> fieldMappings) {
        if (fieldMappings == null || fieldMappings.isEmpty()) {
            return true;
        }
        for (String target : fieldMappings.values()) {
            if (input.get(target) == null) {
                return false;
            }
        }
        return true;
    }

    private Map<String, Object> buildRequestPayload(Map<String, Object> input, Map<String, String> requestMapping) {
        if (requestMapping == null || requestMapping.isEmpty()) {
            return input;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        requestMapping.forEach((inputField, remoteField) -> {
            if (input.containsKey(inputField)) {
                payload.put(remoteField, input.get(inputField));
            }
        });
        return payload;
    }

    private void applyMappedFields(Map<String, Object> target, Map<String, Object> source, Map<String, String> fieldMappings) {
        if (source == null || source.isEmpty() || fieldMappings == null) {
            return;
        }
        fieldMappings.forEach((remoteField, targetInputField) -> {
            if (target.get(targetInputField) == null && source.containsKey(remoteField)) {
                target.put(targetInputField, source.get(remoteField));
            }
        });
    }
}
