package com.plataformadecisao.kieruntime.evaluation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades tipadas do {@code kie-engine-runtime}.
 */
@ConfigurationProperties(prefix = "app")
public record KieRuntimeProperties(
    Runtime runtime,
    ControlPlane controlPlane,
    Bootstrap bootstrap,
    Kafka kafka
) {

    public record Runtime(String engineKey, String instanceId) {
    }

    public record ControlPlane(String url, int connectTimeoutMs, int readTimeoutMs) {
    }

    public record Bootstrap(boolean enabled, long retryBackoffMs) {
    }

    public record Kafka(Topics topics, Consumer consumer) {
    }

    public record Topics(String kieRulesPublished, String kieRulesPublishedDlt) {
    }

    public record Consumer(boolean autoStartup, String groupPrefix, Retry retry) {
    }

    public record Retry(long initialIntervalMs, double multiplier, int maxAttempts) {
    }
}
