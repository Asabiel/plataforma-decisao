package com.plataformadecisao.gateway.infrastructure;

import com.plataformadecisao.gateway.routing.adapter.out.http.JdkHttpUpstreamClientAdapter;
import com.plataformadecisao.gateway.routing.adapter.out.metrics.MicrometerGatewayMetricsAdapter;
import com.plataformadecisao.gateway.routing.adapter.out.routing.CompositeRouteResolverAdapter;
import com.plataformadecisao.gateway.routing.application.GatewayRoutingService;
import com.plataformadecisao.gateway.routing.domain.port.GatewayMetricsPort;
import com.plataformadecisao.gateway.routing.domain.port.RouteResolverPort;
import com.plataformadecisao.gateway.routing.domain.port.UpstreamEvaluationClientPort;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Duration;

@Configuration
public class GatewayBeanConfig {

    @Bean
    RouteResolverPort routeResolverPort(GatewayProperties properties) {
        return new CompositeRouteResolverAdapter(properties);
    }

    @Bean
    UpstreamEvaluationClientPort upstreamEvaluationClientPort() {
        return new JdkHttpUpstreamClientAdapter();
    }

    @Bean
    GatewayMetricsPort gatewayMetricsPort(MeterRegistry meterRegistry) {
        return new MicrometerGatewayMetricsAdapter(meterRegistry);
    }

    @Bean
    GatewayRoutingService gatewayRoutingService(
            RouteResolverPort routeResolver,
            UpstreamEvaluationClientPort upstreamClient,
            GatewayMetricsPort metricsPort,
            GatewayProperties properties
    ) {
        return new GatewayRoutingService(
                routeResolver,
                upstreamClient,
                metricsPort,
                properties.circuitBreakerFailureThreshold(),
                Duration.ofSeconds(properties.circuitBreakerOpenSeconds()),
                properties.circuitBreakerHalfOpenCalls(),
                properties.rateLimitRequestsPerSecond(),
                Duration.ofSeconds(1),
                properties.timeoutMs(),
                Clock.systemUTC()
        );
    }
}
