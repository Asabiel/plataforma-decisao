package com.plataformadecisao.controlplane.publication.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita o agendamento periódico do relay de Embedded Outbox quando configurado.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
    prefix = "app.outbox.relay",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true
)
public class PublicationSchedulingConfig {
}
