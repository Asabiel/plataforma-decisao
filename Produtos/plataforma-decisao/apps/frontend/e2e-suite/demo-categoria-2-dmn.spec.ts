import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, test } from '@playwright/test';

const CP_URL = (process.env['CONTROL_PLANE_URL'] || 'http://localhost:8080').replace(/\/$/, '');
const RT_NATIVE_COEX_URL = (process.env['RUNTIME_NATIVE_URL'] || 'http://localhost:8081').replace(/\/$/, '');
const RT_KIE_COEX_URL = (process.env['RUNTIME_KIE_COEX_URL'] || 'http://localhost:8091').replace(/\/$/, '');
const RT_KIE_SCORECARD_URL = (process.env['RUNTIME_KIE_SCORECARD_URL'] || 'http://localhost:8092').replace(/\/$/, '');
const PORTAL_URL = (process.env['PORTAL_URL'] || 'http://localhost:4200').replace(/\/$/, '');
const EVIDENCE_DIR = process.env['EVIDENCE_DIR'] || join(process.cwd(), '..', '..', 'evidencias-demo', 'categoria-2-latest');

const COEX_KEY = 'demo-cat2-coexistencia';
const SCORECARD_KEY = 'demo-cat2-scorecard-dmn';
const SCORECARD_NS = 'https://plataforma-decisao.local/dmn/demo-cat2-scorecard-dmn';

interface ScenarioEvidence {
  id: string;
  title: string;
  rules: string;
  status: 'PASS' | 'FAIL';
  observedHttp: string;
  durationMs: number;
  details: string;
  howToInspect: string;
}

interface HttpResult {
  status: number;
  text: string;
  json: any;
}

async function reqJson(
  url: string,
  method: string,
  body?: unknown,
  extraHeaders: Record<string, string> = {},
): Promise<HttpResult> {
  const headers: Record<string, string> = {
    'X-Tenant-Id': 'default',
    Accept: 'application/json, application/problem+json',
    ...extraHeaders,
  };
  let payload: BodyInit | undefined;
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }
  const resp = await fetch(url, { method, headers, body: payload });
  const text = await resp.text();
  let json: any = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = null;
  }
  return { status: resp.status, text, json };
}

function buildCoexDmnXml(): string {
  return `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
             xmlns:dmndi="https://www.omg.org/spec/DMN/20230324/DMNDI/"
             xmlns:dc="http://www.omg.org/spec/DMN/20180521/DC/"
             xmlns:di="http://www.omg.org/spec/DMN/20180521/DI/"
             xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
             id="_def_coex"
             name="CoexistenciaDMN"
             namespace="https://plataforma-decisao.local/dmn/demo-cat2-coexistencia"
             expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
             typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
  <inputData id="_in_score" name="score">
    <variable id="_var_score" name="score" typeRef="number"/>
  </inputData>
  <decision id="_dec_dmn" name="DecisaoDMN">
    <variable id="_var_dec" name="DecisaoDMN" typeRef="string"/>
    <informationRequirement id="_ir_s"><requiredInput href="#_in_score"/></informationRequirement>
    <literalExpression id="_le_dec" typeRef="string">
      <text>if score &gt;= 700 then "APROVADO_DMN" else "NEGADO_DMN"</text>
    </literalExpression>
  </decision>
  <dmndi:DMNDI>
    <dmndi:DMNDiagram id="_diagram_coex" name="Coexistencia DRD">
      <dmndi:DMNShape id="_sh_coex_score" dmnElementRef="_in_score">
        <dc:Bounds x="180" y="260" width="160" height="80"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_coex_dec" dmnElementRef="_dec_dmn">
        <dc:Bounds x="180" y="100" width="160" height="80"/>
      </dmndi:DMNShape>
      <dmndi:DMNEdge id="_ed_coex_s" dmnElementRef="_ir_s">
        <di:waypoint x="260" y="260"/><di:waypoint x="260" y="180"/>
      </dmndi:DMNEdge>
    </dmndi:DMNDiagram>
  </dmndi:DMNDI>
</definitions>`;
}

