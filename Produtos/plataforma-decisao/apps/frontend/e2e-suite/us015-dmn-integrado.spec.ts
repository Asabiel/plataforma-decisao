import fs from 'node:fs';
import path from 'node:path';
import { APIRequestContext, expect, test } from '@playwright/test';
import {
  computeDmnLatencyStats,
  DmnComparisonEntry,
  DmnEnginePhaseTiming,
  DmnScenarioExecutionRecord,
  DmnTopologyCheckRecord,
  writeDmnEvidenceReports,
} from './dmn-evidence-writer';

interface DmnScenario {
  readonly id: string;
  readonly titulo: string;
  readonly input: Record<string, unknown> | null;
  readonly decisionNames: readonly string[];
  readonly expectedHttpStatus: number;
  readonly expectedHasErrors?: boolean;
  readonly expectedOutputs?: Record<string, unknown>;
  readonly expectedErrorCode?: string;
}

interface DmnSuiteFile {
  readonly engineKey: string;
  readonly cenarios: readonly DmnScenario[];
}

interface DmnEngineFile {
  readonly engineKey: string;
  readonly name: string;
  readonly description: string;
  readonly modelNamespace: string;
  readonly modelName: string;
}

const BENCHMARK_ITERATIONS = 10;

function valuesMatch(expected: unknown, actual: unknown): boolean {
  if (typeof expected === 'number' && typeof actual === 'number') {
    return Math.abs(expected - actual) < 1e-9;
  }
  return String(expected) === String(actual);
}

function validateDmnResponse(
  scenario: DmnScenario,
  actualStatus: number,
  body: Record<string, unknown> | null
): { passed: boolean; details: string; serverEvalMs: number | null } {
  if (actualStatus !== scenario.expectedHttpStatus) {
    return {
      passed: false,
      details: `HTTP esperado ${scenario.expectedHttpStatus}, obtido ${actualStatus}`,
      serverEvalMs: null,
    };
  }
  if (!body) {
    return { passed: false, details: 'Corpo JSON vazio.', serverEvalMs: null };
  }

  const serverEvalMs = typeof body['evaluationTimeMs'] === 'number' ? body['evaluationTimeMs'] : null;

  if (scenario.expectedHttpStatus === 200) {
    const issues: string[] = [];
    if (typeof scenario.expectedHasErrors === 'boolean' && Boolean(body['hasErrors']) !== scenario.expectedHasErrors) {
      issues.push(`hasErrors esperado ${scenario.expectedHasErrors}, obtido ${body['hasErrors']}`);
    }
    const outputs = (body['outputs'] as Record<string, unknown> | undefined) ?? {};
    for (const [k, expVal] of Object.entries(scenario.expectedOutputs ?? {})) {
      if (!(k in outputs)) {
        issues.push(`outputs.${k} ausente`);
      } else if (!valuesMatch(expVal, outputs[k])) {
        issues.push(`outputs.${k} esperado '${expVal}', obtido '${outputs[k]}'`);
      }
    }
    if (scenario.expectedHasErrors && (!Array.isArray(body['messages']) || body['messages'].length === 0)) {
      issues.push('esperava mensagens de diagnóstico FEEL preenchidas');
    }
    return {
      passed: issues.length === 0,
      details: issues.length === 0 ? 'DRD/FEEL validado com precisão' : issues.join('; '),
      serverEvalMs,
    };
  }

  if (scenario.expectedErrorCode && body['code'] !== scenario.expectedErrorCode) {
    return {
      passed: false,
      details: `code esperado '${scenario.expectedErrorCode}', obtido '${String(body['code'])}'`,
      serverEvalMs: null,
    };
  }
  return { passed: true, details: `Erro controlado ${String(body['code'])}`, serverEvalMs: null };
}

async function waitForRuntimeVersion(
  request: APIRequestContext,
  runtimeUrl: string,
  expectedVersion: number
): Promise<number | null> {
  let compilationTimeMs: number | null = null;
  await expect
    .poll(
      async () => {
        const res = await request.get(`${runtimeUrl}/api/v1/runtime/info`);
        if (!res.ok()) return -1;
        const info = (await res.json()) as { activeVersion?: number | null; compilationTimeMs?: number | null };
        compilationTimeMs = info.compilationTimeMs ?? null;
        return info.activeVersion ?? -1;
      },
      { timeout: 30_000, intervals: [150, 250, 400] }
    )
    .toBe(expectedVersion);
  return compilationTimeMs;
}

