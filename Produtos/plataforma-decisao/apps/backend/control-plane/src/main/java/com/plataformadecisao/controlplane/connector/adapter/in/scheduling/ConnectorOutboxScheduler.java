package com.plataformadecisao.controlplane.connector.adapter.in.scheduling;

import com.plataformadecisao.controlplane.connector.application.service.ConnectorOutboxRelay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.connectors.relay.enabled", havingValue = "true", matchIfMissing = true)
public class ConnectorOutboxScheduler {

    private static final Logger log = LoggerFactory.getLogger(ConnectorOutboxScheduler.class);
    private final ConnectorOutboxRelay relay;

    public ConnectorOutboxScheduler(ConnectorOutboxRelay relay) {
        this.relay = relay;
    }

    @Scheduled(fixedDelayString = "${app.connectors.relay.fixed-delay-ms:15000}")
    public void run() {
        int sent = relay.relayPending();
        if (sent > 0) {
            log.info("ConnectorOutboxScheduler publicou {} evento(s) de conector", sent);
        }
    }
}
