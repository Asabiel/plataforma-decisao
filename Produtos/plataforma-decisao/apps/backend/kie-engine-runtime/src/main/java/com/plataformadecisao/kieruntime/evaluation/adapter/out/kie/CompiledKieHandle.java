package com.plataformadecisao.kieruntime.evaluation.adapter.out.kie;

import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import java.util.Objects;
import org.kie.dmn.api.core.DMNModel;
import org.kie.dmn.api.core.DMNRuntime;

/**
 * Handle imutável de infraestrutura que encapsula o {@link DMNRuntime} e o {@link DMNModel} pré-compilados
 * fora do domínio puro.
 */
record CompiledKieHandle(
    CompiledKieSnapshotMetadata metadata,
    DMNRuntime runtime,
    DMNModel model
) implements CompiledKieSnapshot {

    CompiledKieHandle {
        Objects.requireNonNull(metadata, "metadata é obrigatório.");
        Objects.requireNonNull(runtime, "runtime é obrigatório.");
        Objects.requireNonNull(model, "model é obrigatório.");
    }
}
