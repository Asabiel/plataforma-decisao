package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.kieruntime.evaluation.domain.model.ActiveKieExperimentSlot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import java.util.Optional;

public interface KieExperimentSlotStorePort {
    KieExperimentSlotStorePort NOOP = new KieExperimentSlotStorePort() {
        @Override public Optional<ActiveKieExperimentSlot> activeSlot() { return Optional.empty(); }
        @Override public Optional<CompiledKieSnapshot> findCachedVersion(int versionNumber) { return Optional.empty(); }
        @Override public boolean containsExperimentEventId(String eventId) { return false; }
        @Override public boolean tryApplySlot(ActiveKieExperimentSlot slot, String eventId) { return false; }
        @Override public boolean clearSlotIfNewer(long policyVersion, String eventId) { return false; }
    };
    Optional<ActiveKieExperimentSlot> activeSlot();
    Optional<CompiledKieSnapshot> findCachedVersion(int versionNumber);
    boolean containsExperimentEventId(String eventId);
    boolean tryApplySlot(ActiveKieExperimentSlot slot, String eventId);
    boolean clearSlotIfNewer(long policyVersion, String eventId);
}
