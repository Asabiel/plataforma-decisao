package com.plataformadecisao.core.ml;

import java.util.Map;

/**
 * Contrato puro para inferência determinística de modelos preditivos em memória (US-028, RN-029).
 */
public interface MlInferenceEngine {

    MlModelFormat format();

    Map<String, Object> predict(Map<String, Object> inputs);
}
