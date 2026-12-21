package com.plataformadecisao.kieruntime.evaluation.domain.port.in;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.model.SnapshotApplyResult;

/**
 * Caso de uso de validação, pré-compilação e ativação atômica de um snapshot DMN candidato.
 */
public interface ApplyKieSnapshotUseCase {

    SnapshotApplyResult apply(KieDmnSnapshotCandidate candidate);
}
