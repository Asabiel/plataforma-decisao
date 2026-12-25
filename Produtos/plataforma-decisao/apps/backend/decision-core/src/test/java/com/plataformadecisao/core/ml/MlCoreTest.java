package com.plataformadecisao.core.ml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.ml.onnx.OnnxMinimalModelBuilder;
import com.plataformadecisao.core.ml.onnx.OnnxModelEvaluator;
import com.plataformadecisao.core.ml.onnx.OnnxModelValidator;
import com.plataformadecisao.core.ml.pmml.PmmlModelEvaluator;
import com.plataformadecisao.core.ml.pmml.PmmlModelValidator;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MlCoreTest {

    private static final String SCORECARD_PMML = """
        <PMML version="4.4" xmlns="http://www.dmg.org/PMML-4_4">
          <DataDictionary>
            <DataField name="renda" dataType="double"/>
            <DataField name="idade" dataType="integer"/>
            <DataField name="uf" dataType="string"/>
            <DataField name="score" dataType="double"/>
          </DataDictionary>
          <Scorecard modelName="credito-scorecard" functionName="regression" initialScore="100">
            <MiningSchema>
              <MiningField name="renda" usageType="active"/>
              <MiningField name="idade" usageType="active"/>
              <MiningField name="uf" usageType="active"/>
              <MiningField name="score" usageType="target"/>
            </MiningSchema>
            <Output>
              <OutputField name="scoreFinal" dataType="double"/>
            </Output>
            <Characteristics>
              <Characteristic name="rendaChar">
                <Attribute partialScore="300">
                  <SimplePredicate field="renda" operator="greaterOrEqual" value="5000"/>
                </Attribute>
                <Attribute partialScore="100">
                  <SimplePredicate field="renda" operator="lessThan" value="5000"/>
                </Attribute>
              </Characteristic>
              <Characteristic name="idadeChar">
                <Attribute partialScore="50">
                  <SimplePredicate field="idade" operator="greaterThan" value="25"/>
                </Attribute>
                <Attribute partialScore="10">
                  <SimplePredicate field="idade" operator="lessOrEqual" value="25"/>
                </Attribute>
              </Characteristic>
              <Characteristic name="ufChar">
                <Attribute partialScore="40">
                  <SimplePredicate field="uf" operator="equal" value="SP"/>
                </Attribute>
                <Attribute partialScore="0">
                  <SimplePredicate field="uf" operator="isMissing"/>
                </Attribute>
              </Characteristic>
            </Characteristics>
          </Scorecard>
        </PMML>
        """;

    private static final String REGRESSION_PMML = """
        <PMML version="4.3">
          <DataDictionary>
            <DataField name="x" dataType="double"/>
            <DataField name="segmento" dataType="string"/>
          </DataDictionary>
          <RegressionModel functionName="classification" targetFieldName="prob" normalizationMethod="logit">
            <MiningSchema>
              <MiningField name="x" usageType="active"/>
              <MiningField name="segmento" usageType="active"/>
            </MiningSchema>
            <RegressionTable intercept="-1.0">
              <NumericPredictor name="x" coefficient="0.5" exponent="1"/>
              <CategoricalPredictor name="segmento" value="VIP" coefficient="1.5"/>
            </RegressionTable>
          </RegressionModel>
        </PMML>
        """;

    @Test
    void shouldValidateAndEvaluatePmmlScorecardAndRegression() {
        byte[] scorecardBytes = SCORECARD_PMML.getBytes(StandardCharsets.UTF_8);
        String checksum = MlChecksum.computeSha256(scorecardBytes);
        assertThat(MlChecksum.verifySha256(scorecardBytes, checksum)).isTrue();
        assertThat(MlChecksum.verifySha256(scorecardBytes, "deadbeef")).isFalse();
        assertThat(MlChecksum.verifySha256(null, checksum)).isFalse();
        assertThat(MlChecksum.verifySha256(scorecardBytes, "")).isFalse();

        MlModelMetadata meta = PmmlModelValidator.validateAndExtract("credito-score", 1, scorecardBytes, checksum);
        assertThat(meta.format()).isEqualTo(MlModelFormat.PMML);
        assertThat(meta.algorithmName()).isEqualTo("Scorecard");
        assertThat(meta.inputSchema()).extracting(MlFieldSchema::name).containsExactly("renda", "idade", "uf");
        assertThat(meta.outputSchema()).extracting(MlFieldSchema::name).contains("score", "scoreFinal");

        PmmlModelEvaluator scorecardEval = PmmlModelEvaluator.compile(scorecardBytes);
        assertThat(scorecardEval.format()).isEqualTo(MlModelFormat.PMML);
        Map<String, Object> out = scorecardEval.predict(Map.of("renda", 6000, "idade", 30, "uf", "SP"));
        assertThat(out).containsKey("scoreFinal");
        assertThat((BigDecimal) out.get("scoreFinal")).isEqualByComparingTo("490");

        Map<String, Object> low = scorecardEval.predict(Map.of("renda", 2000, "idade", 20));
        assertThat((BigDecimal) low.get("scoreFinal")).isEqualByComparingTo("210");

        byte[] regBytes = REGRESSION_PMML.getBytes(StandardCharsets.UTF_8);
        MlModelMetadata regMeta = PmmlModelValidator.validateAndExtract("prob-model", 1, regBytes, MlChecksum.computeSha256(regBytes));
        assertThat(regMeta.algorithmName()).isEqualTo("RegressionModel");

        PmmlModelEvaluator regEval = PmmlModelEvaluator.compile(regBytes);
        Map<String, Object> regOut = regEval.predict(Map.of("x", 2, "segmento", "VIP"));
        assertThat(((BigDecimal) regOut.get("prob")).doubleValue()).isGreaterThan(0.8);
    }

    @Test
    void shouldBlockXxeAndInvalidPmmlDocuments() {
        String xxe = """
            <!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <PMML version="4.4"><DataDictionary/></PMML>
            """;
        assertThatThrownBy(() -> PmmlModelValidator.validateAndExtract("xxe", 1, xxe.getBytes(StandardCharsets.UTF_8), "abc"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("anti-XXE");

        assertThatThrownBy(() -> PmmlModelValidator.validateAndExtract("bad", 1, "<root/>".getBytes(StandardCharsets.UTF_8), "abc"))
            .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> PmmlModelValidator.validateAndExtract("bad", 1, "<PMML version=\"3.0\"/>".getBytes(StandardCharsets.UTF_8), "abc"))
            .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> PmmlModelValidator.validateAndExtract("bad", 1, new byte[0], "abc"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldValidateAndEvaluateOnnxMinimalProtobufModel() {
        byte[] onnx = OnnxMinimalModelBuilder.buildLinearModel(
            "credit-risk",
            List.of("renda", "score"),
            "probabilidade",
            new float[]{0.0002f, 0.004f},
            -2.0f,
            true
        );
        String checksum = MlChecksum.computeSha256(onnx);
        OnnxModelValidator.ParsedOnnxModel parsed = OnnxModelValidator.parseAndValidate("credit-risk", 1, onnx, checksum);
        assertThat(parsed.metadata().format()).isEqualTo(MlModelFormat.ONNX);
        assertThat(parsed.metadata().inputSchema()).extracting(MlFieldSchema::name).containsExactly("renda", "score");
        assertThat(parsed.metadata().outputSchema()).extracting(MlFieldSchema::name).containsExactly("probabilidade");
        assertThat(parsed.graph().nodeOps()).containsExactly("Gemm", "Sigmoid");

        OnnxModelEvaluator evaluator = OnnxModelEvaluator.compile(onnx);
        assertThat(evaluator.format()).isEqualTo(MlModelFormat.ONNX);
        Map<String, Object> out = evaluator.predict(Map.of("renda", 5000, "score", 700));
        assertThat(((BigDecimal) out.get("probabilidade")).doubleValue()).isGreaterThan(0.8);

        byte[] linear = OnnxMinimalModelBuilder.buildLinearModel(
            "linear",
            List.of("a"),
            "y",
            new float[]{3.0f},
            1.0f,
            false
        );
        assertThat((BigDecimal) OnnxModelEvaluator.compile(linear).predict(Map.of("a", 4)).get("y"))
            .isEqualByComparingTo("13");

        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("bad", 1, new byte[]{1, 2}, "abc"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("bad", 1, new byte[]{0, 1, 2, 3}, "abc"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldValidateBindingsAndValueObjects() {
        MlModelBinding onnx = new MlModelBinding("b1", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "riskScore"), true, true);
        MlModelBinding pmml = new MlModelBinding("b2", "risk-pmml", 1, MlModelFormat.PMML, Map.of("renda", "renda"), Map.of("score", "scoreOut"), true, false);

        MlBindingValidator.validateBindings("NATIVE", List.of(onnx));
        MlBindingValidator.validateBindings("APACHE_KIE_DMN", List.of(onnx, pmml));
        MlBindingValidator.validateBindings("NATIVE", List.of());

        assertThatThrownBy(() -> MlBindingValidator.validateBindings("NATIVE", List.of(pmml)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("APACHE_KIE_DMN");

        assertThatThrownBy(() -> MlBindingValidator.validateBindings("UNKNOWN", List.of(onnx)))
            .isInstanceOf(IllegalArgumentException.class);

        MlModelBinding colliding = new MlModelBinding("b3", "risk-2", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "riskScore"), true, false);
        assertThatThrownBy(() -> MlBindingValidator.validateBindings("NATIVE", List.of(onnx, colliding)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Conflito");

        AppliedModelInfo applied = new AppliedModelInfo("risk-onnx", 1, MlModelFormat.ONNX, 2L, Map.of("riskScore", 0.85), false);
        assertThat(applied.modelKey()).isEqualTo("risk-onnx");
        assertThat(applied.predictedOutputs()).containsEntry("riskScore", 0.85);
        assertThat(MlModelStatus.ACTIVE).isNotEqualTo(MlModelStatus.DEPRECATED);

        assertThatThrownBy(() -> new MlFieldSchema("", "double", true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MlFieldSchema("x", "", true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MlModelMetadata("k", 1, MlModelFormat.ONNX, "", 10, List.of(), List.of(), null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MlModelBinding("b", "", 1, MlModelFormat.ONNX, Map.of(), Map.of(), true, false))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MlModelBinding("b", "k", 0, MlModelFormat.ONNX, Map.of(), Map.of(), true, false))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MlBindingValidator.validateBindings("", List.of(onnx)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MlBindingValidator.validateBindings("NATIVE", java.util.Arrays.asList((MlModelBinding) null)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MlBindingValidator.validateBindings("NATIVE", List.of(new MlModelBinding("b", "k", 1, MlModelFormat.ONNX, Map.of(), Map.of("a", "b"), true, false))))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MlBindingValidator.validateBindings("NATIVE", List.of(new MlModelBinding("b", "k", 1, MlModelFormat.ONNX, Map.of("a", "b"), Map.of(), true, false))))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MlModelMetadata("k", 1, MlModelFormat.ONNX, "abc", -1, List.of(), List.of(), "alg"))
            .isInstanceOf(IllegalArgumentException.class);

        // Disabled colliding output is allowed
        MlModelBinding disabled = new MlModelBinding("b4", "risk-2", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "riskScore"), false, false);
        MlBindingValidator.validateBindings("NATIVE", List.of(onnx, disabled));

        // PMML without Characteristics / without SimplePredicate / missing OutputField / unsupported model
        String noChar = "<PMML version=\"4.4\"><DataDictionary><DataField name=\"x\" dataType=\"double\"/></DataDictionary><Scorecard><MiningSchema><MiningField name=\"x\" usageType=\"active\"/></MiningSchema></Scorecard></PMML>";
        assertThatThrownBy(() -> PmmlModelEvaluator.compile(noChar.getBytes(StandardCharsets.UTF_8)))
            .isInstanceOf(IllegalArgumentException.class);

        String noModel = "<PMML version=\"4.4\"><DataDictionary/></PMML>";
        assertThatThrownBy(() -> PmmlModelValidator.validateAndExtract("m", 1, noModel.getBytes(StandardCharsets.UTF_8), "abc"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PmmlModelEvaluator.compile(noModel.getBytes(StandardCharsets.UTF_8)))
            .isInstanceOf(IllegalArgumentException.class);

        String noMining = "<PMML version=\"4.4\"><DataDictionary/><Scorecard><MiningSchema/></Scorecard></PMML>";
        assertThatThrownBy(() -> PmmlModelValidator.validateAndExtract("m", 1, noMining.getBytes(StandardCharsets.UTF_8), "abc"))
            .isInstanceOf(IllegalArgumentException.class);

        String noTable = "<PMML version=\"4.4\"><RegressionModel/></PMML>";
        assertThatThrownBy(() -> PmmlModelEvaluator.compile(noTable.getBytes(StandardCharsets.UTF_8)))
            .isInstanceOf(IllegalArgumentException.class);

        String noPred = "<PMML version=\"4.4\"><Scorecard><Characteristics><Characteristic><Attribute partialScore=\"1\"/></Characteristic></Characteristics></Scorecard></PMML>";
        assertThatThrownBy(() -> PmmlModelEvaluator.compile(noPred.getBytes(StandardCharsets.UTF_8)))
            .isInstanceOf(IllegalArgumentException.class);

        // Regression without logit normalization and with null input
        String plainReg = "<PMML version=\"4.4\"><DataDictionary><DataField name=\"x\" dataType=\"double\"/></DataDictionary><RegressionModel targetFieldName=\"y\"><MiningSchema><MiningField name=\"x\" usageType=\"active\"/></MiningSchema><RegressionTable intercept=\"2.0\"><NumericPredictor name=\"x\" coefficient=\"3.0\"/></RegressionTable></RegressionModel></PMML>";
        MlModelMetadata plainMeta = PmmlModelValidator.validateAndExtract("plain", 1, plainReg.getBytes(StandardCharsets.UTF_8), "abc");
        assertThat(plainMeta.outputSchema()).extracting(MlFieldSchema::name).containsExactly("score");
        Map<String, Object> plainOut = PmmlModelEvaluator.compile(plainReg.getBytes(StandardCharsets.UTF_8)).predict(Map.of("x", 5));
        assertThat((BigDecimal) plainOut.get("y")).isEqualByComparingTo("17");
        Map<String, Object> nullOut = PmmlModelEvaluator.compile(plainReg.getBytes(StandardCharsets.UTF_8)).predict(null);
        assertThat((BigDecimal) nullOut.get("y")).isEqualByComparingTo("2");

        // ONNX structural rejections (missing graph, truncated bytes, invalid wire type)
        byte[] noGraph = new byte[]{0x08, 0x08, 0x12, 0x01, 'p'};
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("ng", 1, noGraph, "abc"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("grafo");

        byte[] badWire = new byte[]{0x09, 0x08, 0x00, 0x00};
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("bw", 1, badWire, "abc"))
            .isInstanceOf(IllegalArgumentException.class);

        byte[] badGraphWire = new byte[]{0x08, 0x08, 0x38, 0x01};
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("bgw", 1, badGraphWire, "abc"))
            .isInstanceOf(IllegalArgumentException.class);

        byte[] noIr = new byte[]{0x12, 0x02, 'o', 'n'};
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("nir", 1, noIr, "abc"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("ir_version");

        byte[] truncated = new byte[]{0x08, 0x08, 0x3A, 0x20, 0x01};
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("tr", 1, truncated, "abc"))
            .isInstanceOf(IllegalArgumentException.class);

        byte[] emptyGraph = new byte[]{0x08, 0x08, 0x3A, 0x00};
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("eg", 1, emptyGraph, "abc"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("input");

        // ONNX predict with null/string inputs
        byte[] linear = OnnxMinimalModelBuilder.buildLinearModel("lin2", List.of("a"), "y", new float[]{2.0f}, 0.0f, false);
        assertThat((BigDecimal) OnnxModelEvaluator.compile(linear).predict(null).get("y")).isEqualByComparingTo("0");
        assertThat((BigDecimal) OnnxModelEvaluator.compile(linear).predict(Map.of("a", "3.5")).get("y")).isEqualByComparingTo("7");

        // ONNX with packed float_data, fixed32 float_data, and unknown skipped fields (wire types 0,1,2,5)
        byte[] onnxRich = buildRichOnnxPayload();
        OnnxModelValidator.ParsedOnnxModel richParsed = OnnxModelValidator.parseAndValidate("rich", 2, onnxRich, "chk");
        assertThat(richParsed.metadata().versionNumber()).isEqualTo(2);
        assertThat(richParsed.metadata().inputSchema()).extracting(MlFieldSchema::name).containsExactly("x");
        assertThat(richParsed.metadata().outputSchema()).extracting(MlFieldSchema::name).containsExactly("z");
        assertThat(richParsed.graph().initializers()).containsKey("w_packed");
        assertThat(richParsed.graph().initializers().get("w_packed")).containsExactly(1.5f);
        assertThat(richParsed.graph().nodeOps()).containsExactly("Identity");

        // ONNX 2-feature linear exact value assertion + long graphName (>128 bytes for multi-byte varint)
        String longName = "g".repeat(135);
        byte[] lin2 = OnnxMinimalModelBuilder.buildLinearModel(longName, List.of("a", "b"), "y", new float[]{2.0f, 5.0f}, 1.0f, false);
        OnnxModelValidator.ParsedOnnxModel lin2Parsed = OnnxModelValidator.parseAndValidate("lin2f", 1, lin2, "chk2");
        assertThat(lin2Parsed.graph().name()).isEqualTo(longName);
        assertThat(lin2Parsed.metadata().algorithmName()).contains("plataforma-decisao-onnx");
        assertThat((BigDecimal) OnnxModelEvaluator.compile(lin2).predict(Map.of("a", 3, "b", 4)).get("y"))
            .isEqualByComparingTo("27");

        // ONNX sigmoid exact value, short weights array fallback, and null input entry
        byte[] sigModel = OnnxMinimalModelBuilder.buildLinearModel("sig", List.of("x"), "p", new float[]{1.0f}, 0.0f, true);
        OnnxModelEvaluator sigEval = OnnxModelEvaluator.compile(sigModel);
        assertThat((BigDecimal) sigEval.predict(Map.of("x", 0)).get("p")).isEqualByComparingTo("0.5");
        assertThat((BigDecimal) sigEval.predict(Map.of("x", 1)).get("p")).isEqualByComparingTo("0.731059");

        byte[] shortW = OnnxMinimalModelBuilder.buildLinearModel("sw", List.of("a", "b"), "y", new float[]{2.0f}, 0.0f, false);
        assertThat((BigDecimal) OnnxModelEvaluator.compile(shortW).predict(Map.of("a", 3, "b", 4)).get("y"))
            .isEqualByComparingTo("10");
        Map<String, Object> withNull = new java.util.HashMap<>();
        withNull.put("a", null);
        withNull.put("b", 5);
        assertThat((BigDecimal) OnnxModelEvaluator.compile(shortW).predict(withNull).get("y"))
            .isEqualByComparingTo("5");

        // PMML RegressionModel logit exact value with BigDecimal, String input, exponent=2, default targetFieldName
        String logitPmml = """
            <PMML version="4.4">
              <DataDictionary><DataField name="x" dataType="double"/></DataDictionary>
              <RegressionModel normalizationMethod="logit">
                <MiningSchema><MiningField name="x" usageType="active"/></MiningSchema>
                <RegressionTable>
                  <NumericPredictor name="x" coefficient="1.0" exponent="2"/>
                </RegressionTable>
              </RegressionModel>
            </PMML>
            """;
        PmmlModelEvaluator logitEval = PmmlModelEvaluator.compile(logitPmml.getBytes(StandardCharsets.UTF_8));
        assertThat((BigDecimal) logitEval.predict(Map.of("x", new BigDecimal("1"))).get("score"))
            .isEqualByComparingTo("0.731059");
        assertThat((BigDecimal) logitEval.predict(Map.of("x", "2")).get("score"))
            .isEqualByComparingTo("0.982014");

        // PMML Scorecard without initialScore (defaults to 0)
        String noInit = """
            <PMML version="4.4">
              <DataDictionary><DataField name="x" dataType="double"/></DataDictionary>
              <Scorecard>
                <MiningSchema><MiningField name="x" usageType="active"/></MiningSchema>
                <Characteristics>
                  <Characteristic><Attribute partialScore="7"><SimplePredicate field="x" operator="equal" value="1"/></Attribute></Characteristic>
                </Characteristics>
              </Scorecard>
            </PMML>
            """;
        assertThat((BigDecimal) PmmlModelEvaluator.compile(noInit.getBytes(StandardCharsets.UTF_8)).predict(Map.of("x", 1)).get("score"))
            .isEqualByComparingTo("7");

        // ONNX bad graph child wire types / truncated varint / bad wire skip
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("bw2", 1, new byte[]{0x08, 0x08, 0x3A, 0x02, 0x08, (byte) 0x80}, "abc"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("bw3", 1, new byte[]{0x08, 0x08, 0x18, 0x03}, "abc"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("bw4", 1, new byte[]{0x08, 0x08, 0x1C, 0x01}, "abc"))
            .isInstanceOf(IllegalArgumentException.class);

        // PMML boundary tests for PredicateSpec (equal, lessThan, lessOrEqual, greaterThan, greaterOrEqual, isMissing)
        PmmlModelEvaluator scEval = PmmlModelEvaluator.compile(SCORECARD_PMML.getBytes(StandardCharsets.UTF_8));
        assertThat((BigDecimal) scEval.predict(Map.of("renda", 5000, "idade", 25, "uf", "SP")).get("scoreFinal"))
            .isEqualByComparingTo("450");
        assertThat((BigDecimal) scEval.predict(Map.of("renda", 4999, "idade", 26, "uf", "RJ")).get("scoreFinal"))
            .isEqualByComparingTo("250");
        assertThat((BigDecimal) scEval.predict(Map.of("renda", 5000, "idade", 25)).get("scoreFinal"))
            .isEqualByComparingTo("410");

        // PMML DataField without dataType, OutputField with predicted usageType
        String pmmlDefaults = """
            <PMML version="4.4">
              <DataDictionary>
                <DataField name="x"/>
              </DataDictionary>
              <Scorecard initialScore="0">
                <MiningSchema>
                  <MiningField name="x" usageType="active"/>
                  <MiningField name="y" usageType="predicted"/>
                </MiningSchema>
                <Output>
                  <OutputField name="out"/>
                  <OutputField name="y"/>
                </Output>
                <Characteristics>
                  <Characteristic>
                    <Attribute partialScore="10"><SimplePredicate field="x" operator="greaterThan" value="0"/></Attribute>
                  </Characteristic>
                </Characteristics>
              </Scorecard>
            </PMML>
            """;
        MlModelMetadata defMeta = PmmlModelValidator.validateAndExtract("def", 1, pmmlDefaults.getBytes(StandardCharsets.UTF_8), "abc");
        assertThat(defMeta.inputSchema().getFirst().dataType()).isEqualTo("double");
        assertThat(defMeta.outputSchema()).extracting(MlFieldSchema::name).containsExactly("y", "out");

        // ONNX extra edge checks: null bytes, fieldNumber=0, missing output, unknown ops
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("n", 1, null, "abc"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("f0", 1, new byte[]{0x00, 0x08, 0x01, 0x02}, "abc"))
            .isInstanceOf(IllegalArgumentException.class);
        byte[] onlyInputGraph = new byte[]{0x08, 0x08, 0x3A, 0x05, 0x5A, 0x03, 0x0A, 0x01, 'x'};
        assertThatThrownBy(() -> OnnxModelValidator.parseAndValidate("oi", 1, onlyInputGraph, "abc"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("output");

        // PMML Scorecard edge operators & RegressionModel categorical mismatch
        assertThat((BigDecimal) scEval.predict(Map.of("uf", "SP")).get("scoreFinal")).isEqualByComparingTo("140");
        assertThat((BigDecimal) PmmlModelEvaluator.compile(REGRESSION_PMML.getBytes(StandardCharsets.UTF_8))
            .predict(Map.of("x", 0, "segmento", "OTHER")).get("prob")).isLessThan(BigDecimal.valueOf(0.5));
        assertThatThrownBy(() -> PmmlModelValidator.validateAndExtract("n", 1, null, "abc"))
            .isInstanceOf(IllegalArgumentException.class);
        // Checksum null/blank/invalid
        assertThatThrownBy(() -> MlChecksum.computeSha256(null)).isInstanceOf(IllegalArgumentException.class);
        // Metadata default algorithmName
        MlModelMetadata metaDefaultAlg = new MlModelMetadata("k", 1, MlModelFormat.ONNX, "chk", 0, null, null, " ");
        assertThat(metaDefaultAlg.sizeBytes()).isZero();
        assertThat(metaDefaultAlg.inputSchema()).isEmpty();
        assertThat(metaDefaultAlg.outputSchema()).isEmpty();
        assertThat(metaDefaultAlg.algorithmName()).isEqualTo("unknown");
        // AppliedModelInfo null outputs
        assertThat(new AppliedModelInfo("k", 1, MlModelFormat.ONNX, 1L, null, true).predictedOutputs()).isEmpty();
        // MlModelBinding blank entry ignored
        MlModelBinding filtered = new MlModelBinding("b", "k", 1, MlModelFormat.ONNX, Map.of(" ", "x", "a", "b"), null, true, false);
        assertThat(filtered.inputMapping()).containsOnlyKeys("a");
        assertThat(filtered.outputMapping()).isEmpty();
    }

    private static byte[] buildRichOnnxPayload() {
        java.io.ByteArrayOutputStream node = new java.io.ByteArrayOutputStream();
        node.write(0x08); node.write(0x01); // unknown field 1 varint

        java.io.ByteArrayOutputStream tensorPacked = new java.io.ByteArrayOutputStream();
        tensorPacked.write(0x42); tensorPacked.write(8);
        tensorPacked.writeBytes("w_packed".getBytes(StandardCharsets.UTF_8));
        tensorPacked.write(0x22); tensorPacked.write(4); // field 4 wire type 2 (packed float)
        tensorPacked.writeBytes(java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putFloat(1.5f).array());

        java.io.ByteArrayOutputStream viIn = new java.io.ByteArrayOutputStream();
        viIn.write(0x08); viIn.write(0x01); // unknown field skipped
        viIn.write(0x0A); viIn.write(1); viIn.write('x');

        java.io.ByteArrayOutputStream viOut = new java.io.ByteArrayOutputStream();
        viOut.write(0x0A); viOut.write(1); viOut.write('z');

        java.io.ByteArrayOutputStream graph = new java.io.ByteArrayOutputStream();
        // node (field 1)
        graph.write(0x0A); graph.write(node.size()); graph.writeBytes(node.toByteArray());
        // initializer packed (field 5)
        graph.write(0x2A); graph.write(tensorPacked.size()); graph.writeBytes(tensorPacked.toByteArray());
        // input (field 11)
        graph.write(0x5A); graph.write(viIn.size()); graph.writeBytes(viIn.toByteArray());
        // output (field 12)
        graph.write(0x62); graph.write(viOut.size()); graph.writeBytes(viOut.toByteArray());
        // unknown skipped fields: wire type 1 (64-bit) & 5 (32-bit)
        graph.write(0x69); graph.writeBytes(new byte[8]);
        graph.write(0x75); graph.writeBytes(new byte[4]);

        java.io.ByteArrayOutputStream model = new java.io.ByteArrayOutputStream();
        model.write(0x08); model.write(0x08); // ir_version = 8
        model.write(0x10); model.write(0x01); // unknown producer non-len-delim
        model.write(0x3A); model.write(graph.size()); model.writeBytes(graph.toByteArray());
        return model.toByteArray();
    }
}
