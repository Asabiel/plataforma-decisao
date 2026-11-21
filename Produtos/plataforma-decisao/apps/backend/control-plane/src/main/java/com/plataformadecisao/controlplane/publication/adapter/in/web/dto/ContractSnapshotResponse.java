package com.plataformadecisao.controlplane.publication.adapter.in.web.dto;

import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.InputFieldResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.OutputFieldResponse;
import java.util.List;

/**
 * Representação REST/Kafka do contrato de entrada e saída congelado no momento da publicação.
 */
public record ContractSnapshotResponse(
    List<InputFieldResponse> inputFields,
    List<OutputFieldResponse> outputFields
) {
}
