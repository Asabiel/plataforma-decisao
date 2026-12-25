package com.plataformadecisao.core.ml.pmml;

import com.plataformadecisao.core.ml.MlInferenceEngine;
import com.plataformadecisao.core.ml.MlModelFormat;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Avaliador determinístico puro Java para modelos PMML 4.x ({@code Scorecard} e {@code RegressionModel}) (US-028, RN-029).
 */
public final class PmmlModelEvaluator implements MlInferenceEngine {

    private final String outputFieldName;
    private final ModelRunner runner;

    private PmmlModelEvaluator(String outputFieldName, ModelRunner runner) {
        this.outputFieldName = outputFieldName;
        this.runner = runner;
    }

    public static PmmlModelEvaluator compile(byte[] pmmlBytes) {
        Document doc = PmmlModelValidator.parseSecureXml(pmmlBytes);
        Element root = doc.getDocumentElement();
        Element scorecard = PmmlModelValidator.findFirstChildElement(root, "Scorecard");
        if (scorecard != null) {
            return compileScorecard(scorecard);
        }
        Element regression = PmmlModelValidator.findFirstChildElement(root, "RegressionModel");
        if (regression != null) {
            return compileRegression(regression);
        }
        throw new IllegalArgumentException("PMML deve conter <Scorecard> ou <RegressionModel>.");
    }

    private static PmmlModelEvaluator compileScorecard(Element scorecard) {
        String outputName = resolveOutputFieldName(scorecard, "score");
        BigDecimal initialScore = parseDecimalOrZero(scorecard.getAttribute("initialScore"));
        Element characteristicsEl = PmmlModelValidator.findFirstChildElement(scorecard, "Characteristics");
        if (characteristicsEl == null) {
            throw new IllegalArgumentException("Scorecard PMML deve conter <Characteristics>.");
        }
        List<Characteristic> characteristics = PmmlModelValidator.findChildElements(characteristicsEl, "Characteristic").stream()
            .map(ch -> {
                List<ScoreAttribute> attrs = PmmlModelValidator.findChildElements(ch, "Attribute").stream()
                    .map(attr -> {
                        BigDecimal partial = parseDecimalOrZero(attr.getAttribute("partialScore"));
                        Element predicateEl = PmmlModelValidator.findFirstChildElement(attr, "SimplePredicate");
                        if (predicateEl == null) {
                            throw new IllegalArgumentException("Attribute PMML deve conter <SimplePredicate>.");
                        }
                        PredicateSpec pred = new PredicateSpec(
                            predicateEl.getAttribute("field"),
                            predicateEl.getAttribute("operator"),
                            predicateEl.getAttribute("value")
                        );
                        return new ScoreAttribute(pred, partial);
                    })
                    .toList();
                return new Characteristic(attrs);
            })
            .toList();

        return new PmmlModelEvaluator(outputName, inputs -> {
            BigDecimal total = initialScore;
            for (Characteristic ch : characteristics) {
                for (ScoreAttribute attr : ch.attributes()) {
                    if (attr.predicate().matches(inputs)) {
                        total = total.add(attr.partialScore(), MathContext.DECIMAL64);
                        break;
                    }
                }
            }
            return total.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros();
        });
    }

