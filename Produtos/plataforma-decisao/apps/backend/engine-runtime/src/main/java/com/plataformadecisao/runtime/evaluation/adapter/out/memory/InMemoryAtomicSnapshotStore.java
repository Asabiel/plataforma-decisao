package com.plataformadecisao.runtime.evaluation.adapter.out.memory;

import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/**
 * Armazenamento lock-free em memória baseado em {@link AtomicReference} para leitura sem bloqueio em avaliações,
 * combinado com cache LRU thread-safe das últimas 1.000 chaves {@code eventId} processadas.
 */
@Component
public class InMemoryAtomicSnapshotStore implements ActiveSnapshotStorePort {

    public static final int DEFAULT_MAX_EVENT_CACHE_SIZE = 1000;

    private final AtomicReference<ActiveRuleSnapshot> activeSnapshot = new AtomicReference<>();
    private final Map<String, Boolean> processedEvents;

    public InMemoryAtomicSnapshotStore() {
        this(DEFAULT_MAX_EVENT_CACHE_SIZE);
    }

    public InMemoryAtomicSnapshotStore(int maxEventCacheSize) {
        if (maxEventCacheSize < 1) {
            throw new IllegalArgumentException("maxEventCacheSize deve ser >= 1.");
        }
        this.processedEvents = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > maxEventCacheSize;
                }
            }
        );
    }

    @Override
    public Optional<ActiveRuleSnapshot> current() {
        return Optional.ofNullable(activeSnapshot.get());
    }

    @Override
    public boolean containsEventId(String eventId) {
        if (eventId == null) {
            return false;
        }
        return processedEvents.containsKey(eventId);
    }

    @Override
    public boolean tryApplyMonotonic(ActiveRuleSnapshot candidate, String eventId) {
        for (;;) {
            ActiveRuleSnapshot current = activeSnapshot.get();
            if (current != null && candidate.versionNumber() <= current.versionNumber()) {
                return false;
            }
            if (activeSnapshot.compareAndSet(current, candidate)) {
                if (eventId != null) {
                    processedEvents.put(eventId, Boolean.TRUE);
                }
                return true;
            }
        }
    }
}
