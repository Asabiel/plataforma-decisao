package com.plataformadecisao.kieruntime.evaluation.adapter.out.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import java.util.List;
import org.junit.jupiter.api.Test;

class InMemoryAtomicKieSnapshotStoreTest {

    private static CompiledKieSnapshot snapshot(int version) {
        CompiledKieSnapshotMetadata meta = new CompiledKieSnapshotMetadata(
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            KieRuntimeIdentity.ENGINE_TYPE,
            version,
            "sha-" + version,
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            List.of("DecisaoFinal"),
            10.0,
            KieRuntimeTestFixtures.NOW
        );
        return () -> meta;
    }

    @Test
    void deveAplicarMonotonicamenteEExecutarEvictionLru() {
        InMemoryAtomicKieSnapshotStore store = new InMemoryAtomicKieSnapshotStore(2);

        assertThat(store.current()).isEmpty();
        assertThat(store.containsEventId(null)).isFalse();
        assertThat(store.tryApplyMonotonic(snapshot(1), "evt-1")).isTrue();
        assertThat(store.containsEventId("evt-1")).isTrue();
        assertThat(store.tryApplyMonotonic(snapshot(1), "evt-1-dup")).isFalse();
        assertThat(store.tryApplyMonotonic(snapshot(2), "evt-2")).isTrue();
        assertThat(store.tryApplyMonotonic(snapshot(3), "evt-3")).isTrue();

        assertThat(store.containsEventId("evt-1")).isFalse();
        assertThat(store.containsEventId("evt-2")).isTrue();
        assertThat(store.containsEventId("evt-3")).isTrue();
        assertThat(store.current()).isPresent();
        assertThat(store.current().get().metadata().versionNumber()).isEqualTo(3);

        assertThat(store.tryApplyMonotonic(snapshot(4), null)).isTrue();
        assertThat(store.current().get().metadata().versionNumber()).isEqualTo(4);
    }

    @Test
    void deveRejeitarTamanhoDeCacheInvalido() {
        assertThatThrownBy(() -> new InMemoryAtomicKieSnapshotStore(0))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