    private static PmmlModelEvaluator compileRegression(Element regression) {
        String target = regression.getAttribute("targetFieldName");
        String outputName = resolveOutputFieldName(regression, (target == null || target.isBlank()) ? "score" : target);
        String norm = regression.getAttribute("normalizationMethod");
        String normalization = (norm == null || norm.isBlank()) ? "none" : norm.trim().toLowerCase(Locale.ROOT);
        Element table = PmmlModelValidator.findFirstChildElement(regression, "RegressionTable");
        if (table == null) {
            throw new IllegalArgumentException("RegressionModel PMML deve conter <RegressionTable>.");
        }
        BigDecimal intercept = parseDecimalOrZero(table.getAttribute("intercept"));
        List<NumericTerm> numericTerms = PmmlModelValidator.findChildElements(table, "NumericPredictor").stream()
            .map(el -> new NumericTerm(
                el.getAttribute("name"),
                parseDecimalOrZero(el.getAttribute("coefficient")),
                parseIntOrDefault(el.getAttribute("exponent"), 1)
            ))
            .toList();
        List<CategoricalTerm> categoricalTerms = PmmlModelValidator.findChildElements(table, "CategoricalPredictor").stream()
            .map(el -> new CategoricalTerm(
                el.getAttribute("name"),
                el.getAttribute("value"),
                parseDecimalOrZero(el.getAttribute("coefficient"))
            ))
            .toList();

        return new PmmlModelEvaluator(outputName, inputs -> {
            BigDecimal sum = intercept;
            for (NumericTerm term : numericTerms) {
                BigDecimal val = toBigDecimal(inputs.get(term.fieldName()));
                if (val != null) {
                    BigDecimal powered = val.pow(term.exponent(), MathContext.DECIMAL64);
                    sum = sum.add(term.coefficient().multiply(powered, MathContext.DECIMAL64), MathContext.DECIMAL64);
                }
            }
            for (CategoricalTerm term : categoricalTerms) {
                Object raw = inputs.get(term.fieldName());
                if (raw != null && term.categoryValue().equals(String.valueOf(raw))) {
                    sum = sum.add(term.coefficient(), MathContext.DECIMAL64);
                }
            }
            if ("logit".equals(normalization)) {
                double logit = 1.0d / (1.0d + Math.exp(-sum.doubleValue()));
                return BigDecimal.valueOf(logit).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros();
            }
            return sum.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros();
        });
    }

    @Override
    public MlModelFormat format() {
        return MlModelFormat.PMML;
    }

    @Override
    public Map<String, Object> predict(Map<String, Object> inputs) {
        Map<String, Object> safeInputs = inputs == null ? Map.of() : inputs;
        BigDecimal value = runner.evaluate(safeInputs);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(outputFieldName, value);
        return result;
    }

    private static String resolveOutputFieldName(Element modelEl, String fallback) {
        Element outputEl = PmmlModelValidator.findFirstChildElement(modelEl, "Output");
        if (outputEl != null) {
            List<Element> outputFields = PmmlModelValidator.findChildElements(outputEl, "OutputField");
            if (!outputFields.isEmpty()) {
                String name = outputFields.getFirst().getAttribute("name");
                if (name != null && !name.isBlank()) {
                    return name;
                }
            }
        }
        return fallback;
    }

    private static BigDecimal parseDecimalOrZero(String raw) {
        if (raw == null || raw.isBlank()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(raw.trim());
    }

    private static int parseIntOrDefault(String raw, int defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(raw.trim());
    }

    private static BigDecimal toBigDecimal(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof BigDecimal bd) {
            return bd;
        }
        if (raw instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        return new BigDecimal(String.valueOf(raw).trim());
    }

    @FunctionalInterface
    private interface ModelRunner {
        BigDecimal evaluate(Map<String, Object> inputs);
    }

    private record Characteristic(List<ScoreAttribute> attributes) {
    }

    private record ScoreAttribute(PredicateSpec predicate, BigDecimal partialScore) {
    }

    private record NumericTerm(String fieldName, BigDecimal coefficient, int exponent) {
    }

    private record CategoricalTerm(String fieldName, String categoryValue, BigDecimal coefficient) {
    }

    private record PredicateSpec(String field, String operator, String value) {
        boolean matches(Map<String, Object> inputs) {
            Object raw = inputs.get(field);
            if ("isMissing".equals(operator)) {
                return raw == null;
            }
            if (raw == null) {
                return false;
            }
            if ("equal".equals(operator)) {
                return String.valueOf(raw).equals(value);
            }
            BigDecimal left = toBigDecimal(raw);
            BigDecimal right = new BigDecimal(value.trim());
            int cmp = left.compareTo(right);
            return switch (operator) {
                case "lessThan" -> cmp < 0;
                case "lessOrEqual" -> cmp <= 0;
                case "greaterThan" -> cmp > 0;
                case "greaterOrEqual" -> cmp >= 0;
                default -> false;
            };
        }
    }
}
