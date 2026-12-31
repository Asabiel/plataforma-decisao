import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, test } from '@playwright/test';

const CP_URL = (process.env['CONTROL_PLANE_URL'] || 'http://localhost:8080').replace(/\/$/, '');
const RT_NATIVE_URL = (process.env['RUNTIME_NATIVE_URL'] || 'http://localhost:8081').replace(/\/$/, '');
const PORTAL_URL = (process.env['PORTAL_URL'] || 'http://localhost:4200').replace(/\/$/, '');
const EVIDENCE_DIR = process.env['EVIDENCE_DIR'] || join(process.cwd(), '..', '..', 'evidencias-demo', 'categoria-1-latest');

const ENGINE_KEY = 'demo-cat1-credito-nativo';
const NO_FALLBACK_KEY = 'demo-cat1-sem-fallback';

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
  headers: Headers;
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
  return { status: resp.status, text, json, headers: resp.headers };
}

function buildEngineBody(engineKey: string, name: string, includeObservacaoExtra: boolean) {
  const inputFields: Array<Record<string, unknown>> = [
    { name: 'segmento', type: 'STRING', required: true, description: 'Segmento do cliente' },
    { name: 'rendaMensal', type: 'NUMBER', required: true, description: 'Renda mensal (BigDecimal)' },
    { name: 'comprometimento', type: 'NUMBER', required: true, description: 'Comprometimento decimal exato' },
    { name: 'clienteVip', type: 'BOOLEAN', required: true, description: 'Indicador cliente VIP' },
    { name: 'produtos', type: 'LIST', required: true, description: 'Lista de produtos ativos' },
    { name: 'canalOpcional', type: 'STRING', required: false, description: 'Canal opcional para teste RN-004' },
  ];
  if (includeObservacaoExtra) {
    inputFields.push({
      name: 'observacaoExtra',
      type: 'STRING',
      required: false,
      description: 'Campo livre nao referenciado no DRAFT (teste RN-011)',
    });
  }
  return {
    engineKey,
    name,
    description: 'Motor de demonstracao da Categoria 1 (VAR-01.1 a VAR-01.6)',
    inputFields,
    outputFields: [
      { name: 'decisao', type: 'STRING', description: 'Decisao final' },
      { name: 'limiteAprovado', type: 'NUMBER', description: 'Limite aprovado em reais' },
      { name: 'motivo', type: 'STRING', description: 'Motivo da regra aplicada' },
    ],
  };
}

function buildCat1Rules(limiteEmpate: number) {
  return [
    {
      id: 'r0-desabilitada',
      order: 0,
      priority: 999,
      description: 'Regra piloto desabilitada (deve aparecer como SKIPPED_DISABLED)',
      enabled: false,
      conditions: [{ field: 'clienteVip', operator: 'EQUALS', value: true }],
      outputs: { decisao: 'PILOTO_OFF', limiteAprovado: 99999, motivo: 'DESABILITADA' },
    },
    {
      id: 'r1-primeira-ordem',
      order: 1,
      priority: 50,
      description: 'Menor ordem ativa (vence em FIRST, perde em PRIORITY)',
      enabled: true,
      conditions: [
        { field: 'segmento', operator: 'IN', value: ['VAREJO', 'PRIME_VIP', 'ALTA_RENDA'] },
        { field: 'segmento', operator: 'CONTAINS', value: 'PRIME' },
        { field: 'rendaMensal', operator: 'GREATER_OR_EQUAL', value: 5000.0 },
        { field: 'comprometimento', operator: 'EQUALS', value: 0.3 },
        { field: 'clienteVip', operator: 'EQUALS', value: true },
        { field: 'produtos', operator: 'CONTAINS', value: 'CARTAO' },
      ],
      outputs: { decisao: 'APROVADO_FIRST', limiteAprovado: 12000, motivo: 'VENCE_POR_ORDEM_FIRST' },
    },
    {
      id: 'r2-empate-prio80-ordem2',
      order: 2,
      priority: 80,
      description: 'Empate prioridade 80 (menor order -> vence em PRIORITY)',
      enabled: true,
      conditions: [
        { field: 'clienteVip', operator: 'EQUALS', value: true },
        { field: 'rendaMensal', operator: 'GREATER_OR_EQUAL', value: 5000.0 },
      ],
      outputs: { decisao: 'APROVADO_PRIORITY', limiteAprovado: limiteEmpate, motivo: 'EMPATE_PRIO80_ORDEM2' },
    },
    {
      id: 'r3-empate-prio80-ordem3',
      order: 3,
      priority: 80,
      description: 'Empate prioridade 80 (maior order -> perde desempate)',
      enabled: true,
      conditions: [{ field: 'clienteVip', operator: 'EQUALS', value: true }],
      outputs: { decisao: 'APROVADO_SEGUNDA_80', limiteAprovado: 10000, motivo: 'EMPATE_PRIO80_ORDEM3' },
    },
    {
      id: 'r4-fallback',
      order: 4,
      priority: 0,
      description: 'Fallback padrao quando nenhuma regra condicional satisfaz',
      enabled: true,
      conditions: [],
      outputs: { decisao: 'ANALISE_MANUAL', limiteAprovado: 0, motivo: 'FALLBACK_PADRAO' },
    },
  ];
}

