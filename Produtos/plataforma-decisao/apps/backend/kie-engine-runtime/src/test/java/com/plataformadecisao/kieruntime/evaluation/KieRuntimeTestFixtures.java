package com.plataformadecisao.kieruntime.evaluation;

import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import com.plataformadecisao.kieruntime.evaluation.adapter.out.kie.KieDmnCompilerAdapter;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

public final class KieRuntimeTestFixtures {

    public static final Instant NOW = Instant.parse("2026-12-21T14:00:00Z");
    public static final String ENGINE_KEY = "credito-scorecard-dmn";
    public static final String OTHER_ENGINE_KEY = "elegibilidade-seguro-dmn";
    public static final String MODEL_NAMESPACE = "https://plataforma-decisao.local/dmn/credito-scorecard-dmn";
    public static final String MODEL_NAME = "CreditoDrdScorecard";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private KieRuntimeTestFixtures() {
    }

    public static String drdScorecardDmn(int approvalThreshold) {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
                             id="_def_drd"
                             name="%s"
                             namespace="%s"
                             expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
                             typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
              <dmn:inputData id="_in_idade" name="idade">
                <dmn:variable id="_var_idade" name="idade" typeRef="number"/>
              </dmn:inputData>
              <dmn:inputData id="_in_renda" name="renda">
                <dmn:variable id="_var_renda" name="renda" typeRef="number"/>
              </dmn:inputData>
              <dmn:inputData id="_in_data" name="dataReferencia">
                <dmn:variable id="_var_data" name="dataReferencia" typeRef="string"/>
              </dmn:inputData>

              <dmn:decision id="_dec_score" name="PontuacaoParcial">
                <dmn:variable id="_var_score" name="PontuacaoParcial" typeRef="number"/>
                <dmn:informationRequirement id="_ir_1"><dmn:requiredInput href="#_in_idade"/></dmn:informationRequirement>
                <dmn:informationRequirement id="_ir_2"><dmn:requiredInput href="#_in_renda"/></dmn:informationRequirement>
                <dmn:decisionTable id="_dt_score" hitPolicy="COLLECT" aggregation="SUM" outputLabel="PontuacaoParcial">
                  <dmn:input id="_c_idade">
                    <dmn:inputExpression id="_ie_idade" typeRef="number"><dmn:text>idade</dmn:text></dmn:inputExpression>
                  </dmn:input>
                  <dmn:input id="_c_renda">
                    <dmn:inputExpression id="_ie_renda" typeRef="number"><dmn:text>renda</dmn:text></dmn:inputExpression>
                  </dmn:input>
                  <dmn:output id="_o_pts" typeRef="number"/>
                  <dmn:rule id="_rs1">
                    <dmn:inputEntry id="_ie1"><dmn:text>&gt;= 25</dmn:text></dmn:inputEntry>
                    <dmn:inputEntry id="_ie2"><dmn:text>-</dmn:text></dmn:inputEntry>
                    <dmn:outputEntry id="_oe1"><dmn:text>400</dmn:text></dmn:outputEntry>
                  </dmn:rule>
                  <dmn:rule id="_rs2">
                    <dmn:inputEntry id="_ie3"><dmn:text>-</dmn:text></dmn:inputEntry>
                    <dmn:inputEntry id="_ie4"><dmn:text>&gt;= 5000</dmn:text></dmn:inputEntry>
                    <dmn:outputEntry id="_oe2"><dmn:text>350</dmn:text></dmn:outputEntry>
                  </dmn:rule>
                </dmn:decisionTable>
              </dmn:decision>

              <dmn:decision id="_dec_final" name="DecisaoFinal">
                <dmn:variable id="_var_final" name="DecisaoFinal" typeRef="string"/>
                <dmn:informationRequirement id="_ir_dep"><dmn:requiredDecision href="#_dec_score"/></dmn:informationRequirement>
                <dmn:literalExpression id="_le_final" typeRef="string">
                  <dmn:text>if PontuacaoParcial &gt;= %d then "APROVADO" else "REVISAR"</dmn:text>
                </dmn:literalExpression>
              </dmn:decision>

              <dmn:decision id="_dec_data" name="DataCalculada">
                <dmn:variable id="_var_dt" name="DataCalculada" typeRef="date"/>
                <dmn:informationRequirement id="_ir_dt"><dmn:requiredInput href="#_in_data"/></dmn:informationRequirement>
                <dmn:literalExpression id="_le_dt" typeRef="date">
                  <dmn:text>date(dataReferencia)</dmn:text>
                </dmn:literalExpression>
              </dmn:decision>
            </dmn:definitions>
            """.formatted(MODEL_NAME, MODEL_NAMESPACE, approvalThreshold);
    }

    public static String xxeDmn() {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <dmn:definitions xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/" name="Evil" namespace="urn:evil"/>
            """;
    }

    public static String oversizedDmn() {
        return "<definitions>" + "A".repeat(KieDmnCompilerAdapter.MAX_DMN_XML_BYTES + 10) + "</definitions>";
    }

    public static String invalidFeelDmn() {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             id="_def_err"
                             name="InvalidFeel"
                             namespace="https://plataforma-decisao.local/dmn/invalid">
              <dmn:decision id="_dec_1" name="Quebrada">
                <dmn:variable id="_v1" name="Quebrada" typeRef="number"/>
                <dmn:literalExpression id="_le_1">
                  <dmn:text>if (1 + then</dmn:text>
                </dmn:literalExpression>
              </dmn:decision>
            </dmn:definitions>
            """;
    }

    public static String dmnWithoutDecisions() {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             id="_def_empty"
                             name="EmptyModel"
                             namespace="https://plataforma-decisao.local/dmn/empty"/>
            """;
    }

    public static KieDmnSnapshotCandidate candidate(String eventId, String engineKey, int version, String xml) {
        return new KieDmnSnapshotCandidate(
            eventId,
            new EngineKey(engineKey),
            version,
            xml,
            DmnSnapshotChecksum.computeSha256(xml),
            NOW
        );
    }

    public static String httpLatestSnapshotJson(String engineKey, int version, int approvalThreshold) {
        String xml = drdScorecardDmn(approvalThreshold);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("snapshotId", "snap-" + engineKey + "-v" + version);
        body.put("engineKey", engineKey);
        body.put("versionNumber", version);
        body.put("dmnXml", xml);
        body.put("checksumSha256", DmnSnapshotChecksum.computeSha256(xml));
        body.put("publishedAt", NOW.toString());
        return JSON.writeValueAsString(body);
    }

    public static String kafkaPublishedEnvelopeJson(
        String eventId,
        String engineKey,
        int version,
        String xml,
        String checksumOverride
    ) {
        String checksum = checksumOverride != null ? checksumOverride : DmnSnapshotChecksum.computeSha256(xml);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("snapshotId", "snap-" + engineKey + "-v" + version);
        payload.put("engineKey", engineKey);
        payload.put("engineType", "APACHE_KIE_DMN");
        payload.put("versionNumber", version);
        payload.put("checksumSha256", checksum);
        payload.put("xmlSizeBytes", xml.length());
        payload.put("dmnXml", xml);
        payload.put("publishedAt", NOW.toString());

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId);
        envelope.put("eventType", "plataforma-decisao.kie.rules.published");
        envelope.put("eventVersion", "1.0");
        envelope.put("occurredAt", NOW.toString());
        envelope.put("source", "control-plane");
        envelope.put("correlationId", "corr-" + eventId);
        envelope.put("aggregateId", engineKey);
        envelope.put("payload", payload);
        return JSON.writeValueAsString(envelope);
    }
}
