package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import java.time.Instant;

/**
 * Porta de segurança XML, validação estrutural e pré-compilação DMN fora do caminho síncrono (RN-014, RN-015).
 */
public interface KieDmnCompilerPort {

    CompiledKieSnapshot compile(KieDmnSnapshotCandidate candidate, Instant loadedAt);
}