async function ensureEngineUpToDate(
  engineKey: string,
  name: string,
  includeObservacaoExtra: boolean,
): Promise<any> {
  const existing = await reqJson(`${CP_URL}/api/v1/engines/${engineKey}`, 'GET');
  const body = buildEngineBody(engineKey, name, includeObservacaoExtra);
  if (existing.status === 404) {
    const created = await reqJson(`${CP_URL}/api/v1/engines`, 'POST', body);
    expect(created.status, created.text).toBe(201);
    return created.json;
  }
  expect(existing.status, existing.text).toBe(200);
  const updated = await reqJson(`${CP_URL}/api/v1/engines/${engineKey}`, 'PUT', {
    ...body,
    version: existing.json.version,
  });
  expect(updated.status, updated.text).toBe(200);
  return updated.json;
}

async function getDraftVersion(engineKey: string): Promise<number | null> {
  const cur = await reqJson(`${CP_URL}/api/v1/engines/${engineKey}/draft`, 'GET');
  if (cur.status === 404) return null;
  expect(cur.status, cur.text).toBe(200);
  return cur.json.version;
}

test('Demo Categoria 1 — Motores Nativos (VAR-01.1 a VAR-01.6)', async ({ page }) => {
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

  let engineState: any = null;
  let vBase = 0;
  let vBaseSha = '';
  let vNext = 0;
  let vRollback = 0;

  try {
    // VAR-01.1 — Todos os tipos e operadores + escala BigDecimal (RN-012)
    await runScenario(
      'VAR-01.1',
      'Todos os tipos e operadores + escala BigDecimal',
      'RN-012 · US-002, US-003',
      `${PORTAL_URL}/engines/${ENGINE_KEY}/sandbox`,
      async () => {
        // Garante que o rascunho anterior nao bloqueie a preparacao do contrato (caso seja reexecucao)
        engineState = await ensureEngineUpToDate(ENGINE_KEY, 'Demo Cat 1 — Crédito Nativo', true);
        const curDraftVer = await getDraftVersion(ENGINE_KEY);

        // Operador incompativel: GREATER_THAN em BOOLEAN
        const invalidDraft = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/draft`, 'PUT', {
          ruleType: 'DECISION_TABLE',
          hitPolicy: 'FIRST',
          rules: [
            {
              id: 'r-invalida',
              order: 0,
              priority: 10,
              description: 'Operador incompativel proposital',
              enabled: true,
              conditions: [{ field: 'clienteVip', operator: 'GREATER_THAN', value: true }],
              outputs: { decisao: 'ERR', limiteAprovado: 0, motivo: 'ERR' },
            },
          ],
          defaultOutput: {},
          version: curDraftVer,
        });
        expect(invalidDraft.status, invalidDraft.text).toBe(422);
        expect(invalidDraft.json?.code).toBe('INVALID_OPERATOR_FOR_TYPE');

        // Salva DRAFT valido combinando STRING (IN, CONTAINS), NUMBER (BigDecimal), BOOLEAN e LIST
        const validDraft = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/draft`, 'PUT', {
          ruleType: 'DECISION_TABLE',
          hitPolicy: 'FIRST',
          rules: buildCat1Rules(18000),
          defaultOutput: {},
          version: curDraftVer,
        });
        expect(validDraft.status, validDraft.text).toBe(200);

        const sim = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/simulate`, 'POST', {
          target: 'DRAFT',
          input: {
            segmento: 'PRIME_VIP',
            rendaMensal: 5000.0,
            comprometimento: 0.3,
            clienteVip: true,
            produtos: ['CONTA', 'CARTAO'],
          },
        });
        expect(sim.status, sim.text).toBe(200);
        expect(sim.json.matched).toBe(true);
        expect(sim.json.appliedRuleId).toBe('r1-primeira-ordem');

        // Envia representacao textual decimal com zeros a direita (5000.000 / 0.300)
        const rawDecimalBody =
          '{"target":"DRAFT","input":{"segmento":"PRIME_VIP","rendaMensal":5000.000,"comprometimento":0.300,"clienteVip":true,"produtos":["CONTA","CARTAO"]}}';
        const simExact = await fetch(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/simulate`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'X-Tenant-Id': 'default' },
          body: rawDecimalBody,
        });
        expect(simExact.status).toBe(200);
        const simExactJson = await simExact.json();
        expect(simExactJson.appliedRuleId).toBe('r1-primeira-ordem');

        return {
          observedHttp: '422 (INVALID_OPERATOR_FOR_TYPE) / 200 OK',
          details: 'Operador incompatível rejeitado; STRING(IN/CONTAINS), NUMBER(5000.000 == 5000.00, 0.300 == 0.30), BOOLEAN e LIST validados.',
        };
      },
    );

    // VAR-01.2 — Hit Policy FIRST vs PRIORITY (com empate e regra desabilitada)
    await runScenario(
      'VAR-01.2',
      'Hit Policy FIRST vs PRIORITY (empate + SKIPPED_DISABLED)',
      'RN-005 · US-002, US-003, US-005',
      `${PORTAL_URL}/engines/${ENGINE_KEY}/rules`,
      async () => {
        const input = {
          segmento: 'PRIME_VIP',
          rendaMensal: 6500.0,
          comprometimento: 0.3,
          clienteVip: true,
          produtos: ['CARTAO'],
        };

        // FIRST (ja salvo em VAR-01.1)
        const simFirst = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/simulate`, 'POST', {
          target: 'DRAFT',
          input,
        });
        expect(simFirst.status, simFirst.text).toBe(200);
        expect(simFirst.json.appliedRuleId).toBe('r1-primeira-ordem');
        const disabledFirst = simFirst.json.evaluatedRules.find((r: any) => r.ruleId === 'r0-desabilitada');
        expect(disabledFirst?.status).toBe('SKIPPED_DISABLED');

        // Altera para PRIORITY
        const curDraftVer = await getDraftVersion(ENGINE_KEY);
        const updPrio = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/draft`, 'PUT', {
          ruleType: 'DECISION_TABLE',
          hitPolicy: 'PRIORITY',
          rules: buildCat1Rules(18000),
          defaultOutput: {},
          version: curDraftVer,
        });
        expect(updPrio.status, updPrio.text).toBe(200);

        const simPrio = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/simulate`, 'POST', {
          target: 'DRAFT',
          input,
        });
        expect(simPrio.status, simPrio.text).toBe(200);
        expect(simPrio.json.appliedRuleId).toBe('r2-empate-prio80-ordem2');
        expect(simPrio.json.output.limiteAprovado).toBe(18000);
        const disabledPrio = simPrio.json.evaluatedRules.find((r: any) => r.ruleId === 'r0-desabilitada');
        expect(disabledPrio?.status).toBe('SKIPPED_DISABLED');

        return {
          observedHttp: '200 OK (FIRST & PRIORITY)',
          details: 'FIRST -> r1-primeira-ordem; PRIORITY -> r2-empate-prio80-ordem2 (desempate 80==80 por order); r0-desabilitada -> SKIPPED_DISABLED.',
        };
      },
    );

    // VAR-01.3 — Campo opcional ausente/null, Fallback vs Sem Match
    await runScenario(
      'VAR-01.3',
      'Campo opcional ausente/null, Fallback vs Sem Match',
      'RN-004, RN-009 · US-002, US-003, US-005',
      `${PORTAL_URL}/engines/${NO_FALLBACK_KEY}/sandbox`,
      async () => {
        await ensureEngineUpToDate(NO_FALLBACK_KEY, 'Demo Cat 1 — Sem Fallback (RN-009)', false);
        const nfVer = await getDraftVersion(NO_FALLBACK_KEY);
        const saveNf = await reqJson(`${CP_URL}/api/v1/engines/${NO_FALLBACK_KEY}/draft`, 'PUT', {
          ruleType: 'DECISION_TABLE',
          hitPolicy: 'FIRST',
          rules: [
            {
              id: 'r-opcional-not-equals',
              order: 0,
              priority: 10,
              description: 'Exige canalOpcional != PADRAO (campo ausente deve avaliar false)',
              enabled: true,
              conditions: [{ field: 'canalOpcional', operator: 'NOT_EQUALS', value: 'PADRAO' }],
              outputs: { decisao: 'OFERTA_CANAL_ESPECIAL', limiteAprovado: 15000, motivo: 'CANAL_DIFERENTE' },
            },
          ],
          defaultOutput: { decisao: 'SEM_MATCH_PADRAO', limiteAprovado: 0, motivo: 'DEFAULT_OUTPUT_RN009' },
          version: nfVer,
        });
        expect(saveNf.status, saveNf.text).toBe(200);

        // Omitindo canalOpcional -> NOT_EQUALS avalia false -> sem fallback -> defaultOutput
        const simNoMatch = await reqJson(`${CP_URL}/api/v1/engines/${NO_FALLBACK_KEY}/simulate`, 'POST', {
          target: 'DRAFT',
          input: {
            segmento: 'VAREJO',
            rendaMensal: 3000,
            comprometimento: 0.2,
            clienteVip: false,
            produtos: ['CONTA'],
          },
        });
        expect(simNoMatch.status, simNoMatch.text).toBe(200);
        expect(simNoMatch.json.matched).toBe(false);
        expect(simNoMatch.json.fallbackApplied).toBe(false);
        expect(simNoMatch.json.output.decisao).toBe('SEM_MATCH_PADRAO');

        // Motor com fallback -> aplica r4-fallback
        const simFallback = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/simulate`, 'POST', {
          target: 'DRAFT',
          input: {
            segmento: 'VAREJO',
            rendaMensal: 2000,
            comprometimento: 0.5,
            clienteVip: false,
            produtos: ['POUPANCA'],
          },
        });
        expect(simFallback.status, simFallback.text).toBe(200);
        expect(simFallback.json.matched).toBe(true);
        expect(simFallback.json.fallbackApplied).toBe(true);
        expect(simFallback.json.appliedRuleId).toBe('r4-fallback');

        return {
          observedHttp: '200 OK (matched=false & fallbackApplied=true)',
          details: 'Campo opcional ausente em NOT_EQUALS -> false; sem fallback -> defaultOutput (SEM_MATCH_PADRAO); com fallback -> r4-fallback.',
        };
      },
    );

    // VAR-01.4 — Proteção de contrato com rascunho ativo e lock otimista
    await runScenario(
      'VAR-01.4',
      'Proteção de contrato (RN-011) e lock otimista',
      'RN-001, RN-002, RN-011 · US-001, US-002',
      `${PORTAL_URL}/engines/${ENGINE_KEY}/edit`,
      async () => {
        const current = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}`, 'GET');
        expect(current.status).toBe(200);
        const staleVersion = current.json.version;

        // 1. Tenta mudar rendaMensal de NUMBER para STRING (em uso no DRAFT) -> 409 RN-011
        const breakingBody = buildEngineBody(ENGINE_KEY, 'Demo Cat 1 — Crédito Nativo', true);
        const rendaField = breakingBody.inputFields.find((f) => f['name'] === 'rendaMensal')!;
        rendaField['type'] = 'STRING';
        const blocked = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}`, 'PUT', {
          ...breakingBody,
          version: staleVersion,
        });
        expect(blocked.status, blocked.text).toBe(409);
        expect(blocked.json?.code).toBe('RN-011');

        // 2. Remove campo nao referenciado observacaoExtra -> 200 OK
        const safeBody = buildEngineBody(ENGINE_KEY, 'Demo Cat 1 — Crédito Nativo', false);
        const okUpdate = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}`, 'PUT', {
          ...safeBody,
          version: staleVersion,
        });
        expect(okUpdate.status, okUpdate.text).toBe(200);
        engineState = okUpdate.json;

        // 3. Reenvia com version antiga -> 409 OPTIMISTIC_LOCK_CONFLICT
        const stale = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}`, 'PUT', {
          ...safeBody,
          version: staleVersion,
        });
        expect(stale.status, stale.text).toBe(409);
        expect(stale.json?.code).toBe('OPTIMISTIC_LOCK_CONFLICT');

        return {
          observedHttp: '409 (RN-011) / 200 OK / 409 (OPTIMISTIC_LOCK_CONFLICT)',
          details: 'Alteração de rendaMensal bloqueada (RN-011); remoção de observacaoExtra livre aprovada; versão defasada bloqueada por lock otimista.',
        };
      },
    );

    // VAR-01.5 — Idempotência de publicação e imutabilidade de snapshots
    await runScenario(
      'VAR-01.5',
      'Idempotência de publicação e imutabilidade (405)',
      'RN-006 · US-004',
      `${PORTAL_URL}/engines/${ENGINE_KEY}/versions`,
      async () => {
        const draftVer = await getDraftVersion(ENGINE_KEY);
        const idemKey = `demo-cat1-pub-${runId}`;
        const notes = `Demo Cat 1 base (${runId})`;

        const pub1 = await reqJson(
          `${CP_URL}/api/v1/engines/${ENGINE_KEY}/publish`,
          'POST',
          { expectedDraftVersion: draftVer, releaseNotes: notes },
          { 'Idempotency-Key': idemKey },
        );
        expect(pub1.status, pub1.text).toBe(201);
        vBase = pub1.json.versionNumber;
        vBaseSha = pub1.json.checksumSha256;

        // Aguarda runtime (:8081) carregar vBase via Kafka fan-out / bootstrap
        await expect
          .poll(
            async () => {
              const info = await reqJson(`${RT_NATIVE_URL}/api/v1/runtime/info`, 'GET');
              return info.status === 200 ? info.json?.activeVersion : -1;
            },
            { timeout: 30_000 },
          )
          .toBe(vBase);

        const evalRt = await reqJson(`${RT_NATIVE_URL}/api/v1/evaluate`, 'POST', {
          input: {
            segmento: 'PRIME_VIP',
            rendaMensal: 6500.0,
            comprometimento: 0.3,
            clienteVip: true,
            produtos: ['CARTAO'],
          },
        });
        expect(evalRt.status, evalRt.text).toBe(200);
        expect(evalRt.json.ruleVersion).toBe(vBase);
        expect(evalRt.json.appliedRuleId).toBe('r2-empate-prio80-ordem2');

        // Replay identico -> 200 OK com mesma versao
        const replay = await reqJson(
          `${CP_URL}/api/v1/engines/${ENGINE_KEY}/publish`,
          'POST',
          { expectedDraftVersion: draftVer, releaseNotes: notes },
          { 'Idempotency-Key': idemKey },
        );
        expect(replay.status, replay.text).toBe(200);
        expect(replay.json.versionNumber).toBe(vBase);

        // Mesma chave com payload divergente -> 409 IDEMPOTENCY_CONFLICT
        const conflict = await reqJson(
          `${CP_URL}/api/v1/engines/${ENGINE_KEY}/publish`,
          'POST',
          { expectedDraftVersion: draftVer, releaseNotes: `${notes} DIVERGENTE` },
          { 'Idempotency-Key': idemKey },
        );
        expect(conflict.status, conflict.text).toBe(409);
        expect(conflict.json?.code).toBe('IDEMPOTENCY_CONFLICT');

        // Imutabilidade: PUT, PATCH, DELETE -> 405
        for (const method of ['PUT', 'PATCH', 'DELETE']) {
          const mut = await reqJson(
            `${CP_URL}/api/v1/engines/${ENGINE_KEY}/versions/${vBase}`,
            method,
            method === 'DELETE' ? undefined : { releaseNotes: 'tentativa' },
          );
          expect(mut.status, `${method} deveria retornar 405`).toBe(405);
        }

        return {
          observedHttp: '201 / 200 (replay) / 409 / 405 (PUT,PATCH,DELETE)',
          details: `Snapshot v${vBase} (SHA-256 ${vBaseSha.slice(0, 12)}...) ativo no runtime :8081; replay idempotente, conflito e imutabilidade validados.`,
        };
      },
    );

    // VAR-01.6 — Diff estrutural (DRAFT vs vN) e Rollback válido vs redundante
    await runScenario(
      'VAR-01.6',
      'Diff estrutural (DRAFT vs vN) e Rollback imutável',
      'RN-019 · US-018',
      `${PORTAL_URL}/engines/${ENGINE_KEY}/versions`,
      async () => {
        const curDraftVer = await getDraftVersion(ENGINE_KEY);
        const upd = await reqJson(`${CP_URL}/api/v1/engines/${ENGINE_KEY}/draft`, 'PUT', {
          ruleType: 'DECISION_TABLE',
          hitPolicy: 'PRIORITY',
          rules: buildCat1Rules(25000),
          defaultOutput: {},
          version: curDraftVer,
        });
        expect(upd.status, upd.text).toBe(200);

        const diff = await reqJson(
          `${CP_URL}/api/v1/engines/${ENGINE_KEY}/versions/diff?from=${vBase}&to=DRAFT`,
          'GET',
        );
        expect(diff.status, diff.text).toBe(200);
        expect(diff.text).toContain('25000');

        const pubNext = await reqJson(
          `${CP_URL}/api/v1/engines/${ENGINE_KEY}/publish`,
          'POST',
          { expectedDraftVersion: upd.json.version, releaseNotes: `Demo Cat 1 limite 25000 (${runId})` },
          { 'Idempotency-Key': `demo-cat1-pubnext-${runId}` },
        );
        expect(pubNext.status, pubNext.text).toBe(201);
        vNext = pubNext.json.versionNumber;

        await expect
          .poll(
            async () => (await reqJson(`${RT_NATIVE_URL}/api/v1/runtime/info`, 'GET')).json?.activeVersion,
            { timeout: 30_000 },
          )
          .toBe(vNext);

        // Rollback para a versao ja ativa -> 422 ROLLBACK_SAME_VERSION
        const rbSame = await reqJson(
          `${CP_URL}/api/v1/engines/${ENGINE_KEY}/versions/${vNext}/rollback`,
          'POST',
          { reason: 'Tentativa redundante para mesma versao', expectedLatestVersion: vNext },
          { 'Idempotency-Key': `demo-cat1-rbsame-${runId}` },
        );
        expect(rbSame.status, rbSame.text).toBe(422);
        expect(rbSame.json?.code).toBe('ROLLBACK_SAME_VERSION');

        // Rollback valido para vBase -> cria vRollback com mesmo SHA-256
        const rbOk = await reqJson(
          `${CP_URL}/api/v1/engines/${ENGINE_KEY}/versions/${vBase}/rollback`,
          'POST',
          { reason: 'Demo Categoria 1 - retorno para corte anterior', expectedLatestVersion: vNext },
          { 'Idempotency-Key': `demo-cat1-rbok-${runId}` },
        );
        expect(rbOk.status, rbOk.text).toBe(201);
        vRollback = rbOk.json.versionNumber;
        expect(vRollback).toBe(vNext + 1);
        expect(rbOk.json.rollbackOfVersion).toBe(vBase);
        expect(rbOk.json.checksumSha256).toBe(vBaseSha);

        await expect
          .poll(
            async () => (await reqJson(`${RT_NATIVE_URL}/api/v1/runtime/info`, 'GET')).json?.activeVersion,
            { timeout: 30_000 },
          )
          .toBe(vRollback);

        const evalAfterRb = await reqJson(`${RT_NATIVE_URL}/api/v1/evaluate`, 'POST', {
          input: {
            segmento: 'PRIME_VIP',
            rendaMensal: 6500.0,
            comprometimento: 0.3,
            clienteVip: true,
            produtos: ['CARTAO'],
          },
        });
        expect(evalAfterRb.status).toBe(200);
        expect(evalAfterRb.json.ruleVersion).toBe(vRollback);
        expect(evalAfterRb.json.output.limiteAprovado).toBe(18000);

        return {
          observedHttp: '200 (diff) / 422 (ROLLBACK_SAME_VERSION) / 201 (rollback)',
          details: `Diff v${vBase}->DRAFT detectou limite 25000; v${vNext} publicada; rollback de v${vBase} gerou v${vRollback} (mesmo SHA-256) e runtime :8081 voltou limite=18000.`,
        };
      },
    );

    // Conferência Visual no Portal Angular (Chromium) + Screenshots
    const serverErrors: string[] = [];
    page.on('response', (res) => {
      if (res.status() >= 500) serverErrors.push(`${res.status()} ${res.url()}`);
    });

    await page.goto(`${PORTAL_URL}/engines/${ENGINE_KEY}`, { waitUntil: 'networkidle' });
    await expect(page.getByRole('heading', { name: 'Demo Cat 1 — Crédito Nativo' })).toBeVisible();
    await page.screenshot({ path: join(EVIDENCE_DIR, '01-detalhe-motor.png'), fullPage: true });

    await page.goto(`${PORTAL_URL}/engines/${ENGINE_KEY}/rules`, { waitUntil: 'networkidle' });
    await expect(page.locator('#rule-2-id')).toHaveValue('r2-empate-prio80-ordem2');
    await page.screenshot({ path: join(EVIDENCE_DIR, '02-editor-regras.png'), fullPage: true });

    await page.goto(`${PORTAL_URL}/engines/${ENGINE_KEY}/sandbox`, { waitUntil: 'networkidle' });
    await expect(page.locator('main')).toBeVisible();
    await page.screenshot({ path: join(EVIDENCE_DIR, '03-sandbox.png'), fullPage: true });

    await page.goto(`${PORTAL_URL}/engines/${ENGINE_KEY}/versions`, { waitUntil: 'networkidle' });
    await expect(page.locator(`tbody tr[data-version="${vRollback}"]`)).toBeVisible();
    await page.screenshot({ path: join(EVIDENCE_DIR, '04-versoes-rollback.png'), fullPage: true });

    await expect
      .poll(
        async () => {
          const topo = await reqJson(`${CP_URL}/api/v1/topology?engineKey=${ENGINE_KEY}`, 'GET');
          return topo.status === 200 && topo.json?.totalOnlineInstances >= 1;
        },
        { timeout: 25_000 },
      )
      .toBe(true);

    await page.goto(`${PORTAL_URL}/topology?motor=${ENGINE_KEY}`, { waitUntil: 'networkidle' });
    await expect(page.locator('main')).toContainText(ENGINE_KEY);
    await page.screenshot({ path: join(EVIDENCE_DIR, '05-topologia.png'), fullPage: true });

    expect(serverErrors, `Erros 5xx no Portal: ${serverErrors.join('; ')}`).toEqual([]);
  } finally {
    const passed = evidences.filter((e) => e.status === 'PASS').length;
    const totalMs = evidences.reduce((acc, e) => acc + e.durationMs, 0);
    writeFileSync(
      join(EVIDENCE_DIR, 'variacoes-categoria-1.json'),
      JSON.stringify(
        {
          categoria: 'Categoria 1 — Motores Nativos (NATIVE)',
          runId,
          executedAt: new Date().toISOString(),
          engines: { primary: ENGINE_KEY, noFallback: NO_FALLBACK_KEY },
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
      '# Relatório da Demo — Categoria 1 (Motores Nativos `NATIVE`)',
      '',
      `- **Data:** ${new Date().toISOString()}`,
      `- **Run ID:** \`${runId}\``,
      `- **Resultado:** **${passed}/${evidences.length} cenários PASS** (${totalMs} ms)`,
      `- **Motores inspecionáveis:** \`${ENGINE_KEY}\` (runtime \`:8081\`) e \`${NO_FALLBACK_KEY}\``,
      `- **Versões geradas nesta rodada:** \`v${vBase}\` → \`v${vNext}\` → rollback \`v${vRollback}\` (de \`v${vBase}\`)`,
      '',
      '| ID | Cenário | Regras | Status | HTTP Observado | Duração (ms) | Detalhes | Onde Conferir |',
      '| :--- | :--- | :--- | :---: | :--- | :---: | :--- | :--- |',
      ...evidences.map(
        (e) =>
          `| \`${e.id}\` | ${e.title} | ${e.rules} | **${e.status}** | ${e.observedHttp} | ${e.durationMs} | ${e.details.replace(/\r?\n/g, ' ').replace(/\|/g, '/')} | ${e.howToInspect} |`,
      ),
      '',
    ].join('\n');
    writeFileSync(join(EVIDENCE_DIR, 'relatorio-demo-categoria-1.md'), md, 'utf-8');
  }
});
