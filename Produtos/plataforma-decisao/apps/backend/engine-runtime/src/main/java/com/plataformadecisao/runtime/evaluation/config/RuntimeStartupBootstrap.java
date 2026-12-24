package com.plataformadecisao.runtime.evaluation.config;

import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.port.in.ApplyPublishedSnapshotUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.BootstrapSnapshotClientPort;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.event.ConsumerStartedEvent;
import org.springframework.stereotype.Component;

/**
 * Orquestra o bootstrap inicial buscando {@code GET /versions/latest} após o consumer Kafka iniciar
 * (ou no boot pronto), tolerando Control Plane temporariamente offline com retentativa em segundo plano (RN-008).
 */
@Component
public class RuntimeStartupBootstrap {

    private static final Logger log = LoggerFactory.getLogger(RuntimeStartupBootstrap.class);

    private final RuntimeIdentity identity;
    private final BootstrapSnapshotClientPort bootstrapClient;
    private final ApplyPublishedSnapshotUseCase applySnapshotUseCase;
    private final ActiveSnapshotStorePort snapshotStore;
    private final boolean enabled;
    private final long retryBackoffMs;
    private final AtomicBoolean bootstrapCompleted = new AtomicBoolean(false);
    private final AtomicBoolean retryScheduled = new AtomicBoolean(false);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "runtime-bootstrap-retry");
        thread.setDaemon(true);
        return thread;
    });

    public RuntimeStartupBootstrap(
        RuntimeIdentity identity,
        BootstrapSnapshotClientPort bootstrapClient,
        ApplyPublishedSnapshotUseCase applySnapshotUseCase,
        ActiveSnapshotStorePort snapshotStore,
        @Value("${app.bootstrap.enabled:true}") boolean enabled,
        @Value("${app.bootstrap.retry-backoff-ms:5000}") long retryBackoffMs
    ) {
        this.identity = identity;
        this.bootstrapClient = bootstrapClient;
        this.applySnapshotUseCase = applySnapshotUseCase;
        this.snapshotStore = snapshotStore;
        this.enabled = enabled;
        this.retryBackoffMs = Math.max(100L, retryBackoffMs);
    }

    @EventListener(ConsumerStartedEvent.class)
    public void onKafkaConsumerStarted() {
        triggerBootstrap();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        triggerBootstrap();
    }

    public boolean isBootstrapCompleted() {
        return !enabled || bootstrapCompleted.get();
    }

    public synchronized boolean attemptBootstrap() {
        if (!enabled || bootstrapCompleted.get()) {
            return true;
        }
        if (snapshotStore.current().isPresent()) {
            bootstrapCompleted.set(true);
            return true;
        }
        try {
            Optional<IncomingRuleSnapshot> latest = bootstrapClient.fetchLatestSnapshot(identity.configuredEngineKey());
            latest.ifPresent(applySnapshotUseCase::apply);
            bootstrapCompleted.set(true);
            if (latest.isEmpty()) {
                log.info(
                    "Bootstrap concluído sem versão publicada ainda para engineKey={} (instanceId={}).",
                    identity.configuredEngineKey().value(),
                    identity.instanceId()
                );
            }
            return true;
        } catch (RuntimeException ex) {
            log.warn(
                "Control Plane indisponível durante bootstrap de engineKey={} (nova tentativa em {} ms): {}",
                identity.configuredEngineKey().value(),
                retryBackoffMs,
                ex.getMessage()
            );
            scheduleRetry();
            return false;
        }
    }

    private void triggerBootstrap() {
        attemptBootstrap();
    }

    private void scheduleRetry() {
        if (bootstrapCompleted.get() || scheduler.isShutdown()) {
            return;
        }
        if (retryScheduled.compareAndSet(false, true)) {
            scheduler.schedule(() -> {
                retryScheduled.set(false);
                attemptBootstrap();
            }, retryBackoffMs, TimeUnit.MILLISECONDS);
        }
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
    }
}
