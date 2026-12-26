import { createHmac } from 'node:crypto';
import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, test } from '@playwright/test';

const CP_URL = (process.env['CONTROL_PLANE_URL'] || 'http://localhost:8080').replace(/\/$/, '');
const PORTAL_URL = (process.env['PORTAL_URL'] || 'http://localhost:4200').replace(/\/$/, '');
const RT_NATIVE_URL = (process.env['RUNTIME_NATIVE_URL'] || 'http://localhost:8081').replace(/\/$/, '');
const RT_KIE_URL = (process.env['RUNTIME_KIE_URL'] || 'http://localhost:8091').replace(/\/$/, '');
const GW_URL = (process.env['GATEWAY_URL'] || 'http://localhost:8088').replace(/\/$/, '');
const EVIDENCE_DIR = process.env['EVIDENCE_DIR'] || join(process.cwd(), '..', '..', 'evidencias-revalidacao', 'latest');
const NATIVE_KEY = process.env['REVAL_NATIVE_KEY'] || 'reval-credito-nativo';
const KIE_KEY = process.env['REVAL_KIE_KEY'] || 'reval-credito-dmn';
const WEBHOOK_SECRET_VALUE = process.env['REVAL_WEBHOOK_SECRET'] || 'reval-webhook-secret-local-only';

interface PhaseResult {
  phase: string;
  stories: string;
  status: 'PASS' | 'FAIL';
  durationMs: number;
  notes: string;
}

function buildDmnXml(cutoff: number, namespace = 'https://plataforma-decisao.local/dmn/reval-credito-dmn'): string {
  return `<?xml version="1.0" encoding="UTF-8"?>
<dmn:definitions xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                 xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
                 id="def_reval"
                 name="RevalCreditoDRD"
                 namespace="${namespace}">
  <dmn:inputData id="in_score" name="score">
    <dmn:variable id="var_score" name="score" typeRef="number"/>
  </dmn:inputData>
  <dmn:decision id="dec_status" name="decisao">
    <dmn:variable id="var_decisao" name="decisao" typeRef="string"/>
    <dmn:informationRequirement id="ir_score">
      <dmn:requiredInput href="#in_score"/>
    </dmn:informationRequirement>
    <dmn:decisionTable id="dt_reval" hitPolicy="FIRST">
      <dmn:input id="inp_1">
        <dmn:inputExpression id="ie_1" typeRef="number">
          <dmn:text>score</dmn:text>
        </dmn:inputExpression>
      </dmn:input>
      <dmn:output id="out_1" name="decisao" typeRef="string"/>
      <dmn:rule id="r1">
        <dmn:inputEntry id="i1"><dmn:text>&gt;= ${cutoff}</dmn:text></dmn:inputEntry>
        <dmn:outputEntry id="o1"><dmn:text>"APROVADO"</dmn:text></dmn:outputEntry>
      </dmn:rule>
      <dmn:rule id="r2">
        <dmn:inputEntry id="i2"><dmn:text>-</dmn:text></dmn:inputEntry>
        <dmn:outputEntry id="o2"><dmn:text>"NEGADO"</dmn:text></dmn:outputEntry>
      </dmn:rule>
    </dmn:decisionTable>
  </dmn:decision>
</dmn:definitions>`;
}

const MINIMAL_SCORECARD_PMML = `<?xml version="1.0" encoding="UTF-8"?>
<PMML xmlns="http://www.dmg.org/PMML-4_4" version="4.4">
  <Header/>
  <DataDictionary>
    <DataField name="score" optype="continuous" dataType="double"/>
  </DataDictionary>
  <RegressionModel modelName="revalReg" functionName="regression">
    <MiningSchema>
      <MiningField name="score" usageType="active"/>
    </MiningSchema>
    <Output>
      <OutputField name="scoreAjustado" feature="predictedValue" dataType="double"/>
    </Output>
    <RegressionTable intercept="10.0">
      <NumericPredictor name="score" coefficient="1.0"/>
    </RegressionTable>
  </RegressionModel>
</PMML>`;

