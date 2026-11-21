package com.plataformadecisao.controlplane.publication.config;

import com.plataformadecisao.controlplane.publication.application.service.RulePublicationOutboxRelay;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Gatilho agendado para reenvio de snapshots pendentes no Embedded Outbox.
 */
@Component
@ConditionalOnProperty(
    prefix = "app.outbox.relay",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true
)
public class PublicationOutboxScheduler {

    private final RulePublicationOutboxRelay outboxRelay;

    public PublicationOutboxScheduler(RulePublicationOutboxRelay outboxRelay) {
        this.outboxRelay = outboxRelay;
    }

    @Scheduled(fixedDelayString = "${app.outbox.relay.fixed-delay-ms:15000}")
    public void runRelay() {
        outboxRelay.relayPending();
    }
}
