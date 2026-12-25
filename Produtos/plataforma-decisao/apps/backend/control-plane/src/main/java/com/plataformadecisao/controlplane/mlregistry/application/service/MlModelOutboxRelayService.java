package com.plataformadecisao.controlplane.mlregistry.application.service;

import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelOutboxEvent;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelEventPublisherPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelOutboxRepositoryPort;
import java.time.Clock;
import java.util.List;

public class MlModelOutboxRelayService {

    private final MlModelOutboxRepositoryPort outboxRepo;
    private final MlModelEventPublisherPort publisher;
    private final Clock clock;

    public MlModelOutboxRelayService(MlModelOutboxRepositoryPort outboxRepo, MlModelEventPublisherPort publisher, Clock clock) {
        this.outboxRepo = outboxRepo;
        this.publisher = publisher;
        this.clock = clock;
    }

    public int relayPending(int limit) {
        List<MlModelOutboxEvent> pending = outboxRepo.findPending(limit);
        int sent = 0;
        for (MlModelOutboxEvent event : pending) {
            try {
                publisher.publish(event);
                outboxRepo.markPublished(event.id(), clock.instant());
                sent++;
            } catch (Exception ex) {
                outboxRepo.markFailed(event.id(), event.attempts() + 1);
            }
        }
        return sent;
    }
}
