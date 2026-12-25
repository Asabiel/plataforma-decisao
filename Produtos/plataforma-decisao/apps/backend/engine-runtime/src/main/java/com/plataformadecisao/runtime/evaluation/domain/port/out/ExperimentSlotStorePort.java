package com.plataformadecisao.runtime.evaluation.domain.port.out;

import com.plataformadecisao.runtime.evaluation.domain.model.ActiveExperimentSlot;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import java.util.Optional;

/**
 * Armazenamento dual-snapshot lock-free em memória para experimentos Shadow Mode e Champion/Challenger (US-022).
 */
public interface ExperimentSlotStorePort {

    ExperimentSlotStorePort NOOP = new ExperimentSlotStorePort() {
        @Override public Optional<ActiveExperimentSlot> activeSlot() { return Optional.empty(); }
        @Override public Optional<ActiveRuleSnapshot> findCachedVersion(int versionNumber) { return Optional.empty(); }
        @Override public boolean containsExperimentEventId(String eventId) { return false; }
        @Override public boolean tryApplySlot(ActiveExperimentSlot slot, String eventId) { return false; }
        @Override public boolean clearSlotIfNewer(long policyVersion, String eventId) { return false; }
    };

    Optional<ActiveExperimentSlot> activeSlot();
    Optional<ActiveRuleSnapshot> findCachedVersion(int versionNumber);
    boolean containsExperimentEventId(String eventId);
    boolean tryApplySlot(ActiveExperimentSlot slot, String eventId);
    boolean clearSlotIfNewer(long policyVersion, String eventId);
}
