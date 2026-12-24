package com.plataformadecisao.kieruntime.evaluation.config;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.ApplyKieSnapshotUseCase;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieSnapshotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.ControlPlaneKieSnapshotClientPort;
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
 * Orquestra o bootstrap inicial buscando {@code GET /api/v1/kie-engines/{engineKey}/versions/latest}
 * com retentativa assíncrona caso o Control Plane esteja temporariamente offline (RN-008).
 */
@Component
public class KieRuntimeStartupBootstrap {

    private static final Logger log = LoggerFactory.getLogger(KieRuntimeStartupBootstrap.class);

    private final KieRuntimeIdentity identity;
    private final ControlPlaneKieSnapshotClientPort bootstrapClient;
    private final ApplyKieSnapshotUseCase applySnapshotUseCase;
    private final CompiledKieSnapshotStorePort snapshotStore;
    private final boolean enabled;
    private final long retryBackoffMs;
    private final AtomicBoolean bootstrapCompleted = new AtomicBoolean(false);
    private final AtomicBoolean retryScheduled = new AtomicBoolean(false);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "kie-runtime-bootstrap-retry");
        thread.setDaemon(true);
        return thread;
    });

    public KieRuntimeStartupBootstrap(
        KieRuntimeIdentity identity,
        ControlPlaneKieSnapshotClientPort bootstrapClient,
        ApplyKieSnapshotUseCase applySnapshotUseCase,
        CompiledKieSnapshotStorePort snapshotStore,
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
        attemptBootstrap();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        attemptBootstrap();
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
            Optional<KieDmnSnapshotCandidate> latest = bootstrapClient.fetchLatestSnapshot(identity.configuredEngineKey());
            latest.ifPresent(applySnapshotUseCase::apply);
            bootstrapCompleted.set(true);
            if (latest.isEmpty()) {
                log.info(
                    "Bootstrap DMN concluído sem versão publicada ainda para engineKey={} (instanceId={}).",
                    identity.configuredEngineKey().value(),
                    identity.instanceId()
                );
            }
            return true;
        } catch (RuntimeException ex) {
            log.warn(
                "Control Plane indisponível durante bootstrap DMN de engineKey={} (nova tentativa em {} ms): {}",
                identity.configuredEngineKey().value(),
                retryBackoffMs,
                ex.getMessage()
            );
            scheduleRetry();
            return false;
        }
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
