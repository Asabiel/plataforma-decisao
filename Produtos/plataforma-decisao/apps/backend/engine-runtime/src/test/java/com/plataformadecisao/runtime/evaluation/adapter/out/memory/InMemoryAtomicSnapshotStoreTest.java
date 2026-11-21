package com.plataformadecisao.runtime.evaluation.adapter.out.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class InMemoryAtomicSnapshotStoreTest {

    @Test
    void shouldStartEmptyAndApplyStrictlyMonotonicSnapshots() {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();

        assertThat(store.current()).isEmpty();
        assertThat(store.containsEventId(null)).isFalse();
        assertThat(store.containsEventId("evt-1")).isFalse();

        assertThat(store.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(1), "evt-1")).isTrue();
        assertThat(store.current()).isPresent().get().extracting("versionNumber").isEqualTo(1);
        assertThat(store.containsEventId("evt-1")).isTrue();

        assertThat(store.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(3), null)).isTrue();
        assertThat(store.current()).get().extracting("versionNumber").isEqualTo(3);

        assertThat(store.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(2), "evt-2")).isFalse();
        assertThat(store.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(3), "evt-3")).isFalse();
        assertThat(store.containsEventId("evt-2")).isFalse();
        assertThat(store.current()).get().extracting("versionNumber").isEqualTo(3);
    }

    @Test
    void shouldEvictLeastRecentlyUsedEventsBeyondCapacity() {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore(2);

        store.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(1), "evt-1");
        store.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(2), "evt-2");
        store.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(3), "evt-3");

        assertThat(store.containsEventId("evt-1")).isFalse();
        assertThat(store.containsEventId("evt-2")).isTrue();
        assertThat(store.containsEventId("evt-3")).isTrue();

        assertThatThrownBy(() -> new InMemoryAtomicSnapshotStore(0))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldMaintainHighestVersionUnderConcurrentUpdates() throws Exception {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int version = 1; version <= 50; version++) {
            int currentVersion = version;
            tasks.add(() -> store.tryApplyMonotonic(
                RuntimeTestFixtures.activeCreditSnapshot(currentVersion),
                "evt-" + currentVersion
            ));
        }

        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Future<Boolean>> futures = executor.invokeAll(tasks);
            for (Future<Boolean> future : futures) {
                future.get();
            }
        }

        assertThat(store.current()).isPresent().get().extracting("versionNumber").isEqualTo(50);
    }
}
