package com.plataformadecisao.gateway.routing.adapter.out.metrics;

import com.plataformadecisao.core.resilience.SimpleCircuitBreaker;
import com.plataformadecisao.gateway.routing.domain.model.GatewayEngineType;
import com.plataformadecisao.gateway.routing.domain.port.GatewayMetricsPort;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class MicrometerGatewayMetricsAdapter implements GatewayMetricsPort {

    private final MeterRegistry meterRegistry;
    private final ConcurrentHashMap<String, AtomicInteger> circuitGauges = new ConcurrentHashMap<>();

    public MicrometerGatewayMetricsAdapter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void recordRequest(GatewayEngineType engineType, String engineKey, int statusCode, long durationNanos) {
        Tags tags = Tags.of(
                "engineType", engineType.name(),
                "engineKey", engineKey,
                "status", String.valueOf(statusCode)
        );
        Counter.builder("plataforma_decisao_gateway_requests_total")
                .tags(tags)
                .register(meterRegistry)
                .increment();
        Timer.builder("plataforma_decisao_gateway_duration_seconds")
                .tags("engineType", engineType.name(), "engineKey", engineKey)
                .register(meterRegistry)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    @Override
    public void recordCircuitState(GatewayEngineType engineType, String engineKey, SimpleCircuitBreaker.State state) {
        String key = engineType.name() + ":" + engineKey;
        AtomicInteger gauge = circuitGauges.computeIfAbsent(key, k -> {
            AtomicInteger holder = new AtomicInteger(0);
            meterRegistry.gauge("plataforma_decisao_gateway_circuit_state",
                    Tags.of("engineType", engineType.name(), "engineKey", engineKey),
                    holder);
            return holder;
        });
        int value = switch (state) {
            case CLOSED -> 0;
            case HALF_OPEN -> 1;
            case OPEN -> 2;
        };
        gauge.set(value);
    }
}
