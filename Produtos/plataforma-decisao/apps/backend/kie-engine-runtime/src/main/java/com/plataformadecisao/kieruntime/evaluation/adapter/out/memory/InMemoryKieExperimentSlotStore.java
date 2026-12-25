package com.plataformadecisao.kieruntime.evaluation.adapter.out.memory;

import com.plataformadecisao.kieruntime.evaluation.domain.model.ActiveKieExperimentSlot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExperimentSlotStorePort;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

@Component
public class InMemoryKieExperimentSlotStore implements KieExperimentSlotStorePort {

    private final AtomicReference<ActiveKieExperimentSlot> slot = new AtomicReference<>();
    private final AtomicLong lastPolicyVersion = new AtomicLong(0L);
    private final Map<Integer, CompiledKieSnapshot> cachedVersions = new ConcurrentHashMap<>();
    private final Map<String, Boolean> processedEvents = Collections.synchronizedMap(
        new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > 500;
            }
        }
    );

    @Override
    public Optional<ActiveKieExperimentSlot> activeSlot() {
        return Optional.ofNullable(slot.get());
    }

    @Override
    public Optional<CompiledKieSnapshot> findCachedVersion(int versionNumber) {
        return Optional.ofNullable(cachedVersions.get(versionNumber));
    }

    @Override
    public boolean containsExperimentEventId(String eventId) {
        return eventId != null && processedEvents.containsKey(eventId);
    }

    @Override
    public synchronized boolean tryApplySlot(ActiveKieExperimentSlot candidate, String eventId) {
        if (candidate.policy().policyVersion() < lastPolicyVersion.get()) {
            return false;
        }
        cachedVersions.clear();
        cachedVersions.put(candidate.championSnapshot().metadata().versionNumber(), candidate.championSnapshot());
        cachedVersions.put(candidate.challengerSnapshot().metadata().versionNumber(), candidate.challengerSnapshot());
        slot.set(candidate);
        lastPolicyVersion.set(candidate.policy().policyVersion());
        if (eventId != null) {
            processedEvents.put(eventId, Boolean.TRUE);
        }
        return true;
    }

    @Override
    public synchronized boolean clearSlotIfNewer(long policyVersion, String eventId) {
        if (policyVersion < lastPolicyVersion.get()) {
            return false;
        }
        slot.set(null);
        cachedVersions.clear();
        lastPolicyVersion.set(policyVersion);
        if (eventId != null) {
            processedEvents.put(eventId, Boolean.TRUE);
        }
        return true;
    }
}
