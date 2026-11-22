export const KIE_DMN_MAX_BYTES = 512 * 1024;

export interface KieDmnModelSummaryResponse {
  readonly modelNamespace: string;
  readonly modelName: string;
  readonly decisionNames: readonly string[];
  readonly inputDataNames: readonly string[];
}

export interface KieDmnDraftResponse {
  readonly id: string;
  readonly engineKey: string;
  readonly dmnXml: string;
  readonly modelSummary: KieDmnModelSummaryResponse;
  readonly xmlSizeBytes: number;
  readonly basedOnVersion: number | null;
  readonly version: number;
  readonly updatedBy: string | null;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface SaveKieDmnDraftRequest {
  readonly dmnXml: string;
  readonly version: number | null;
}

const DISALLOWED_XML_PATTERN = /<!\s*(DOCTYPE|ENTITY)\b/i;

export function getUtf8ByteLength(xml: string): number {
  return new TextEncoder().encode(xml).byteLength;
}

export function hasDisallowedXmlConstructs(xml: string): boolean {
  return DISALLOWED_XML_PATTERN.test(xml);
}

function escapeXmlAttr(value: string): string {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&apos;');
}

export function buildStarterDmnXml(engineKey: string, modelNamespace: string, modelName: string): string {
  const safeName = escapeXmlAttr(modelName.trim() || engineKey);
  const safeNamespace = escapeXmlAttr(modelNamespace.trim() || `https://plataforma-decisao.local/dmn/${engineKey}`);

  return `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
             xmlns:dmndi="https://www.omg.org/spec/DMN/20230324/DMNDI/"
             xmlns:dc="http://www.omg.org/spec/DMN/20180521/DC/"
             xmlns:di="http://www.omg.org/spec/DMN/20180521/DI/"
             xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
             id="_def_${escapeXmlAttr(engineKey)}"
             name="${safeName}"
             namespace="${safeNamespace}"
             expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
             typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
  <inputData id="_input_score" name="score">
    <variable id="_var_score" name="score" typeRef="number"/>
  </inputData>
  <decision id="_dec_resultado" name="Classificacao">
    <variable id="_var_resultado" name="Classificacao" typeRef="string"/>
    <informationRequirement id="_ir_score">
      <requiredInput href="#_input_score"/>
    </informationRequirement>
    <decisionTable id="_dt_resultado" hitPolicy="FIRST" outputLabel="Classificacao">
      <input id="_col_score">
        <inputExpression id="_ie_score" typeRef="number">
          <text>score</text>
        </inputExpression>
      </input>
      <output id="_col_saida" typeRef="string"/>
      <rule id="_rule_1">
        <inputEntry id="_in_1"><text>&gt;= 700</text></inputEntry>
        <outputEntry id="_out_1"><text>"APROVADO"</text></outputEntry>
      </rule>
      <rule id="_rule_2">
        <inputEntry id="_in_2"><text>-</text></inputEntry>
        <outputEntry id="_out_2"><text>"REPROVADO"</text></outputEntry>
      </rule>
    </decisionTable>
  </decision>
  <dmndi:DMNDI>
    <dmndi:DMNDiagram id="_diagram_default" name="Default DRD">
      <dmndi:DMNShape id="_shape_score" dmnElementRef="_input_score">
        <dc:Bounds x="180" y="260" width="160" height="80"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_shape_resultado" dmnElementRef="_dec_resultado">
        <dc:Bounds x="180" y="100" width="160" height="80"/>
      </dmndi:DMNShape>
      <dmndi:DMNEdge id="_edge_score" dmnElementRef="_ir_score">
        <di:waypoint x="260" y="260"/>
        <di:waypoint x="260" y="180"/>
      </dmndi:DMNEdge>
    </dmndi:DMNDiagram>
  </dmndi:DMNDI>
</definitions>
`;
}
