package com.plataformadecisao.controlplane.experiment.domain.port.out;

import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;

public interface ExperimentPolicyPublisherPort {
    void publish(Experiment experiment, String correlationId);
}
