package com.plataformadecisao.controlplane.kiedmn.adapter.out.kie;

import com.plataformadecisao.controlplane.kiedmn.adapter.out.kie.KieDmnModelValidatorAdapter.CompiledKieDmn;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDecisionResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnMessage;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalAmount;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.kie.dmn.api.core.DMNContext;
import org.kie.dmn.api.core.DMNDecisionResult;
import org.kie.dmn.api.core.DMNDecisionResult.DecisionEvaluationStatus;
import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.api.core.DMNResult;
import org.springframework.stereotype.Component;

/**
 * Adapter de avaliação em memória usando {@code kie-dmn-core} para o Sandbox DMN (US-011).
 * A compilação do XML passa antes pela pipeline anti-XXE de {@link KieDmnModelValidatorAdapter}.
 */
@Component
public class KieDmnEvaluatorAdapter implements KieDmnEvaluatorPort {

    private final KieDmnModelValidatorAdapter modelValidator;

    public KieDmnEvaluatorAdapter(KieDmnModelValidatorAdapter modelValidator) {
        this.modelValidator = modelValidator;
    }

    @Override
    public KieDmnEvaluationResult evaluate(String dmnXml, Map<String, Object> input, List<String> decisionNames) {
        return compile(dmnXml).evaluate(input, decisionNames);
    }

    @Override
    public CompiledDmnHandle compile(String dmnXml) {
        CompiledKieDmn compiled = modelValidator.compileValidatedModel(dmnXml);
        return (input, decisionNames) -> evaluateCompiled(compiled, input, decisionNames);
    }

    private KieDmnEvaluationResult evaluateCompiled(
        CompiledKieDmn compiled,
        Map<String, Object> input,
        List<String> decisionNames
    ) {

        DMNContext context = compiled.runtime().newContext();
        if (input != null) {
            input.forEach((key, value) -> context.set(key, normalizeInputValue(value)));
        }

        long startedAtNanos = System.nanoTime();
        DMNResult rawResult = decisionNames == null || decisionNames.isEmpty()
            ? compiled.runtime().evaluateAll(compiled.model(), context)
            : compiled.runtime().evaluateByName(
                compiled.model(),
                context,
                decisionNames.toArray(String[]::new)
            );
        long durationMicros = Math.max(1L, (System.nanoTime() - startedAtNanos) / 1_000L);

        List<KieDmnDecisionResult> decisions = new ArrayList<>();
        Map<String, Object> outputs = new LinkedHashMap<>();

        if (rawResult.getDecisionResults() != null) {
            for (DMNDecisionResult dr : rawResult.getDecisionResults()) {
                Object normalizedResult = normalizeOutputValue(dr.getResult());
                DecisionEvaluationStatus evalStatus = dr.getEvaluationStatus();
                String statusName = evalStatus != null ? evalStatus.name() : "UNKNOWN";
                List<String> nodeMessages = dr.getMessages() == null
                    ? List.of()
                    : dr.getMessages().stream()
                        .map(KieDmnEvaluatorAdapter::extractMessageText)
                        .toList();

                decisions.add(new KieDmnDecisionResult(
                    dr.getDecisionId(),
                    dr.getDecisionName(),
                    statusName,
                    normalizedResult,
                    nodeMessages
                ));

                if (evalStatus == DecisionEvaluationStatus.SUCCEEDED && dr.getDecisionName() != null) {
                    outputs.put(dr.getDecisionName(), normalizedResult);
                }
            }
        }

        List<KieDmnMessage> messages = rawResult.getMessages() == null
            ? List.of()
            : rawResult.getMessages().stream()
                .map(msg -> new KieDmnMessage(
                    msg.getSeverity() != null ? msg.getSeverity().name() : "INFO",
                    msg.getMessageType() != null ? msg.getMessageType().name() : "UNKNOWN",
                    msg.getSourceId(),
                    extractMessageText(msg)
                ))
                .toList();

        return new KieDmnEvaluationResult(
            compiled.model().getNamespace(),
            compiled.model().getName(),
            decisions,
            outputs,
            messages,
            rawResult.hasErrors(),
            durationMicros
        );
    }

    private static String extractMessageText(DMNMessage message) {
        String text = message.getText();
        return text != null && !text.isBlank() ? text : message.getMessage();
    }

    private static Object normalizeInputValue(Object value) {
        return switch (value) {
            case null -> null;
            case BigDecimal decimal -> decimal;
            case Byte b -> BigDecimal.valueOf(b.longValue());
            case Short s -> BigDecimal.valueOf(s.longValue());
            case Integer i -> BigDecimal.valueOf(i.longValue());
            case Long l -> BigDecimal.valueOf(l.longValue());
            case BigInteger bi -> new BigDecimal(bi);
            case Number n -> new BigDecimal(n.toString());
            case Map<?, ?> map -> {
                Map<String, Object> copy = new LinkedHashMap<>();
                map.forEach((k, v) -> copy.put(String.valueOf(k), normalizeInputValue(v)));
                yield Collections.unmodifiableMap(copy);
            }
            case Collection<?> list -> {
                List<Object> copy = new ArrayList<>(list.size());
                for (Object item : list) {
                    copy.add(normalizeInputValue(item));
                }
                yield Collections.unmodifiableList(copy);
            }
            default -> value;
        };
    }

    private static Object normalizeOutputValue(Object value) {
        return switch (value) {
            case null -> null;
            case Boolean b -> b;
            case String s -> s;
            case BigDecimal d -> d;
            case BigInteger bi -> new BigDecimal(bi);
            case Byte b -> BigDecimal.valueOf(b.longValue());
            case Short s -> BigDecimal.valueOf(s.longValue());
            case Integer i -> BigDecimal.valueOf(i.longValue());
            case Long l -> BigDecimal.valueOf(l.longValue());
            case Number n -> new BigDecimal(n.toString());
            case TemporalAccessor t -> t.toString();
            case TemporalAmount ta -> ta.toString();
            case Map<?, ?> map -> {
                Map<String, Object> copy = new LinkedHashMap<>();
                map.forEach((k, v) -> copy.put(String.valueOf(k), normalizeOutputValue(v)));
                yield Collections.unmodifiableMap(copy);
            }
            case Collection<?> list -> {
                List<Object> copy = new ArrayList<>(list.size());
                for (Object item : list) {
                    copy.add(normalizeOutputValue(item));
                }
                yield Collections.unmodifiableList(copy);
            }
            default -> value.toString();
        };
    }
}
