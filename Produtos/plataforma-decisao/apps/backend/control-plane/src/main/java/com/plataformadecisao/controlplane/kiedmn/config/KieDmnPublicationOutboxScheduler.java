package com.plataformadecisao.controlplane.kiedmn.config;

import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnPublicationOutboxRelay;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Gatilho agendado para reenvio de snapshots DMN pendentes no Embedded Outbox.
 */
@Component
@ConditionalOnProperty(
    prefix = "app.outbox.relay",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true
)
public class KieDmnPublicationOutboxScheduler {

    private final KieDmnPublicationOutboxRelay outboxRelay;

    public KieDmnPublicationOutboxScheduler(KieDmnPublicationOutboxRelay outboxRelay) {
        this.outboxRelay = outboxRelay;
    }

    @Scheduled(fixedDelayString = "${app.outbox.relay.fixed-delay-ms:15000}")
    public void runRelay() {
        outboxRelay.relayPending();
    }
}