async function reqJson(
  url: string,
  method: string,
  tenantId: string,
  body?: unknown,
  extraHeaders: Record<string, string> = {},
): Promise<{ status: number; text: string; json: any; headers: Headers }> {
  const headers: Record<string, string> = {
    'X-Tenant-Id': tenantId,
    ...extraHeaders,
  };
  let payload: BodyInit | undefined;
  if (body !== undefined) {
    if (body instanceof FormData || typeof body === 'string') {
      payload = body;
      if (typeof body === 'string' && !headers['Content-Type']) {
        headers['Content-Type'] = 'application/json';
      }
    } else {
      headers['Content-Type'] = 'application/json';
      payload = JSON.stringify(body);
    }
  }
  const resp = await fetch(url, { method, headers, body: payload });
  const text = await resp.text();
  let json: any = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = null;
  }
  return { status: resp.status, text, json, headers: resp.headers };
}

test('Revalidação completa da plataforma (EP-001..EP-009 / US-001..US-030)', async ({ page }) => {
  const runId = Date.now().toString(36);
  const tenantA = `reval-a-${runId}`;
  const tenantB = `reval-b-${runId}`;
  const connectorKey = `reval-conn-${runId}`;
  const pmmlKey = `reval-pmml-${runId}`;
  const results: PhaseResult[] = [];

  async function runPhase(phase: string, stories: string, fn: () => Promise<string>): Promise<void> {
    const start = Date.now();
    try {
      const notes = await fn();
      results.push({ phase, stories, status: 'PASS', durationMs: Date.now() - start, notes });
    } catch (err) {
      results.push({
        phase,
        stories,
        status: 'FAIL',
        durationMs: Date.now() - start,
        notes: err instanceof Error ? err.message : String(err),
      });
      throw err;
    }
  }

  try {
    // Fase 1 — Multi-tenancy lógico (US-030)
    await runPhase('1. Multi-Tenancy Lógico', 'US-030 / RN-031', async () => {
      const tenants = await reqJson(`${CP_URL}/api/v1/tenants`, 'GET', 'default');
      expect(tenants.status).toBe(200);
      expect(tenants.text).toContain('"default"');

      expect((await reqJson(`${CP_URL}/api/v1/tenants`, 'POST', 'default', {
        tenantId: tenantA, displayName: 'Reval A', description: 'Tenant A revalidacao',
      })).status).toBe(201);
      expect((await reqJson(`${CP_URL}/api/v1/tenants`, 'POST', 'default', {
        tenantId: tenantB, displayName: 'Reval B', description: 'Tenant B revalidacao',
      })).status).toBe(201);
      return `Tenants default, ${tenantA} e ${tenantB} verificados`;
    });

    // Fase 2 — Ciclo completo Motor Nativo (US-001..US-004, US-019)
    await runPhase('2. Motor Nativo CRUD, Draft, Análise, Sandbox e Publicação', 'US-001..US-004, US-019', async () => {
      const engineBody = {
        engineKey: NATIVE_KEY,
        name: 'Credito Revalidacao Nativo',
        description: 'Motor de revalidacao completa',
        inputFields: [
          { name: 'score', type: 'NUMBER', required: true, description: 'score' },
          { name: 'cpf', type: 'STRING', required: false, description: 'cpf', pii: true },
        ],
        outputFields: [
          { name: 'decisao', type: 'STRING', description: 'decisao' },
        ],
        auditPolicy: { enabled: true, captureInput: true, captureOutput: true, captureTrace: true, retentionDays: 30, sampleRate: 1.0, maskedFields: ['cpf'] },
      };
      // Cria no tenant "default" (monitorado pelo engine-runtime :8081)
      const existing = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}`, 'GET', 'default');
      if (existing.status === 404) {
        const created = await reqJson(`${CP_URL}/api/v1/engines`, 'POST', 'default', engineBody);
        expect(created.status).toBe(201);
        expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}`, 'PUT', 'default', {
          ...engineBody, version: created.json.version,
        })).status).toBe(200);
      } else {
        expect(existing.status).toBe(200);
      }
      // Garante isolamento cross-tenant: mesma engineKey não existe em tenantB
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}`, 'GET', tenantB)).status).toBe(404);
      // Cria em tenantA também para teste de promoção/cenários
      expect((await reqJson(`${CP_URL}/api/v1/engines`, 'POST', tenantA, engineBody)).status).toBe(201);

      const getDraft = async (tenant: string) => reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/draft`, 'GET', tenant);
      const saveDraft = async (tenant: string, cutoff: number) => {
        const cur = await getDraft(tenant);
        return reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/draft`, 'PUT', tenant, {
          ruleType: 'DECISION_TABLE',
          hitPolicy: 'FIRST',
          rules: [
            {
              id: 'r1', order: 0, priority: 0, description: 'Aprova', enabled: true,
              conditions: [{ field: 'score', operator: 'GREATER_OR_EQUAL', value: cutoff }],
              outputs: { decisao: 'APROVADO' },
            },
            {
              id: 'r2', order: 1, priority: 1, description: 'Fallback', enabled: true,
              conditions: [],
              outputs: { decisao: 'NEGADO' },
            },
          ],
          defaultOutput: { decisao: 'NEGADO' },
          version: cur.status === 200 ? cur.json.version : null,
        });
      };

      const d1 = await saveDraft('default', 700);
      expect(d1.status).toBe(200);
      expect((await saveDraft(tenantA, 700)).status).toBe(200);

      // Análise estática
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/draft/analyze`, 'POST', 'default', {})).status).toBe(200);

      // Sandbox DRAFT
      const sim = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/simulate`, 'POST', 'default', {
        target: 'DRAFT', input: { score: 750, cpf: '123.456.789-00' },
      });
      expect(sim.status).toBe(200);
      expect(sim.json.output.decisao).toBe('APROVADO');

      // Publica v1 e v2
      const pub1 = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/publish`, 'POST', 'default', {
        expectedDraftVersion: d1.json.version, releaseNotes: 'reval-v1',
      }, { 'Idempotency-Key': `reval-pub-n1-${runId}` });
      expect([200, 201]).toContain(pub1.status);
      const d2 = await saveDraft('default', 650);
      expect(d2.status).toBe(200);
      const pub2 = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/publish`, 'POST', 'default', {
        expectedDraftVersion: d2.json.version, releaseNotes: 'reval-v2',
      }, { 'Idempotency-Key': `reval-pub-n2-${runId}` });
      expect([200, 201]).toContain(pub2.status);

      // Publica v1 no tenantA para fase de promoção (sequência isolada por tenant)
      const dA = await getDraft(tenantA);
      const pubA = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/publish`, 'POST', tenantA, {
        expectedDraftVersion: dA.json.version, releaseNotes: 'tenant-a-v1',
      }, { 'Idempotency-Key': `reval-pub-a1-${runId}` });
      expect([200, 201], pubA.text).toContain(pubA.status);
      expect(pubA.json.versionNumber, `Esperado v1 isolado em tenantA, recebido ${pubA.json.versionNumber}`).toBe(1);

      // Imutabilidade 405
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/versions/1`, 'DELETE', 'default')).status).toBe(405);
      return `v${pub1.json.versionNumber} e v${pub2.json.versionNumber} publicadas; 405 imutabilidade OK`;
    });

    // Fase 3 — Ciclo completo Motor KIE DMN (US-009..US-012, US-019)
    await runPhase('3. Motor KIE DMN CRUD, Anti-XXE, Sandbox e Publicação', 'US-009..US-012, US-019', async () => {
      const existing = await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}`, 'GET', 'default');
      if (existing.status === 404) {
        expect((await reqJson(`${CP_URL}/api/v1/kie-engines`, 'POST', 'default', {
          engineKey: KIE_KEY,
          name: 'Credito Revalidacao DMN',
          description: 'Motor DMN de revalidacao',
          modelNamespace: 'https://plataforma-decisao.local/dmn/reval-credito-dmn',
          modelName: 'RevalCreditoDRD',
        })).status).toBe(201);
      }

      // Bloqueio anti-XXE
      const xxeXml = '<!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><definitions/>';
      expect((await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/draft`, 'PUT', 'default', { dmnXml: xxeXml })).status).toBe(400);

      const getD = () => reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/draft`, 'GET', 'default');
      const cur1 = await getD();
      const kd1 = await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/draft`, 'PUT', 'default', {
        dmnXml: buildDmnXml(700), version: cur1.status === 200 ? cur1.json.version : null,
      });
      expect(kd1.status).toBe(200);

      expect((await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/draft/analyze`, 'POST', 'default', {})).status).toBe(200);
      const simDmn = await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/simulate`, 'POST', 'default', {
        target: 'DRAFT', input: { score: 720 },
      });
      expect(simDmn.status).toBe(200);
      expect(simDmn.json.outputs.decisao).toBe('APROVADO');

      const p1 = await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/publish`, 'POST', 'default', {
        expectedDraftVersion: kd1.json.version, releaseNotes: 'reval-dmn-v1',
      }, { 'Idempotency-Key': `reval-pub-k1-${runId}` });
      expect([200, 201]).toContain(p1.status);

      const kd2 = await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/draft`, 'PUT', 'default', {
        dmnXml: buildDmnXml(650), version: kd1.json.version,
      });
      expect(kd2.status).toBe(200);
      const p2 = await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/publish`, 'POST', 'default', {
        expectedDraftVersion: kd2.json.version, releaseNotes: 'reval-dmn-v2',
      }, { 'Idempotency-Key': `reval-pub-k2-${runId}` });
      expect([200, 201]).toContain(p2.status);
      return `DMN v${p1.json.versionNumber} e v${p2.json.versionNumber} publicadas; XXE bloqueado`;
    });

    // Fase 4 — Diff, Regressão Multi-Tenant e Rollback Imutável (US-018, US-020)
    await runPhase('4. Diff Estrutural, Suíte de Regressão e Rollback', 'US-018, US-020', async () => {
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/versions/diff?from=1&to=2`, 'GET', 'default')).status).toBe(200);
      expect((await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/versions/diff?from=1&to=2`, 'GET', 'default')).status).toBe(200);

      // Isolamento multi-tenant de test_scenarios
      const scBody = {
        name: `reval-sc-${runId}`, description: 'Aprovacao', input: { score: 800 },
        expectedOutput: { decisao: 'APROVADO' }, expectedMatched: true, enabled: true,
      };
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/scenarios`, 'POST', 'default', scBody)).status).toBe(201);
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/scenarios`, 'POST', tenantA, scBody)).status).toBe(201);

      const run = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/scenarios/run`, 'POST', 'default', { target: 'DRAFT' });
      expect(run.status).toBe(200);
      expect(run.json.passedCount).toBeGreaterThanOrEqual(1);

      // Rollback v1 -> nova versão sequencial
      const rb = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/versions/1/rollback`, 'POST', 'default', {
        reason: 'Revalidacao rollback',
      }, { 'Idempotency-Key': `reval-rb-${runId}` });
      expect([200, 201]).toContain(rb.status);
      expect(rb.json.rollbackOfVersion).toBe(1);
      return `Diff nativo/DMN OK; regressão passou; rollback v${rb.json.versionNumber} de v1`;
    });

    // Fase 5 — Governança 4-olhos (US-021)
    await runPhase('5. Governança 4-Olhos (Maker-Checker)', 'US-021 / RN-022', async () => {
      const govKey = `reval-4e-${runId}`;
      const govCreateBody = {
        engineKey: govKey,
        name: 'Motor 4 Olhos Reval',
        description: 'Teste maker-checker',
        inputFields: [{ name: 'score', type: 'NUMBER', required: true, description: 's' }],
        outputFields: [{ name: 'decisao', type: 'STRING', description: 'd' }],
      };
      const govCreated = await reqJson(`${CP_URL}/api/v1/engines`, 'POST', 'default', govCreateBody);
      expect(govCreated.status).toBe(201);
      expect((await reqJson(`${CP_URL}/api/v1/engines/${govKey}`, 'PUT', 'default', {
        ...govCreateBody,
        version: govCreated.json.version,
        governancePolicy: { fourEyesRequired: true, allowSelfApproval: false },
      })).status).toBe(200);

      const d = await reqJson(`${CP_URL}/api/v1/engines/${govKey}/draft`, 'PUT', 'default', {
        ruleType: 'DECISION_TABLE',
        hitPolicy: 'FIRST',
        rules: [{ id: 'r1', order: 0, priority: 0, description: 'fb', enabled: true, conditions: [], outputs: { decisao: 'OK' } }],
        defaultOutput: { decisao: 'OK' },
      });
      expect(d.status).toBe(200);

      const pending = await reqJson(`${CP_URL}/api/v1/engines/${govKey}/publish`, 'POST', 'default', {
        expectedDraftVersion: d.json.version, releaseNotes: 'pendente',
      }, { 'X-Actor-Id': 'autor.reval' });
      expect(pending.status).toBe(202);
      const crId = pending.json.changeRequestId;
      expect(crId).toBeTruthy();

      // Autoaprovação bloqueada
      const selfApp = await reqJson(`${CP_URL}/api/v1/change-requests/${crId}/approve`, 'POST', 'default', {
        comment: 'auto',
      }, { 'X-Actor-Id': 'autor.reval' });
      expect(selfApp.status).toBe(403);

      // Segundo ator aprova
      const okApp = await reqJson(`${CP_URL}/api/v1/change-requests/${crId}/approve`, 'POST', 'default', {
        comment: 'aprovado',
      }, { 'X-Actor-Id': 'aprovador.reval' });
      expect(okApp.status).toBe(200);
      return `CR ${crId}: autoaprovação 403 e aprovação 4-olhos 200`;
    });

    // Fase 6 — Execution Plane, Gateway Central, Telemetria e Topologia (US-005, US-006, US-013, US-014, US-016, US-025)
    await runPhase('6. Runtimes Isolados, Gateway, Telemetria e Topologia', 'US-005, US-006, US-013, US-014, US-016, US-025', async () => {
      await expect.poll(async () => {
        const info = await reqJson(`${RT_NATIVE_URL}/api/v1/runtime/info`, 'GET', 'default');
        return info.status === 200 && info.json?.snapshotLoaded === true;
      }, { timeout: 30_000 }).toBe(true);

      await expect.poll(async () => {
        const info = await reqJson(`${RT_KIE_URL}/api/v1/runtime/info`, 'GET', 'default');
        return info.status === 200 && info.json?.snapshotLoaded === true;
      }, { timeout: 30_000 }).toBe(true);

      const evNative = await reqJson(`${RT_NATIVE_URL}/api/v1/evaluate`, 'POST', 'default', {
        input: { score: 800, cpf: '111.222.333-44' },
      });
      expect(evNative.status).toBe(200);
      expect(evNative.json.output.decisao).toBe('APROVADO');

      const evKie = await reqJson(`${RT_KIE_URL}/api/v1/evaluate`, 'POST', 'default', {
        input: { score: 800 },
      });
      expect(evKie.status).toBe(200);
      expect(evKie.json.outputs.decisao).toBe('APROVADO');

      const gwNative = await reqJson(`${GW_URL}/api/v1/gateway/evaluate/NATIVE/${NATIVE_KEY}`, 'POST', 'default', {
        input: { score: 800 },
      });
      expect(gwNative.status).toBe(200);
      expect(gwNative.json.output.decisao).toBe('APROVADO');

      const gwKie = await reqJson(`${GW_URL}/api/v1/gateway/evaluate/APACHE_KIE_DMN/${KIE_KEY}`, 'POST', 'default', {
        input: { score: 800 },
      });
      expect(gwKie.status).toBe(200);

      const nInfo = await reqJson(`${RT_NATIVE_URL}/api/v1/runtime/info`, 'GET', 'default');
      expect(nInfo.json.executionsLastMinute).toBeGreaterThanOrEqual(2);

      await expect.poll(async () => {
        const topo = await reqJson(`${CP_URL}/api/v1/topology`, 'GET', 'default');
        return topo.status === 200 && topo.json?.totalOnlineInstances >= 2;
      }, { timeout: 25_000 }).toBe(true);
      return `Runtimes e gateway 200 OK; execuções/min=${nInfo.json.executionsLastMinute}; topologia ONLINE`;
    });

    // Fase 7 — Experimentos, Backtesting, Auditoria LGPD e Analytics (US-022..US-024, US-026)
    await runPhase('7. Experimentos, Backtesting, Auditoria LGPD e Analytics', 'US-022..US-024, US-026', async () => {
      const exp = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/experiments`, 'POST', 'default', {
        mode: 'SPLIT', championVersion: 1, challengerVersion: 2, challengerPercentage: 50, routingKeyField: 'cpf',
      });
      expect([200, 201]).toContain(exp.status);
      const expId = exp.json.id;
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/experiments/${expId}/stop`, 'POST', 'default', {
        reason: 'Fim revalidacao',
      })).status).toBe(200);

      const form = new FormData();
      form.append('metadata', new Blob([JSON.stringify({
        name: `reval-bt-${runId}`, baselineVersion: 1, candidateTarget: 'PUBLISHED', candidateVersion: 2,
        primaryOutputField: 'decisao', sourceType: 'UPLOAD_CSV',
      })], { type: 'application/json' }));
      form.append('file', new Blob(['score,cpf\n750,111\n670,222\n500,333\n'], { type: 'text/csv' }), 'reval.csv');
      const bt = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/backtests`, 'POST', 'default', form);
      expect(bt.status).toBe(202);
      const jobId = bt.json.id;
      await expect.poll(async () => {
        const j = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/backtests/${jobId}`, 'GET', 'default');
        return j.json?.status;
      }, { timeout: 20_000 }).toBe('COMPLETED');

      expect((await reqJson(`${CP_URL}/api/v1/audit/decisions?engineKey=${NATIVE_KEY}`, 'GET', 'default')).status).toBe(200);
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/analytics/summary?window=24h`, 'GET', 'default')).status).toBe(200);
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/analytics/dead-rules?days=30`, 'GET', 'default')).status).toBe(200);
      return 'SPLIT criado/parado; backtest COMPLETED; audit & analytics 200 OK';
    });

    // Fase 8 — Conectores e Anti-SSRF (US-027)
    await runPhase('8. Conectores Gerenciados & Anti-SSRF', 'US-027 / RN-028', async () => {
      const ssrf = await reqJson(`${CP_URL}/api/v1/connectors`, 'POST', 'default', {
        connectorKey: `ssrf-${runId}`, name: 'SSRF', baseUrl: 'http://169.254.169.254', pathTemplate: '/latest',
        httpMethod: 'GET', authType: 'NONE', timeoutMs: 500, cacheTtlSeconds: 10, fallbackPolicy: 'FAIL_OPEN_DEFAULT',
        defaultValues: {}, requestMapping: {}, responseMapping: {},
      });
      expect(ssrf.status).toBe(422);

      const ok = await reqJson(`${CP_URL}/api/v1/connectors`, 'POST', 'default', {
        connectorKey, name: 'Conector Reval', baseUrl: 'https://api.example.com', pathTemplate: '/v1/score',
        httpMethod: 'POST', authType: 'NONE', timeoutMs: 500, cacheTtlSeconds: 60, fallbackPolicy: 'FAIL_OPEN_DEFAULT',
        defaultValues: { score: 0 }, requestMapping: {}, responseMapping: {},
      });
      expect(ok.status).toBe(201);
      return `SSRF 422 bloqueado; conector ${connectorKey} criado`;
    });

    // Fase 9 — Model Registry ML & Execução no Sandbox (US-028)
    await runPhase('9. Model Registry ML (PMML/ONNX GridFS) & Sandbox Híbrido', 'US-028 / RN-029', async () => {
      expect((await reqJson(`${CP_URL}/api/v1/ml-models`, 'POST', 'default', {
        modelKey: pmmlKey, name: 'PMML Reval', format: 'PMML',
      })).status).toBe(201);

      const xxeForm = new FormData();
      xxeForm.append('file', new Blob(['<!DOCTYPE x [<!ENTITY e "1">]><PMML version="4.4"/>'], { type: 'application/xml' }), 'xxe.pmml');
      expect((await reqJson(`${CP_URL}/api/v1/ml-models/${pmmlKey}/versions`, 'POST', 'default', xxeForm)).status).toBe(422);

      const okForm = new FormData();
      okForm.append('file', new Blob([MINIMAL_SCORECARD_PMML], { type: 'application/xml' }), 'reval.pmml');
      const up = await reqJson(`${CP_URL}/api/v1/ml-models/${pmmlKey}/versions`, 'POST', 'default', okForm);
      expect(up.status).toBe(201);
      const sha = up.json.checksumSha256;

      const dl = await fetch(`${CP_URL}/api/v1/ml-models/${pmmlKey}/versions/1/artifact`, { headers: { 'X-Tenant-Id': 'default' } });
      expect(dl.status).toBe(200);
      expect(dl.headers.get('X-Artifact-Checksum-Sha256')).toBe(sha);

      // PMML bloqueado em NATIVE
      const badBind = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/ml-bindings`, 'PUT', 'default', {
        bindings: [{
          bindingId: 'b1', modelKey: pmmlKey, modelVersion: 1, format: 'PMML',
          inputMapping: { score: 'score' }, outputMapping: { scoreAjustado: 'score' }, enabled: true, failClosed: true,
        }],
      });
      expect(badBind.status).toBe(422);

      // PMML permitido em APACHE_KIE_DMN + Sandbox retorna appliedModels[] + DELETE bloqueado (409)
      const okBind = await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/ml-bindings`, 'PUT', 'default', {
        bindings: [{
          bindingId: 'b1', modelKey: pmmlKey, modelVersion: 1, format: 'PMML',
          inputMapping: { score: 'score' }, outputMapping: { scoreAjustado: 'score' }, enabled: true, failClosed: true,
        }],
      });
      expect(okBind.status).toBe(200);

      const simKieMl = await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/simulate`, 'POST', 'default', {
        target: 'DRAFT', input: { score: 695 },
      });
      expect(simKieMl.status).toBe(200);
      expect(simKieMl.json.appliedModels?.length).toBe(1);
      expect(simKieMl.json.appliedModels[0].modelKey).toBe(pmmlKey);
      expect((await reqJson(`${CP_URL}/api/v1/ml-models/${pmmlKey}`, 'DELETE', 'default')).status).toBe(409);

      // Desvincula para deixar ambiente limpo
      await reqJson(`${CP_URL}/api/v1/kie-engines/${KIE_KEY}/ml-bindings`, 'PUT', 'default', { bindings: [] });
      return `PMML SHA-256 OK; NATIVE 422; Sandbox DMN appliedModels[] OK; 409 ML_MODEL_IN_USE`;
    });

    // Fase 10 — Contrafactual Determinístico & Guardrails IA (US-029)
    await runPhase('10. Contrafactual Determinístico & Guardrails IA', 'US-029 / RN-030', async () => {
      const cfNative = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/sandbox/counterfactual`, 'POST', 'default', {
        target: 'PUBLISHED', versionNumber: 1, input: { score: 500 }, targetOutputField: 'decisao',
        desiredOutputValue: 'APROVADO',
        mutableFields: [{ fieldName: 'score', fieldType: 'NUMBER', minValue: 0, maxValue: 1000, step: 10 }],
        maxIterations: 200, maxFieldsToChange: 1,
      });
      expect(cfNative.status).toBe(200);
      expect(cfNative.json.achieved).toBe(true);
      expect(Number(cfNative.json.changes[0].suggestedValue)).toBe(700);

      const aiOff = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/ai/generate-draft`, 'POST', 'default', {
        prompt: 'Aprovar score >= 700',
      });
      expect(aiOff.status).toBe(503);
      expect((await reqJson(`${CP_URL}/api/v1/ai/audit`, 'GET', 'default')).status).toBe(200);
      return 'Contrafactual 500->700 OK; IA 503 disabled seguro; audit 200 OK';
    });

    // Fase 11 — Promoção Assinada & GitOps Webhook HMAC (US-030)
    await runPhase('11. Promoção Assinada & GitOps HMAC', 'US-030 / RN-031', async () => {
      const exp = await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}/versions/1/export-bundle`, 'POST', tenantA, {});
      expect(exp.status, exp.text).toBe(200);
      const bundle = exp.json;

      const badSig = { ...bundle, signatureBase64: `AAAA${bundle.signatureBase64.slice(4)}` };
      expect((await reqJson(`${CP_URL}/api/v1/promotions/import`, 'POST', tenantB, {
        bundle: badSig, mode: 'AS_DRAFT',
      })).status).toBe(422);

      const imp = await reqJson(`${CP_URL}/api/v1/promotions/import`, 'POST', tenantB, {
        bundle, mode: 'AS_DRAFT', reason: 'Revalidacao promocao',
      }, { 'Idempotency-Key': `reval-promo-${runId}` });
      expect(imp.status).toBe(201);
      expect((await reqJson(`${CP_URL}/api/v1/engines/${NATIVE_KEY}`, 'GET', tenantB)).status).toBe(200);
      expect((await reqJson(`${CP_URL}/api/v1/promotions/history`, 'GET', tenantB)).text).toContain('APPLIED_AS_DRAFT');

      const gitCfg = await reqJson(`${CP_URL}/api/v1/gitops/configs/${tenantA}`, 'PUT', tenantA, {
        repositoryUrl: 'https://example.com/reval-repo.git', branch: 'main', pathPrefix: 'rules/',
        webhookSecretEnvVarName: 'REVAL_WEBHOOK_SECRET', autoCreateChangeRequest: false, enabled: true,
      });
      expect(gitCfg.status).toBe(200);
      const configId = gitCfg.json.id;
      const hookPayload = JSON.stringify({ commitSha: `commit-${runId}`, branch: 'main', actor: 'reval-bot', files: [] });
      expect((await reqJson(`${CP_URL}/api/v1/gitops/webhooks/${configId}`, 'POST', tenantA, hookPayload, {
        'X-Hub-Signature-256': 'sha256=invalida',
      })).status).toBe(401);

      const sig = `sha256=${createHmac('sha256', WEBHOOK_SECRET_VALUE).update(hookPayload).digest('hex')}`;
      const okHook = await reqJson(`${CP_URL}/api/v1/gitops/webhooks/${configId}`, 'POST', tenantA, hookPayload, {
        'X-Hub-Signature-256': sig,
      });
      expect(okHook.status).toBe(202);
      expect(okHook.text).toContain('APPLIED');
      const dupHook = await reqJson(`${CP_URL}/api/v1/gitops/webhooks/${configId}`, 'POST', tenantA, hookPayload, {
        'X-Hub-Signature-256': sig,
      });
      expect(dupHook.status).toBe(202);
      expect(dupHook.text).toContain('DUPLICATE_IGNORED');
      return 'Bundle adulterado 422; import AS_DRAFT 201; GitOps 401/202/DUPLICATE_IGNORED';
    });

    // Fase 12 — Portal Angular Real (Chromium)
    await runPhase('12. Portal Angular Real (Navegação de Todas as Áreas)', 'UI EP-001..EP-009', async () => {
      const serverErrors: string[] = [];
      page.on('response', (res) => {
        if (res.status() >= 500) {
          serverErrors.push(`${res.status()} ${res.url()}`);
        }
      });

      const routes = [
        '/overview',
        '/continuity',
        '/evidence',
        '/engines',
        `/engines/${NATIVE_KEY}`,
        `/engines/${NATIVE_KEY}/rules`,
        `/engines/${NATIVE_KEY}/sandbox`,
        `/engines/${NATIVE_KEY}/tests`,
        '/kie-engines',
        `/kie-engines/${KIE_KEY}`,
        '/topology',
        '/approvals',
        '/audit',
        '/connectors',
        '/ml-models',
        '/promotions',
        '/tenants',
        '/gitops',
      ];
      for (const route of routes) {
        await page.goto(`${PORTAL_URL}${route}`, { waitUntil: 'networkidle' });
        await expect(page.locator('body')).not.toBeEmpty();
        if (['/overview', '/continuity', '/evidence'].includes(route)) {
          await expect(page.locator('main h1')).toBeVisible();
          if (route !== '/evidence') await expect(page.locator('.stats article')).toHaveCount(4);
        }
      }
      expect(serverErrors, `Erros 5xx detectados: ${serverErrors.join('; ')}`).toEqual([]);
      return `${routes.length} rotas navegadas ao vivo com 0 erros 5xx`;
    });
  } finally {
    mkdirSync(EVIDENCE_DIR, { recursive: true });
    const passed = results.filter((r) => r.status === 'PASS').length;
    const totalMs = results.reduce((acc, r) => acc + r.durationMs, 0);
    const md = [
      '# Relatório de Revalidação Completa — Plataforma Interna de Decisão',
      '',
      `- **Data:** ${new Date().toISOString()}`,
      `- **Run ID:** \`${runId}\``,
      `- **Resultado:** **${passed}/${results.length} fases PASS** (${totalMs} ms)`,
      '',
      '| Fase | Histórias / Regras | Status | Duração (ms) | Detalhes |',
      '| :--- | :--- | :---: | :---: | :--- |',
      ...results.map((r) => `| ${r.phase} | ${r.stories} | **${r.status}** | ${r.durationMs} | ${r.notes.replace(/\|/g, '/')} |`),
      '',
    ].join('\n');
    writeFileSync(join(EVIDENCE_DIR, 'relatorio-revalidacao.md'), md, 'utf-8');
  }
});
