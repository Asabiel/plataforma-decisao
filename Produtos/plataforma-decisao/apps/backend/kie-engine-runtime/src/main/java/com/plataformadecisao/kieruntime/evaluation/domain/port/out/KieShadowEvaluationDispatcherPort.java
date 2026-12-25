package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import java.util.List;
import java.util.Map;

public interface KieShadowEvaluationDispatcherPort {
    KieShadowEvaluationDispatcherPort NOOP = (p, ch, cl, in, dn, id, out, err, ms) -> {};

    void dispatch(
        ExperimentPolicy policy,
        CompiledKieSnapshot championSnapshot,
        CompiledKieSnapshot challengerSnapshot,
        Map<String, Object> rawInput,
        List<String> decisionNames,
        String decisionId,
        Map<String, Object> championOutputs,
        boolean championHasErrors,
        double championTimeMs
    );
}
