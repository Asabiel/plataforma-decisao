package com.plataformadecisao.runtime.evaluation.adapter.out.memory;

import com.plataformadecisao.runtime.evaluation.domain.model.ActiveExperimentSlot;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExperimentSlotStorePort;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

@Component
public class InMemoryExperimentSlotStore implements ExperimentSlotStorePort {

    private final AtomicReference<ActiveExperimentSlot> slot = new AtomicReference<>();
    private final AtomicLong lastPolicyVersion = new AtomicLong(0L);
    private final Map<Integer, ActiveRuleSnapshot> cachedVersions = new ConcurrentHashMap<>();
    private final Map<String, Boolean> processedEvents = Collections.synchronizedMap(
        new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > 500;
            }
        }
    );

    @Override
    public Optional<ActiveExperimentSlot> activeSlot() {
        return Optional.ofNullable(slot.get());
    }

    @Override
    public Optional<ActiveRuleSnapshot> findCachedVersion(int versionNumber) {
        return Optional.ofNullable(cachedVersions.get(versionNumber));
    }

    @Override
    public boolean containsExperimentEventId(String eventId) {
        return eventId != null && processedEvents.containsKey(eventId);
    }

    @Override
    public synchronized boolean tryApplySlot(ActiveExperimentSlot candidate, String eventId) {
        if (candidate.policy().policyVersion() < lastPolicyVersion.get()) {
            return false;
        }
        cachedVersions.clear();
        cachedVersions.put(candidate.championSnapshot().versionNumber(), candidate.championSnapshot());
        cachedVersions.put(candidate.challengerSnapshot().versionNumber(), candidate.challengerSnapshot());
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