function buildScorecardDmnXml(vipCutoff: number): string {
  return `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
             xmlns:dmndi="https://www.omg.org/spec/DMN/20230324/DMNDI/"
             xmlns:dc="http://www.omg.org/spec/DMN/20180521/DC/"
             xmlns:di="http://www.omg.org/spec/DMN/20180521/DI/"
             xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
                 id="_def_demo_cat2_scorecard"
                 name="DemoCat2ScorecardDRD"
                 namespace="${SCORECARD_NS}"
                 expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
                 typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
  <itemDefinition id="_t_lista_produtos" name="tListaProdutos" isCollection="true">
    <typeRef>string</typeRef>
  </itemDefinition>

  <inputData id="_in_idade" name="idade">
    <variable id="_var_idade" name="idade" typeRef="number"/>
  </inputData>
  <inputData id="_in_renda" name="rendaMensal">
    <variable id="_var_renda" name="rendaMensal" typeRef="number"/>
  </inputData>
  <inputData id="_in_rel" name="relacionamentoMeses">
    <variable id="_var_rel" name="relacionamentoMeses" typeRef="number"/>
  </inputData>
  <inputData id="_in_produtos" name="produtosAtivos">
    <variable id="_var_produtos" name="produtosAtivos" typeRef="tListaProdutos"/>
  </inputData>
  <inputData id="_in_data" name="dataBase">
    <variable id="_var_data" name="dataBase" typeRef="string"/>
  </inputData>

  <decision id="_dec_perfil" name="PontuacaoPerfil">
    <variable id="_var_perfil" name="PontuacaoPerfil" typeRef="number"/>
    <informationRequirement id="_ir_p_idade"><requiredInput href="#_in_idade"/></informationRequirement>
    <informationRequirement id="_ir_p_renda"><requiredInput href="#_in_renda"/></informationRequirement>
    <decisionTable id="_dt_perfil" hitPolicy="COLLECT" aggregation="SUM" outputLabel="PontuacaoPerfil">
      <input id="_col_idade"><inputExpression id="_ie_idade" typeRef="number"><text>idade</text></inputExpression></input>
      <input id="_col_renda"><inputExpression id="_ie_renda" typeRef="number"><text>rendaMensal</text></inputExpression></input>
      <output id="_out_perfil" typeRef="number"/>
      <rule id="_rp_1">
        <inputEntry id="_rp_1_i1"><text>[25..59]</text></inputEntry>
        <inputEntry id="_rp_1_i2"><text>-</text></inputEntry>
        <outputEntry id="_rp_1_o"><text>250</text></outputEntry>
      </rule>
      <rule id="_rp_2">
        <inputEntry id="_rp_2_i1"><text>&gt;= 60</text></inputEntry>
        <inputEntry id="_rp_2_i2"><text>-</text></inputEntry>
        <outputEntry id="_rp_2_o"><text>200</text></outputEntry>
      </rule>
      <rule id="_rp_3">
        <inputEntry id="_rp_3_i1"><text>-</text></inputEntry>
        <inputEntry id="_rp_3_i2"><text>[3000..7999]</text></inputEntry>
        <outputEntry id="_rp_3_o"><text>250</text></outputEntry>
      </rule>
      <rule id="_rp_4">
        <inputEntry id="_rp_4_i1"><text>-</text></inputEntry>
        <inputEntry id="_rp_4_i2"><text>&gt;= 8000</text></inputEntry>
        <outputEntry id="_rp_4_o"><text>400</text></outputEntry>
      </rule>
      <rule id="_rp_base">
        <inputEntry id="_rp_base_i1"><text>-</text></inputEntry>
        <inputEntry id="_rp_base_i2"><text>-</text></inputEntry>
        <outputEntry id="_rp_base_o"><text>0</text></outputEntry>
      </rule>
    </decisionTable>
  </decision>

  <decision id="_dec_bonus" name="BonusRelacionamento">
    <variable id="_var_bonus" name="BonusRelacionamento" typeRef="number"/>
    <informationRequirement id="_ir_b_rel"><requiredInput href="#_in_rel"/></informationRequirement>
    <informationRequirement id="_ir_b_prod"><requiredInput href="#_in_produtos"/></informationRequirement>
    <decisionTable id="_dt_bonus" hitPolicy="COLLECT" aggregation="SUM" outputLabel="BonusRelacionamento">
      <input id="_col_rel"><inputExpression id="_ie_rel" typeRef="number"><text>relacionamentoMeses</text></inputExpression></input>
      <input id="_col_cc"><inputExpression id="_ie_cc" typeRef="boolean"><text>list contains(produtosAtivos, "CONTA_CORRENTE")</text></inputExpression></input>
      <input id="_col_inv"><inputExpression id="_ie_inv" typeRef="boolean"><text>list contains(produtosAtivos, "INVESTIMENTOS")</text></inputExpression></input>
      <output id="_out_bonus" typeRef="number"/>
      <rule id="_rb_1">
        <inputEntry id="_rb_1_i1"><text>[12..35]</text></inputEntry>
        <inputEntry id="_rb_1_i2"><text>-</text></inputEntry>
        <inputEntry id="_rb_1_i3"><text>-</text></inputEntry>
        <outputEntry id="_rb_1_o"><text>75</text></outputEntry>
      </rule>
      <rule id="_rb_2">
        <inputEntry id="_rb_2_i1"><text>&gt;= 36</text></inputEntry>
        <inputEntry id="_rb_2_i2"><text>-</text></inputEntry>
        <inputEntry id="_rb_2_i3"><text>-</text></inputEntry>
        <outputEntry id="_rb_2_o"><text>150</text></outputEntry>
      </rule>
      <rule id="_rb_3">
        <inputEntry id="_rb_3_i1"><text>-</text></inputEntry>
        <inputEntry id="_rb_3_i2"><text>true</text></inputEntry>
        <inputEntry id="_rb_3_i3"><text>-</text></inputEntry>
        <outputEntry id="_rb_3_o"><text>50</text></outputEntry>
      </rule>
      <rule id="_rb_4">
        <inputEntry id="_rb_4_i1"><text>-</text></inputEntry>
        <inputEntry id="_rb_4_i2"><text>-</text></inputEntry>
        <inputEntry id="_rb_4_i3"><text>true</text></inputEntry>
        <outputEntry id="_rb_4_o"><text>100</text></outputEntry>
      </rule>
      <rule id="_rb_base">
        <inputEntry id="_rb_base_i1"><text>-</text></inputEntry>
        <inputEntry id="_rb_base_i2"><text>-</text></inputEntry>
        <inputEntry id="_rb_base_i3"><text>-</text></inputEntry>
        <outputEntry id="_rb_base_o"><text>0</text></outputEntry>
      </rule>
    </decisionTable>
  </decision>

  <decision id="_dec_data" name="DataReferenciaCalculada">
    <variable id="_var_data_calc" name="DataReferenciaCalculada" typeRef="date"/>
    <informationRequirement id="_ir_d_base"><requiredInput href="#_in_data"/></informationRequirement>
    <literalExpression id="_le_data" typeRef="date">
      <text>date(dataBase) + duration("P10D")</text>
    </literalExpression>
  </decision>

  <decision id="_dec_final" name="DecisaoCreditoFinal">
    <variable id="_var_final" name="DecisaoCreditoFinal" typeRef="string"/>
    <informationRequirement id="_ir_f_perfil"><requiredDecision href="#_dec_perfil"/></informationRequirement>
    <informationRequirement id="_ir_f_bonus"><requiredDecision href="#_dec_bonus"/></informationRequirement>
    <literalExpression id="_le_final" typeRef="string">
      <text>if (PontuacaoPerfil + BonusRelacionamento) &gt;= ${vipCutoff} then "APROVADO_VIP" else if (PontuacaoPerfil + BonusRelacionamento) &gt;= 600 then "APROVADO" else if (PontuacaoPerfil + BonusRelacionamento) &gt;= 350 then "REVISAO" else "NEGADO"</text>
    </literalExpression>
  </decision>

  <dmndi:DMNDI>
    <dmndi:DMNDiagram id="_diagram_scorecard" name="Scorecard DRD">
      <dmndi:DMNShape id="_sh_final" dmnElementRef="_dec_final">
        <dc:Bounds x="320" y="60" width="220" height="80"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_perfil" dmnElementRef="_dec_perfil">
        <dc:Bounds x="140" y="210" width="200" height="80"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_bonus" dmnElementRef="_dec_bonus">
        <dc:Bounds x="420" y="210" width="220" height="80"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_data" dmnElementRef="_dec_data">
        <dc:Bounds x="700" y="210" width="220" height="80"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_idade" dmnElementRef="_in_idade">
        <dc:Bounds x="60" y="370" width="150" height="60"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_renda" dmnElementRef="_in_renda">
        <dc:Bounds x="230" y="370" width="150" height="60"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_rel" dmnElementRef="_in_rel">
        <dc:Bounds x="400" y="370" width="170" height="60"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_prod" dmnElementRef="_in_produtos">
        <dc:Bounds x="590" y="370" width="150" height="60"/>
      </dmndi:DMNShape>
      <dmndi:DMNShape id="_sh_in_data" dmnElementRef="_in_data">
        <dc:Bounds x="760" y="370" width="150" height="60"/>
      </dmndi:DMNShape>
      <dmndi:DMNEdge id="_ed_f_p" dmnElementRef="_ir_f_perfil">
        <di:waypoint x="240" y="210"/><di:waypoint x="390" y="140"/>
      </dmndi:DMNEdge>
      <dmndi:DMNEdge id="_ed_f_b" dmnElementRef="_ir_f_bonus">
        <di:waypoint x="530" y="210"/><di:waypoint x="470" y="140"/>
      </dmndi:DMNEdge>
      <dmndi:DMNEdge id="_ed_p_i" dmnElementRef="_ir_p_idade">
        <di:waypoint x="135" y="370"/><di:waypoint x="210" y="290"/>
      </dmndi:DMNEdge>
      <dmndi:DMNEdge id="_ed_p_r" dmnElementRef="_ir_p_renda">
        <di:waypoint x="305" y="370"/><di:waypoint x="270" y="290"/>
      </dmndi:DMNEdge>
      <dmndi:DMNEdge id="_ed_b_rel" dmnElementRef="_ir_b_rel">
        <di:waypoint x="485" y="370"/><di:waypoint x="505" y="290"/>
      </dmndi:DMNEdge>
      <dmndi:DMNEdge id="_ed_b_p" dmnElementRef="_ir_b_prod">
        <di:waypoint x="665" y="370"/><di:waypoint x="570" y="290"/>
      </dmndi:DMNEdge>
      <dmndi:DMNEdge id="_ed_d_b" dmnElementRef="_ir_d_base">
        <di:waypoint x="835" y="370"/><di:waypoint x="810" y="290"/>
      </dmndi:DMNEdge>
    </dmndi:DMNDiagram>
  </dmndi:DMNDI>
</definitions>`;
}

