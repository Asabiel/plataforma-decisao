package com.plataformadecisao.runtime.evaluation.domain.port.in;

import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.SnapshotApplyOutcome;

/**
 * Porta de entrada para ativação atômica de snapshots recebidos por bootstrap ou Kafka.
 */
public interface ApplyPublishedSnapshotUseCase {

    SnapshotApplyOutcome apply(IncomingRuleSnapshot incoming);
}