test('US-015: valida exemplos DMN, navegação na área exclusiva, convergência multi-réplica e gera evidências', async ({
  page,
  request,
}) => {
  const startedAt = Date.now();
  const controlPlaneUrl = (process.env['CONTROL_PLANE_URL'] ?? 'http://localhost:8080').replace(/\/$/, '');
  const runtimeCredito1Url = (process.env['RUNTIME_KIE_CREDITO_1_URL'] ?? 'http://localhost:8091').replace(/\/$/, '');
  const runtimeCredito2Url = (process.env['RUNTIME_KIE_CREDITO_2_URL'] ?? 'http://localhost:8092').replace(/\/$/, '');
  const runtimeSeguroUrl = (process.env['RUNTIME_KIE_SEGURO_URL'] ?? 'http://localhost:8093').replace(/\/$/, '');
  const evidenceDir =
    process.env['EVIDENCE_DIR'] ??
    path.resolve(__dirname, '..', '..', '..', 'evidencias-e2e-dmn', new Date().toISOString().replace(/[:.]/g, '-'));

  const examplesRoot = path.resolve(__dirname, '..', '..', '..', 'exemplos', 'dmn');
  const descriptors = [
    { engineKey: 'credito-scorecard-dmn', runtimeUrl: runtimeCredito1Url, replicaUrl: runtimeCredito2Url },
    { engineKey: 'elegibilidade-seguro-dmn', runtimeUrl: runtimeSeguroUrl, replicaUrl: null },
  ];

  const scenarioRecords: DmnScenarioExecutionRecord[] = [];
  const engineTimings: DmnEnginePhaseTiming[] = [];
  const topologyChecks: DmnTopologyCheckRecord[] = [];

  for (const desc of descriptors) {
    const dir = path.join(examplesRoot, desc.engineKey);
    const engineDef = JSON.parse(fs.readFileSync(path.join(dir, 'engine.json'), 'utf-8')) as DmnEngineFile;
    const dmnXml = fs.readFileSync(path.join(dir, 'model.dmn'), 'utf-8');
    const suite = JSON.parse(fs.readFileSync(path.join(dir, 'simulacoes.json'), 'utf-8')) as DmnSuiteFile;

    // 1. Garante cadastro e draft via API REST
    const getEngineRes = await request.get(`${controlPlaneUrl}/api/v1/kie-engines/${desc.engineKey}`);
    if (getEngineRes.status() === 404) {
      const createRes = await request.post(`${controlPlaneUrl}/api/v1/kie-engines`, { data: engineDef });
      expect(createRes.status()).toBe(201);
    } else {
      expect(getEngineRes.status()).toBe(200);
    }

    let draftVersion: number | null = null;
    const getDraftRes = await request.get(`${controlPlaneUrl}/api/v1/kie-engines/${desc.engineKey}/draft`);
    if (getDraftRes.status() === 200) {
      const draftBody = (await getDraftRes.json()) as { version: number };
      draftVersion = draftBody.version;
    }

    const putDraftRes = await request.put(`${controlPlaneUrl}/api/v1/kie-engines/${desc.engineKey}/draft`, {
      data: { dmnXml, version: draftVersion },
    });
    expect(putDraftRes.status()).toBe(200);
    const savedDraft = (await putDraftRes.json()) as { version: number };

    // 2. Navegação no Portal: lista -> detalhe -> editor DMN lazy -> sandbox -> versões
    await page.goto('/kie-engines');
    await expect(page.getByRole('heading', { name: 'Motores DMN (Apache KIE)' })).toBeVisible();
    await page.getByRole('button', { name: `Visualizar motor DMN ${desc.engineKey}` }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${desc.engineKey}$`));
    await expect(page.getByRole('heading', { name: engineDef.name })).toBeVisible();

    const editorStart = Date.now();
    await page.getByRole('link', { name: 'Editor DMN (Rascunho)' }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${desc.engineKey}/editor$`));
    await expect(page.locator('iframe').first()).toBeVisible({ timeout: 30_000 });
    const editorLazyLoadMs = Date.now() - editorStart;

    await page.getByRole('link', { name: 'Sandbox DMN' }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${desc.engineKey}/sandbox$`));

    // 3. Executa todos os cenários no Sandbox DRAFT
    const sandboxDurations: number[] = [];
    for (const c of suite.cenarios) {
      const t0 = Date.now();
      const simRes = await request.post(`${controlPlaneUrl}/api/v1/kie-engines/${desc.engineKey}/simulate`, {
        data: { target: 'DRAFT', input: c.input, decisionNames: c.decisionNames },
      });
      const dt = Date.now() - t0;
      sandboxDurations.push(dt);
      const body = (await simRes.json().catch(() => null)) as Record<string, unknown> | null;
      const check = validateDmnResponse(c, simRes.status(), body);
      scenarioRecords.push({
        engineKey: desc.engineKey,
        phase: 'SANDBOX_DRAFT',
        scenarioId: c.id,
        titulo: c.titulo,
        expectedStatus: c.expectedHttpStatus,
        actualStatus: simRes.status(),
        passed: check.passed,
        durationMs: dt,
        details: check.details,
      });
    }

    // 4. Publicação imutável + convergência Kafka/pré-compilação
    await page.goto(`/kie-engines/${desc.engineKey}/versions`);
    await expect(page.getByRole('heading', { name: /Versões DMN publicadas/i })).toBeVisible();

    const pubStart = Date.now();
    const publishRes = await request.post(`${controlPlaneUrl}/api/v1/kie-engines/${desc.engineKey}/publish`, {
      headers: { 'Idempotency-Key': `us015-${desc.engineKey}-${Date.now()}` },
      data: { expectedDraftVersion: savedDraft.version, releaseNotes: `Publicação E2E US-015 (${desc.engineKey})` },
    });
    expect(publishRes.status()).toBe(201);
    const publishRestMs = Date.now() - pubStart;
    const published = (await publishRes.json()) as { versionNumber: number };

    await page.reload();
    await expect(page.getByText(`v${published.versionNumber}`).first()).toBeVisible();

    const convStart = Date.now();
    const compilationTimeMs = await waitForRuntimeVersion(request, desc.runtimeUrl, published.versionNumber);
    if (desc.replicaUrl) {
      await waitForRuntimeVersion(request, desc.replicaUrl, published.versionNumber);
    }
    const convergenceMs = Date.now() - convStart;

    // 5. Executa todos os cenários no kie-engine-runtime PUBLISHED
    for (const c of suite.cenarios) {
      const t0 = Date.now();
      const evalRes = await request.post(`${desc.runtimeUrl}/api/v1/evaluate`, {
        data: { input: c.input, decisionNames: c.decisionNames },
      });
      const dt = Date.now() - t0;
      const body = (await evalRes.json().catch(() => null)) as Record<string, unknown> | null;
      const check = validateDmnResponse(c, evalRes.status(), body);
      scenarioRecords.push({
        engineKey: desc.engineKey,
        phase: 'RUNTIME_PUBLISHED',
        scenarioId: c.id,
        titulo: c.titulo,
        expectedStatus: c.expectedHttpStatus,
        actualStatus: evalRes.status(),
        passed: check.passed,
        durationMs: dt,
        details: check.details,
      });
    }

    // 6. Benchmark aquecido (10 iterações no 1º cenário positivo)
    const benchScenario = suite.cenarios.find((c) => c.expectedHttpStatus === 200 && !c.expectedHasErrors)!;
    // Warm-up
    await request.post(`${desc.runtimeUrl}/api/v1/evaluate`, {
      data: { input: benchScenario.input, decisionNames: benchScenario.decisionNames },
    });

    const clientSamples: number[] = [];
    const serverSamples: number[] = [];
    for (let i = 0; i < BENCHMARK_ITERATIONS; i++) {
      const t0 = performance.now();
      const r = await request.post(`${desc.runtimeUrl}/api/v1/evaluate`, {
        data: { input: benchScenario.input, decisionNames: benchScenario.decisionNames },
      });
      clientSamples.push(performance.now() - t0);
      const b = (await r.json()) as { evaluationTimeMs?: number };
      if (typeof b.evaluationTimeMs === 'number') {
        serverSamples.push(b.evaluationTimeMs);
      }
    }

    const sandboxAvgMs = sandboxDurations.reduce((a, b) => a + b, 0) / Math.max(1, sandboxDurations.length);
    engineTimings.push({
      engineKey: desc.engineKey,
      runtimeUrl: desc.runtimeUrl,
      publishedVersion: published.versionNumber,
      editorLazyLoadMs,
      sandboxAvgMs,
      publishRestMs,
      compilationTimeMs,
      convergenceMs,
      warmClientLatency: computeDmnLatencyStats(clientSamples),
      warmServerLatency: computeDmnLatencyStats(serverSamples),
    });
  }

  // 7. Navegação na Topologia DMN (/kie-engines/topology) e Global (/topology?engineType=APACHE_KIE_DMN)
  await expect
    .poll(
      async () => {
        const res = await request.get(`${controlPlaneUrl}/api/v1/topology?engineType=APACHE_KIE_DMN`);
        if (!res.ok()) return 0;
        const topo = (await res.json()) as { totalOnlineInstances: number; totalOutOfSyncInstances: number };
        return topo.totalOutOfSyncInstances === 0 ? topo.totalOnlineInstances : 0;
      },
      { timeout: 30_000, intervals: [500, 1000] }
    )
    .toBeGreaterThanOrEqual(3);

  await page.goto('/kie-engines/topology');
  await expect(page.getByRole('heading', { name: 'Topologia DMN (Apache KIE)' })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'kie-credito-1', exact: true })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'kie-credito-2', exact: true })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'kie-seguro-1', exact: true })).toBeVisible();

  await page.goto('/topology');
  await page.getByLabel('Filtrar por tipo de motor').selectOption('APACHE_KIE_DMN');
  await expect(page.getByRole('cell', { name: 'kie-credito-1', exact: true })).toBeVisible();

  const topoRes = await request.get(`${controlPlaneUrl}/api/v1/topology?engineType=APACHE_KIE_DMN`);
  const topoJson = (await topoRes.json()) as {
    engines: readonly {
      engineKey: string;
      instances: readonly {
        instanceId: string;
        engineType: string;
        connectivityStatus: string;
        syncStatus: string;
        activeVersion: number | null;
      }[];
    }[];
  };

  for (const g of topoJson.engines) {
    for (const inst of g.instances) {
      let compMs: number | null = null;
      const targetUrl =
        inst.instanceId === 'kie-credito-1'
          ? runtimeCredito1Url
          : inst.instanceId === 'kie-credito-2'
            ? runtimeCredito2Url
            : inst.instanceId === 'kie-seguro-1'
              ? runtimeSeguroUrl
              : null;
      if (targetUrl) {
        const infoRes = await request.get(`${targetUrl}/api/v1/runtime/info`);
        if (infoRes.ok()) {
          const info = (await infoRes.json()) as { compilationTimeMs?: number | null };
          compMs = info.compilationTimeMs ?? null;
        }
      }
      topologyChecks.push({
        engineKey: g.engineKey,
        instanceId: inst.instanceId,
        engineType: inst.engineType,
        connectivityStatus: inst.connectivityStatus,
        syncStatus: inst.syncStatus,
        activeVersion: inst.activeVersion,
        compilationTimeMs: compMs,
      });
    }
  }

  // Baseline US-008 para quadro comparativo (11.90 ms avg / 14.01 ms p95 registrados em US-008)
  const nativeComparison: DmnComparisonEntry = {
    label: 'Nativo (`engine-runtime` — `US-008`)',
    source: 'BASELINE_US008',
    avgMs: 11.9,
    p50Ms: 12.0,
    p95Ms: 14.01,
  };

  const passedAssertions = scenarioRecords.filter((s) => s.passed).length;
  const failedAssertions = scenarioRecords.length - passedAssertions;

  writeDmnEvidenceReports(evidenceDir, {
    executedAt: new Date().toISOString(),
    totalDurationMs: Date.now() - startedAt,
    overallPassed: failedAssertions === 0,
    totalAssertions: scenarioRecords.length,
    passedAssertions,
    failedAssertions,
    engineTimings,
    scenarios: scenarioRecords,
    topologyChecks,
    nativeComparison,
  });

  // Copia vídeo gravado ao diretório de evidências no final do teste
  const video = page.video();
  if (video) {
    const destVideo = path.join(evidenceDir, 'navegacao-portal-dmn.webm');
    await page.close();
    await video.saveAs(destVideo);
  }

  expect(failedAssertions, `Cenários falhos: ${scenarioRecords.filter((s) => !s.passed).map((s) => `${s.engineKey}/${s.phase}/${s.scenarioId}: ${s.details}`).join(' | ')}`).toBe(0);
});
