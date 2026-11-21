package com.plataformadecisao.runtime.evaluation.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.adapter.out.memory.InMemoryAtomicSnapshotStore;
import com.plataformadecisao.runtime.evaluation.application.service.SnapshotLifecycleService;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.port.out.BootstrapSnapshotClientPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.SnapshotActivatedHookPort;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RuntimeStartupBootstrapTest {

    private RuntimeIdentity identity;
    private InMemoryAtomicSnapshotStore snapshotStore;
    private SnapshotLifecycleService lifecycleService;
    private RuntimeStartupBootstrap bootstrap;

    @BeforeEach
    void setUp() {
        this.identity = RuntimeTestFixtures.creditIdentity();
        this.snapshotStore = new InMemoryAtomicSnapshotStore();
        this.lifecycleService = new SnapshotLifecycleService(
            identity,
            snapshotStore,
            SnapshotActivatedHookPort.NOOP,
            RuntimeMetricsPort.NOOP,
            Clock.fixed(RuntimeTestFixtures.FIXED_LOADED_AT, ZoneOffset.UTC)
        );
    }

    @AfterEach
    void tearDown() {
        if (bootstrap != null) {
            bootstrap.shutdown();
        }
    }

    @Test
    void shouldLoadLatestSnapshotOnceWhenControlPlaneReturns200() {
        AtomicInteger calls = new AtomicInteger(0);
        IncomingRuleSnapshot v3 = RuntimeTestFixtures.incomingCreditSnapshot(
            null, "elegibilidade-credito", 3, 700, new BigDecimal("15000")
        );
        BootstrapSnapshotClientPort client = key -> {
            calls.incrementAndGet();
            return Optional.of(v3);
        };
        this.bootstrap = new RuntimeStartupBootstrap(identity, client, lifecycleService, snapshotStore, true, 100L);

        assertThat(bootstrap.attemptBootstrap()).isTrue();
        bootstrap.onKafkaConsumerStarted();
        bootstrap.onApplicationReady();

        assertThat(calls.get()).isEqualTo(1);
        assertThat(snapshotStore.current()).isPresent().get().extracting("versionNumber").isEqualTo(3);
    }

    @Test
    void shouldCompleteHealthyWithoutErrorWhenControlPlaneReturns404() {
        AtomicInteger calls = new AtomicInteger(0);
        BootstrapSnapshotClientPort client = key -> {
            calls.incrementAndGet();
            return Optional.empty();
        };
        this.bootstrap = new RuntimeStartupBootstrap(identity, client, lifecycleService, snapshotStore, true, 100L);

        assertThat(bootstrap.attemptBootstrap()).isTrue();
        assertThat(calls.get()).isEqualTo(1);
        assertThat(snapshotStore.current()).isEmpty();
    }

    @Test
    void shouldScheduleRetryWhenControlPlaneOfflineAndRecoverAutomatically() {
        AtomicBoolean controlPlaneAvailable = new AtomicBoolean(false);
        AtomicInteger calls = new AtomicInteger(0);
        IncomingRuleSnapshot v1 = RuntimeTestFixtures.incomingCreditSnapshot(
            null, "elegibilidade-credito", 1, 680, new BigDecimal("8000")
        );
        BootstrapSnapshotClientPort client = key -> {
            int attempt = calls.incrementAndGet();
            if (!controlPlaneAvailable.get()) {
                throw new IllegalStateException("Connection refused attempt=" + attempt);
            }
            return Optional.of(v1);
        };
        this.bootstrap = new RuntimeStartupBootstrap(identity, client, lifecycleService, snapshotStore, true, 100L);

        assertThat(bootstrap.attemptBootstrap()).isFalse();
        controlPlaneAvailable.set(true);

        await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
            assertThat(snapshotStore.current()).isPresent();
            assertThat(snapshotStore.current().get().versionNumber()).isEqualTo(1);
        });
        assertThat(calls.get()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void shouldSkipHttpFetchIfSnapshotWasAlreadyLoadedViaKafkaOrDisabled() {
        AtomicInteger calls = new AtomicInteger(0);
        BootstrapSnapshotClientPort client = key -> {
            calls.incrementAndGet();
            return Optional.empty();
        };
        snapshotStore.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(5), "evt-kafka-5");
        this.bootstrap = new RuntimeStartupBootstrap(identity, client, lifecycleService, snapshotStore, true, 100L);
        assertThat(bootstrap.attemptBootstrap()).isTrue();
        assertThat(calls.get()).isZero();

        InMemoryAtomicSnapshotStore emptyStore = new InMemoryAtomicSnapshotStore();
        RuntimeStartupBootstrap disabled = new RuntimeStartupBootstrap(
            identity, client, lifecycleService, emptyStore, false, 100L
        );
        try {
            assertThat(disabled.attemptBootstrap()).isTrue();
            assertThat(calls.get()).isZero();
        } finally {
            disabled.shutdown();
        }
    }
}
