package com.plataformadecisao.controlplane.analytics.config;

import com.plataformadecisao.controlplane.analytics.application.service.AnalyticsIngestionService;
import com.plataformadecisao.controlplane.analytics.application.service.AnalyticsQueryService;
import com.plataformadecisao.controlplane.analytics.application.service.DriftDetectionService;
import com.plataformadecisao.controlplane.analytics.domain.port.AnalyticsRollupRepositoryPort;
import com.plataformadecisao.controlplane.analytics.domain.port.DriftAlertRepositoryPort;
import com.plataformadecisao.controlplane.analytics.domain.port.EngineAnalyticsMetadataPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AnalyticsBeanConfig {

    @Bean
    AnalyticsIngestionService analyticsIngestionService(AnalyticsRollupRepositoryPort rollupRepository) {
        return new AnalyticsIngestionService(rollupRepository);
    }

    @Bean
    AnalyticsQueryService analyticsQueryService(
            AnalyticsRollupRepositoryPort rollupRepository,
            DriftAlertRepositoryPort driftAlertRepository,
            EngineAnalyticsMetadataPort metadataPort,
            ObjectProvider<Clock> clockProvider
    ) {
        return new AnalyticsQueryService(
                rollupRepository, driftAlertRepository, metadataPort, clockProvider.getIfAvailable(Clock::systemUTC));
    }

    @Bean
    DriftDetectionService driftDetectionService(
            AnalyticsRollupRepositoryPort rollupRepository,
            DriftAlertRepositoryPort driftAlertRepository,
            EngineAnalyticsMetadataPort metadataPort,
            ObjectProvider<Clock> clockProvider
    ) {
        return new DriftDetectionService(
                rollupRepository, driftAlertRepository, metadataPort, clockProvider.getIfAvailable(Clock::systemUTC));
    }
}