async function getNativeDraftVersion(key: string): Promise<number | null> {
  const cur = await reqJson(`${CP_URL}/api/v1/engines/${key}/draft`, 'GET');
  if (cur.status === 404) return null;
  expect(cur.status, cur.text).toBe(200);
  return cur.json.version;
}

async function getKieDraftVersion(key: string): Promise<number | null> {
  const cur = await reqJson(`${CP_URL}/api/v1/kie-engines/${key}/draft`, 'GET');
  if (cur.status === 404) return null;
  expect(cur.status, cur.text).toBe(200);
  return cur.json.version;
}

test('Demo Categoria 2 — Motores Apache KIE DMN (VAR-02.1 a VAR-02.5)', async ({ page }) => {
  mkdirSync(EVIDENCE_DIR, { recursive: true });
  const runId = Date.now().toString(36);
  const evidences: ScenarioEvidence[] = [];

  async function runScenario(
    id: string,
    title: string,
    rules: string,
    howToInspect: string,
    fn: () => Promise<{ observedHttp: string; details: string }>,
  ): Promise<void> {
    const start = Date.now();
    try {
      const outcome = await fn();
      evidences.push({
        id,
        title,
        rules,
        status: 'PASS',
        observedHttp: outcome.observedHttp,
        durationMs: Date.now() - start,
        details: outcome.details,
        howToInspect,
      });
    } catch (err) {
      evidences.push({
        id,
        title,
        rules,
        status: 'FAIL',
        observedHttp: 'ERROR',
        durationMs: Date.now() - start,
        details: err instanceof Error ? err.message : String(err),
        howToInspect,
      });
      throw err;
    }
  }

  let vBase = 0;
  let vBaseSha = '';
  let vNext = 0;
  let vRollback = 0;

  try {
    // VAR-02.1 — Coexistência da mesma engineKey em NATIVE e APACHE_KIE_DMN
    await runScenario(
      'VAR-02.1',
      'Coexistência do mesmo engineKey em NATIVE e APACHE_KIE_DMN',
      'RN-013, RN-016 · US-009, US-014',
      `${PORTAL_URL}/topology?motor=${COEX_KEY}`,
      async () => {
        // NATIVE
        const exNative = await reqJson(`${CP_URL}/api/v1/engines/${COEX_KEY}`, 'GET');
        if (exNative.status === 404) {
          const cr = await reqJson(`${CP_URL}/api/v1/engines`, 'POST', {
            engineKey: COEX_KEY,
            name: 'Demo Cat 2 — Coexistência (Nativo)',
            description: 'Mesma chave usada também em APACHE_KIE_DMN',
            inputFields: [{ name: 'score', type: 'NUMBER', required: true, description: 'Score' }],
            outputFields: [{ name: 'decisao', type: 'STRING', description: 'Decisão nativa' }],
          });
          expect(cr.status, cr.text).toBe(201);
        }
        const nVer = await getNativeDraftVersion(COEX_KEY);
        const nDraft = await reqJson(`${CP_URL}/api/v1/engines/${COEX_KEY}/draft`, 'PUT', {
          ruleType: 'DECISION_TABLE',
          hitPolicy: 'FIRST',
          rules: [
            {
              id: 'r-nativo',
              order: 0,
              priority: 10,
              description: 'Aprovacao nativa',
              enabled: true,
              conditions: [{ field: 'score', operator: 'GREATER_OR_EQUAL', value: 700 }],
              outputs: { decisao: 'APROVADO_NATIVO' },
            },
            {
              id: 'r-nativo-fb',
              order: 1,
              priority: 0,
              description: 'Fallback nativo',
              enabled: true,
              conditions: [],
              outputs: { decisao: 'NEGADO_NATIVO' },
            },
          ],
          defaultOutput: {},
          version: nVer,
        });
        expect(nDraft.status, nDraft.text).toBe(200);
        const nPub = await reqJson(
          `${CP_URL}/api/v1/engines/${COEX_KEY}/publish`,
          'POST',
          { expectedDraftVersion: nDraft.json.version, releaseNotes: `Coex NATIVE (${runId})` },
          { 'Idempotency-Key': `demo-cat2-coex-n-${runId}` },
        );
        expect([200, 201]).toContain(nPub.status);

        // APACHE_KIE_DMN (mesma engineKey!)
        const exKie = await reqJson(`${CP_URL}/api/v1/kie-engines/${COEX_KEY}`, 'GET');
        if (exKie.status === 404) {
          const cr = await reqJson(`${CP_URL}/api/v1/kie-engines`, 'POST', {
            engineKey: COEX_KEY,
            name: 'Demo Cat 2 — Coexistência (DMN)',
            description: 'Mesma chave usada também em NATIVE',
            modelNamespace: 'https://plataforma-decisao.local/dmn/demo-cat2-coexistencia',
            modelName: 'CoexistenciaDMN',
          });
          expect(cr.status, cr.text).toBe(201);
        }
        const kVer = await getKieDraftVersion(COEX_KEY);
        const kDraft = await reqJson(`${CP_URL}/api/v1/kie-engines/${COEX_KEY}/draft`, 'PUT', {
          dmnXml: buildCoexDmnXml(),
          version: kVer,
        });
        expect(kDraft.status, kDraft.text).toBe(200);
        const kPub = await reqJson(
          `${CP_URL}/api/v1/kie-engines/${COEX_KEY}/publish`,
          'POST',
          { expectedDraftVersion: kDraft.json.version, releaseNotes: `Coex DMN (${runId})` },
          { 'Idempotency-Key': `demo-cat2-coex-k-${runId}` },
        );
        expect([200, 201]).toContain(kPub.status);

        // Aguarda runtimes (:8081 NATIVE e :8091 APACHE_KIE_DMN) convergirem e aparecerem na topologia
        await expect
          .poll(async () => (await reqJson(`${RT_NATIVE_COEX_URL}/api/v1/runtime/info`, 'GET')).json?.activeVersion, {
            timeout: 30_000,
          })
          .toBe(nPub.json.versionNumber);

        await expect
          .poll(async () => (await reqJson(`${RT_KIE_COEX_URL}/api/v1/runtime/info`, 'GET')).json?.activeVersion, {
            timeout: 35_000,
          })
          .toBe(kPub.json.versionNumber);

        await expect
          .poll(
            async () => {
              const topo = await reqJson(`${CP_URL}/api/v1/topology?engineKey=${COEX_KEY}`, 'GET');
              if (topo.status !== 200) return false;
              const engines = topo.json?.engines || [];
              const hasNative = engines.some((e: any) => e.engineType === 'NATIVE' && e.onlineCount >= 1 && e.outOfSyncCount === 0);
              const hasKie = engines.some((e: any) => e.engineType === 'APACHE_KIE_DMN' && e.onlineCount >= 1 && e.outOfSyncCount === 0);
              return hasNative && hasKie;
            },
            { timeout: 30_000 },
          )
          .toBe(true);

        const evNative = await reqJson(`${RT_NATIVE_COEX_URL}/api/v1/evaluate`, 'POST', { input: { score: 760 } });
        const evKie = await reqJson(`${RT_KIE_COEX_URL}/api/v1/evaluate`, 'POST', { input: { score: 760 } });
        expect(evNative.json.output.decisao).toBe('APROVADO_NATIVO');
        expect(evKie.json.outputs.DecisaoDMN).toBe('APROVADO_DMN');

        return {
          observedHttp: '201 / 200 OK (NATIVE & APACHE_KIE_DMN)',
          details: `Chave '${COEX_KEY}' ativa simultaneamente em NATIVE v${nPub.json.versionNumber} (:8081) e APACHE_KIE_DMN v${kPub.json.versionNumber} (:8091), ambas ONLINE e SYNCHRONIZED.`,
        };
      },
    );

    // VAR-02.2 — DRD multi-nó + Scorecard COLLECT SUM + avaliação parcial (decisionNames)
    await runScenario(
      'VAR-02.2',
      'DRD multi-nó + Scorecard COLLECT SUM + decisionNames',
      'RN-014, RN-015 · US-011, US-013, US-015',
      `${PORTAL_URL}/kie-engines/${SCORECARD_KEY}/sandbox`,
      async () => {
        const exSc = await reqJson(`${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}`, 'GET');
        if (exSc.status === 404) {
          const cr = await reqJson(`${CP_URL}/api/v1/kie-engines`, 'POST', {
            engineKey: SCORECARD_KEY,
            name: 'Demo Cat 2 — Scorecard DRD (DMN)',
            description: 'DRD multi-nó com COLLECT SUM, FEEL list contains e decisão temporal',
            modelNamespace: SCORECARD_NS,
            modelName: 'DemoCat2ScorecardDRD',
          });
          expect(cr.status, cr.text).toBe(201);
        }
        const sVer = await getKieDraftVersion(SCORECARD_KEY);
        const sDraft = await reqJson(`${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/draft`, 'PUT', {
          dmnXml: buildScorecardDmnXml(800),
          version: sVer,
        });
        expect(sDraft.status, sDraft.text).toBe(200);

        const sPub = await reqJson(
          `${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/publish`,
          'POST',
          { expectedDraftVersion: sDraft.json.version, releaseNotes: `Scorecard DRD vBase (${runId})` },
          { 'Idempotency-Key': `demo-cat2-sc-base-${runId}` },
        );
        expect(sPub.status, sPub.text).toBe(201);
        vBase = sPub.json.versionNumber;
        vBaseSha = sPub.json.checksumSha256;

        await expect
          .poll(async () => (await reqJson(`${RT_KIE_SCORECARD_URL}/api/v1/runtime/info`, 'GET')).json?.activeVersion, {
            timeout: 35_000,
          })
          .toBe(vBase);

        const input = {
          idade: 35,
          rendaMensal: 9000,
          relacionamentoMeses: 48,
          produtosAtivos: ['CONTA_CORRENTE', 'INVESTIMENTOS'],
          dataBase: '2026-12-30',
        };

        // Execucao completa do DRD
        const full = await reqJson(`${RT_KIE_SCORECARD_URL}/api/v1/evaluate`, 'POST', {
          input,
          decisionNames: [],
        });
        expect(full.status, full.text).toBe(200);
        expect(full.json.outputs.PontuacaoPerfil).toBe(650);
        expect(full.json.outputs.BonusRelacionamento).toBe(300);
        expect(full.json.outputs.DecisaoCreditoFinal).toBe('APROVADO_VIP');
        expect(String(full.json.outputs.DataReferenciaCalculada)).toContain('2027-01-09');

        // Execucao parcial (decisionNames = ['PontuacaoPerfil'])
        const partial = await reqJson(`${RT_KIE_SCORECARD_URL}/api/v1/evaluate`, 'POST', {
          input,
          decisionNames: ['PontuacaoPerfil'],
        });
        expect(partial.status, partial.text).toBe(200);
        expect(partial.json.outputs.PontuacaoPerfil).toBe(650);
        expect(partial.json.outputs.DecisaoCreditoFinal).toBeUndefined();
        expect(partial.json.outputs.DataReferenciaCalculada).toBeUndefined();

        return {
          observedHttp: '200 OK (DRD completo & parcial)',
          details: 'PontuacaoPerfil=650 + BonusRelacionamento=300 -> APROVADO_VIP; data FEEL=+10d -> 2027-01-09; parcial avaliou apenas PontuacaoPerfil.',
        };
      },
    );

    // VAR-02.3 — Variações de hardening XML DMN
    await runScenario(
      'VAR-02.3',
      'Hardening XML DMN (> 512 KB, XXE e modelo inválido)',
      'RN-014 · US-010, US-012',
      `${PORTAL_URL}/kie-engines/${SCORECARD_KEY}/editor`,
      async () => {
        const beforeDraft = await reqJson(`${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/draft`, 'GET');
        expect(beforeDraft.status).toBe(200);
        const savedVersion = beforeDraft.json.version;

        // 1. Payload > 512 KB (535 KB)
        const hugeXml = `<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/" name="Big"><!--${'A'.repeat(540_000)}--></definitions>`;
        const tooLarge = await reqJson(`${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/draft`, 'PUT', {
          dmnXml: hugeXml,
          version: savedVersion,
        });
        expect(tooLarge.status, tooLarge.text).toBe(400);
        expect(tooLarge.json?.code).toBe('DMN_PAYLOAD_TOO_LARGE');

        // 2. XXE (DOCTYPE / ENTITY)
        const xxe = await reqJson(`${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/draft`, 'PUT', {
          dmnXml: '<!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><definitions/>',
          version: savedVersion,
        });
        expect(xxe.status, xxe.text).toBe(400);
        expect(xxe.json?.code).toBe('DMN_SECURITY_VIOLATION');

        // 3. Modelo sem <decision>
        const invalid = await reqJson(`${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/draft`, 'PUT', {
          dmnXml: `<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/" name="SemDecisao" namespace="${SCORECARD_NS}"/>`,
          version: savedVersion,
        });
        expect(invalid.status, invalid.text).toBe(422);
        expect(invalid.json?.code).toBe('INVALID_DMN_MODEL');

        // Confirma preservacao do rascunho anterior
        const afterDraft = await reqJson(`${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/draft`, 'GET');
        expect(afterDraft.json.version).toBe(savedVersion);

        return {
          observedHttp: '400 (512KB) / 400 (XXE) / 422 (INVALID_DMN_MODEL)',
          details: `Os 3 vetores foram rejeitados sem corromper o rascunho ativo (version=${savedVersion} preservada).`,
        };
      },
    );

    // VAR-02.4 — Diff XML/estrutural DMN e Rollback pré-compilado
    await runScenario(
      'VAR-02.4',
      'Diff XML/estrutural DMN e Rollback pré-compilado',
      'RN-015, RN-019 · US-013, US-018',
      `${PORTAL_URL}/kie-engines/${SCORECARD_KEY}/versions`,
      async () => {
        const curVer = await getKieDraftVersion(SCORECARD_KEY);
        const upd = await reqJson(`${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/draft`, 'PUT', {
          dmnXml: buildScorecardDmnXml(980),
          version: curVer,
        });
        expect(upd.status, upd.text).toBe(200);

        const pubNext = await reqJson(
          `${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/publish`,
          'POST',
          { expectedDraftVersion: upd.json.version, releaseNotes: `Corte VIP elevado para 980 (${runId})` },
          { 'Idempotency-Key': `demo-cat2-sc-next-${runId}` },
        );
        expect(pubNext.status, pubNext.text).toBe(201);
        vNext = pubNext.json.versionNumber;

        const diff = await reqJson(
          `${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/versions/diff?from=${vBase}&to=${vNext}`,
          'GET',
        );
        expect(diff.status, diff.text).toBe(200);
        expect(diff.text).toContain('980');

        await expect
          .poll(async () => (await reqJson(`${RT_KIE_SCORECARD_URL}/api/v1/runtime/info`, 'GET')).json?.activeVersion, {
            timeout: 35_000,
          })
          .toBe(vNext);

        const input = {
          idade: 35,
          rendaMensal: 9000,
          relacionamentoMeses: 48,
          produtosAtivos: ['CONTA_CORRENTE', 'INVESTIMENTOS'],
          dataBase: '2026-12-30',
        };
        const evNext = await reqJson(`${RT_KIE_SCORECARD_URL}/api/v1/evaluate`, 'POST', { input });
        expect(evNext.json.outputs.DecisaoCreditoFinal).toBe('APROVADO');

        // Rollback para vBase -> cria vRollback com mesmo SHA-256 e recompila no runtime
        const rb = await reqJson(
          `${CP_URL}/api/v1/kie-engines/${SCORECARD_KEY}/versions/${vBase}/rollback`,
          'POST',
          { reason: 'Demo Categoria 2 - restaura corte VIP 800', expectedLatestVersion: vNext },
          { 'Idempotency-Key': `demo-cat2-sc-rb-${runId}` },
        );
        expect(rb.status, rb.text).toBe(201);
        vRollback = rb.json.versionNumber;
        expect(vRollback).toBe(vNext + 1);
        expect(rb.json.rollbackOfVersion).toBe(vBase);
        expect(rb.json.checksumSha256).toBe(vBaseSha);

        await expect
          .poll(
            async () => {
              const info = await reqJson(`${RT_KIE_SCORECARD_URL}/api/v1/runtime/info`, 'GET');
              return info.json?.activeVersion === vRollback && Number(info.json?.compilationTimeMs) > 0;
            },
            { timeout: 35_000 },
          )
          .toBe(true);

        const evRb = await reqJson(`${RT_KIE_SCORECARD_URL}/api/v1/evaluate`, 'POST', { input });
        expect(evRb.json.ruleVersion).toBe(vRollback);
        expect(evRb.json.outputs.DecisaoCreditoFinal).toBe('APROVADO_VIP');
        const rtInfo = await reqJson(`${RT_KIE_SCORECARD_URL}/api/v1/runtime/info`, 'GET');

        return {
          observedHttp: '201 / 200 (diff) / 201 (rollback)',
          details: `Score 950: v${vBase}=APROVADO_VIP -> v${vNext}=APROVADO -> rollback v${vRollback}=APROVADO_VIP (pré-compilado em ${rtInfo.json.compilationTimeMs} ms).`,
        };
      },
    );

    // VAR-02.5 — Editor Visual DMN editável vs Gaveta Read-Only (Chromium real)
    await runScenario(
      'VAR-02.5',
      'Editor Visual DMN editável vs Gaveta Read-Only',
      'RN-006, RN-014 · US-010, US-012',
      `${PORTAL_URL}/kie-engines/${SCORECARD_KEY}/editor`,
      async () => {
        const serverErrors: string[] = [];
        page.on('response', (res) => {
          if (res.status() >= 500) serverErrors.push(`${res.status()} ${res.url()}`);
        });

        await page.goto(`${PORTAL_URL}/kie-engines/${SCORECARD_KEY}/editor`, { waitUntil: 'networkidle' });
        await expect(page.locator('.visual-host__loading')).toHaveCount(0, { timeout: 25_000 });
        await expect(page.getByText('Não foi possível renderizar este XML no editor visual DMN')).toHaveCount(0);
        await expect(page.frameLocator('#dmn-editor-standalone').getByText('PontuacaoPerfil').first()).toBeVisible({
          timeout: 30_000,
        });
        await page.screenshot({ path: join(EVIDENCE_DIR, '01-editor-visual-dmn.png'), fullPage: true });

        await page.getByRole('tab', { name: 'Código XML (.dmn)' }).click();
        const xmlTextarea = page.locator('#dmn-xml-editor');
        await expect(xmlTextarea).toBeVisible();
        await expect(xmlTextarea).toHaveValue(/PontuacaoPerfil/);
        await page.screenshot({ path: join(EVIDENCE_DIR, '02-editor-xml-dmn.png'), fullPage: true });

        await page.goto(`${PORTAL_URL}/kie-engines/${SCORECARD_KEY}/versions`, { waitUntil: 'networkidle' });
        const row = page.locator(`tbody tr[data-version="${vRollback}"]`);
        await expect(row).toBeVisible();
        await row.getByRole('button', { name: 'Visualizar snapshot' }).click();

        const drawer = page.locator('app-kie-version-snapshot-drawer aside[role="dialog"]');
        await expect(drawer).toBeVisible();
        await expect(drawer).toContainText('Snapshot DMN somente leitura');
        await expect(drawer).toContainText(/[0-9a-f]{64}/);
        await expect(drawer.getByRole('button', { name: /Salvar|Excluir|Editar/i })).toHaveCount(0);
        await expect(drawer.locator('.visual-host__loading')).toHaveCount(0, { timeout: 25_000 });
        await expect(drawer.locator('.viewer-fallback')).toHaveCount(0);
        await expect(drawer.frameLocator('#dmn-editor-standalone').getByText('PontuacaoPerfil').first()).toBeVisible({
          timeout: 30_000,
        });
        await page.screenshot({ path: join(EVIDENCE_DIR, '03-gaveta-readonly-dmn.png'), fullPage: true });
        await drawer.getByRole('tab', { name: 'XML DMN (somente leitura)' }).click();
        await expect(drawer.locator('pre.xml-pre')).toContainText('PontuacaoPerfil');
        await drawer.press('Escape');

        await page.goto(`${PORTAL_URL}/kie-engines/topology`, { waitUntil: 'networkidle' });
        await expect(page.locator('main')).toContainText(SCORECARD_KEY);
        await page.screenshot({ path: join(EVIDENCE_DIR, '04-topologia-dmn.png'), fullPage: true });

        await page.goto(`${PORTAL_URL}/topology?motor=${COEX_KEY}`, { waitUntil: 'networkidle' });
        await expect(page.locator('main')).toContainText(COEX_KEY);
        await page.screenshot({ path: join(EVIDENCE_DIR, '05-coexistencia-topologia.png'), fullPage: true });

        expect(serverErrors, `Erros 5xx no Portal: ${serverErrors.join('; ')}`).toEqual([]);

        return {
          observedHttp: '200 OK (0 erros 5xx no Portal)',
          details: 'Editor visual DMN carregado em iframe lazy, alternância Diagrama<->XML confirmada, gaveta somente leitura sem controles de edição validada.',
        };
      },
    );
  } finally {
    const passed = evidences.filter((e) => e.status === 'PASS').length;
    const totalMs = evidences.reduce((acc, e) => acc + e.durationMs, 0);
    writeFileSync(
      join(EVIDENCE_DIR, 'variacoes-categoria-2.json'),
      JSON.stringify(
        {
          categoria: 'Categoria 2 — Motores Apache KIE DMN (APACHE_KIE_DMN)',
          runId,
          executedAt: new Date().toISOString(),
          engines: { coexistence: COEX_KEY, scorecard: SCORECARD_KEY },
          versions: { vBase, vNext, vRollback, vBaseSha },
          passed,
          total: evidences.length,
          totalMs,
          scenarios: evidences,
        },
        null,
        2,
      ),
      'utf-8',
    );

    const md = [
      '# Relatório da Demo — Categoria 2 (Motores Apache KIE DMN)',
      '',
      `- **Data:** ${new Date().toISOString()}`,
      `- **Run ID:** \`${runId}\``,
      `- **Resultado:** **${passed}/${evidences.length} cenários PASS** (${totalMs} ms)`,
      `- **Motores inspecionáveis:** \`${COEX_KEY}\` (\`:8081\` NATIVE + \`:8091\` DMN) e \`${SCORECARD_KEY}\` (\`:8092\` DMN)`,
      `- **Versões Scorecard nesta rodada:** \`v${vBase}\` → \`v${vNext}\` → rollback \`v${vRollback}\` (de \`v${vBase}\`)`,
      '',
      '| ID | Cenário | Regras | Status | HTTP Observado | Duração (ms) | Detalhes | Onde Conferir |',
      '| :--- | :--- | :--- | :---: | :--- | :---: | :--- | :--- |',
      ...evidences.map(
        (e) =>
          `| \`${e.id}\` | ${e.title} | ${e.rules} | **${e.status}** | ${e.observedHttp} | ${e.durationMs} | ${e.details.replace(/\r?\n/g, ' ').replace(/\|/g, '/')} | ${e.howToInspect} |`,
      ),
      '',
    ].join('\n');
    writeFileSync(join(EVIDENCE_DIR, 'relatorio-demo-categoria-2.md'), md, 'utf-8');
  }
});
