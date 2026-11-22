package com.plataformadecisao.controlplane.kiedmn.adapter.out.kie;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnRuntimeStatus;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnRuntimeProbePort;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.kie.api.io.Resource;
import org.kie.api.io.ResourceType;
import org.kie.dmn.api.core.DMNContext;
import org.kie.dmn.api.core.DMNDecisionResult;
import org.kie.dmn.api.core.DMNModel;
import org.kie.dmn.api.core.DMNResult;
import org.kie.dmn.api.core.DMNRuntime;
import org.kie.dmn.core.internal.utils.DMNRuntimeBuilder;
import org.kie.internal.io.ResourceFactory;
import org.springframework.stereotype.Component;

/**
 * Adapter de infraestrutura que valida a compatibilidade e prontidão do motor Apache KIE DMN
 * embarcado ({@code org.kie:kie-dmn-core}) na JVM e stack da plataforma.
 */
@Component
public class KieDmnRuntimeProbeAdapter implements KieDmnRuntimeProbePort {

    static final String PROBE_NAMESPACE = "https://plataforma-decisao.local/dmn/probe";
    static final String PROBE_MODEL_NAME = "compat-probe-credit";
    static final String PROBE_DECISION_NAME = "Classificacao";

    private static final String PROBE_DMN_XML = """
        <?xml version="1.0" encoding="UTF-8"?>
        <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                         xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                         xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
                         id="_probe_definitions"
                         name="%s"
                         namespace="%s"
                         expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
                         typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
          <dmn:inputData id="_input_score" name="score">
            <dmn:variable id="_var_score" name="score" typeRef="number"/>
          </dmn:inputData>
          <dmn:decision id="_dec_classificacao" name="%s">
            <dmn:variable id="_var_classificacao" name="%s" typeRef="string"/>
            <dmn:informationRequirement id="_ir_score">
              <dmn:requiredInput href="#_input_score"/>
            </dmn:informationRequirement>
            <dmn:decisionTable id="_dt_classificacao" hitPolicy="FIRST" outputLabel="%s">
              <dmn:input id="_col_score">
                <dmn:inputExpression id="_ie_score" typeRef="number">
                  <dmn:text>score</dmn:text>
                </dmn:inputExpression>
              </dmn:input>
              <dmn:output id="_col_out" typeRef="string"/>
              <dmn:rule id="_rule_1">
                <dmn:inputEntry id="_in_1"><dmn:text>&gt;= 700</dmn:text></dmn:inputEntry>
                <dmn:outputEntry id="_out_1"><dmn:text>"APROVADO"</dmn:text></dmn:outputEntry>
              </dmn:rule>
              <dmn:rule id="_rule_2">
                <dmn:inputEntry id="_in_2"><dmn:text>-</dmn:text></dmn:inputEntry>
                <dmn:outputEntry id="_out_2"><dmn:text>"REPROVADO"</dmn:text></dmn:outputEntry>
              </dmn:rule>
            </dmn:decisionTable>
          </dmn:decision>
        </dmn:definitions>
        """.formatted(PROBE_MODEL_NAME, PROBE_NAMESPACE, PROBE_DECISION_NAME, PROBE_DECISION_NAME, PROBE_DECISION_NAME);

    private final AtomicReference<KieDmnRuntimeStatus> cachedReadyStatus = new AtomicReference<>();

    @Override
    public KieDmnRuntimeStatus verifyCompatibility() {
        KieDmnRuntimeStatus cached = cachedReadyStatus.get();
        if (cached != null && cached.ready()) {
            return cached;
        }
        String kieVersion = resolveKieVersion();
        try {
            DMNRuntime runtime = compileProbeRuntime();
            DMNModel model = runtime.getModel(PROBE_NAMESPACE, PROBE_MODEL_NAME);
            if (model == null || model.hasErrors()) {
                return new KieDmnRuntimeStatus(false, kieVersion,
                    "Modelo DMN compilou com erros: " + (model == null ? "modelo nulo" : model.getMessages()));
            }

            Object approved = evaluateScore(runtime, model, 750);
            Object denied = evaluateScore(runtime, model, 650);
            if (!"APROVADO".equals(approved) || !"REPROVADO".equals(denied)) {
                return new KieDmnRuntimeStatus(false, kieVersion,
                    "Avaliação DMN divergiu do esperado: approved=" + approved + ", denied=" + denied);
            }

            KieDmnRuntimeStatus readyStatus = new KieDmnRuntimeStatus(true, kieVersion,
                "Apache KIE DMN runtime operacional (" + kieVersion + ")");
            cachedReadyStatus.compareAndSet(null, readyStatus);
            return readyStatus;
        } catch (RuntimeException ex) {
            return new KieDmnRuntimeStatus(false, kieVersion,
                "Falha de compatibilidade Apache KIE DMN: " + ex.getMessage());
        }
    }

    public Object evaluateProbeScore(int score) {
        DMNRuntime runtime = compileProbeRuntime();
        DMNModel model = runtime.getModel(PROBE_NAMESPACE, PROBE_MODEL_NAME);
        return evaluateScore(runtime, model, score);
    }

    private DMNRuntime compileProbeRuntime() {
        Resource resource = ResourceFactory.newByteArrayResource(PROBE_DMN_XML.getBytes(StandardCharsets.UTF_8))
            .setSourcePath("probe/compat-probe-credit.dmn")
            .setResourceType(ResourceType.DMN);

        return DMNRuntimeBuilder.fromDefaults()
            .buildConfiguration()
            .fromResources(List.of(resource))
            .getOrElseThrow(ex -> new IllegalStateException("Falha ao compilar modelo DMN de compatibilidade", ex));
    }

    private Object evaluateScore(DMNRuntime runtime, DMNModel model, int score) {
        DMNContext context = runtime.newContext();
        context.set("score", BigDecimal.valueOf(score));
        DMNResult result = runtime.evaluateAll(model, context);
        if (result.hasErrors()) {
            throw new IllegalStateException("Erro ao avaliar modelo DMN: " + result.getMessages());
        }
        DMNDecisionResult decisionResult = result.getDecisionResultByName(PROBE_DECISION_NAME);
        return decisionResult != null ? decisionResult.getResult() : null;
    }

    private String resolveKieVersion() {
        return Optional.ofNullable(DMNRuntime.class.getPackage().getImplementationVersion())
            .filter(v -> !v.isBlank())
            .orElse("10.2.0");
    }
}
