import fs from 'node:fs';
import path from 'node:path';
import { APIRequestContext, expect, Page, test } from '@playwright/test';
import {
  computeLatencyStats,
  E2eExecutionSummary,
  EnginePhaseTiming,
  ScenarioExecutionRecord,
  TopologyCheckRecord,
  writeEvidenceReports,
} from './evidence-writer';

interface SimulationCase {
  readonly id: string;
  readonly titulo: string;
  readonly clienteId: string | null;
  readonly request: {
    readonly target: 'DRAFT' | 'PUBLISHED';
    readonly input: Record<string, unknown>;
  };
  readonly expectedHttpStatus: number;
  readonly expectedResponse?: {
    readonly matched: boolean;
    readonly fallbackApplied: boolean;
    readonly appliedRuleId: string | null;
    readonly output: Record<string, unknown>;
    readonly expectedRuleStatuses?: Record<string, string>;
  };
  readonly expectedError?: {
    readonly code: string;
  };
}

interface SimulationSuiteFile {
  readonly engineKey: string;
  readonly cenarios: readonly SimulationCase[];
}

interface EngineDescriptor {
  readonly engineKey: string;
  readonly runtimeUrl: string;
}

const BENCHMARK_ITERATIONS_PER_ENGINE = 10;

function formatTimestampFolder(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}${pad(date.getMonth() + 1)}${pad(date.getDate())}-${pad(
    date.getHours()
  )}${pad(date.getMinutes())}${pad(date.getSeconds())}`;
}

function valuesMatch(expected: unknown, actual: unknown): boolean {
  if (typeof expected === 'number' && typeof actual === 'number') {
    return Math.abs(expected - actual) < 1e-9;
  }
  if (typeof expected === 'boolean' && typeof actual === 'boolean') {
    return expected === actual;
  }
  if (expected === null || actual === null) {
    return expected === actual;
  }
  if (Array.isArray(expected) && Array.isArray(actual)) {
    return expected.length === actual.length && expected.every((v, i) => valuesMatch(v, actual[i]));
  }
  return String(expected) === String(actual);
}

function validateDecisionResponse(
  cenario: SimulationCase,
  actualStatus: number,
  body: Record<string, unknown> | null
): { passed: boolean; details: string; serverEvalTimeMs: number | null } {
  if (actualStatus !== cenario.expectedHttpStatus) {
    return {
      passed: false,
      details: `HTTP esperado ${cenario.expectedHttpStatus}, obtido ${actualStatus}`,
      serverEvalTimeMs: null,
    };
  }
  if (!body) {
    return { passed: false, details: 'Corpo JSON vazio na resposta.', serverEvalTimeMs: null };
  }

  const serverEvalTimeMs =
    typeof body['evaluationTimeMs'] === 'number' ? (body['evaluationTimeMs'] as number) : null;

  if (cenario.expectedHttpStatus === 200 && cenario.expectedResponse) {
    const exp = cenario.expectedResponse;
    const issues: string[] = [];

    if (Boolean(body['matched']) !== exp.matched) {
      issues.push(`matched esperado ${exp.matched}, obtido ${body['matched']}`);
    }
    if (Boolean(body['fallbackApplied']) !== exp.fallbackApplied) {
      issues.push(`fallbackApplied esperado ${exp.fallbackApplied}, obtido ${body['fallbackApplied']}`);
    }
    const actualRuleId = (body['appliedRuleId'] as string | null | undefined) ?? null;
    if (actualRuleId !== exp.appliedRuleId) {
      issues.push(`appliedRuleId esperado '${exp.appliedRuleId}', obtido '${actualRuleId}'`);
    }

    const actualOutput = (body['output'] as Record<string, unknown> | undefined) ?? {};
    for (const [key, expectedVal] of Object.entries(exp.output)) {
      if (!(key in actualOutput)) {
        issues.push(`output.${key} ausente`);
      } else if (!valuesMatch(expectedVal, actualOutput[key])) {
        issues.push(`output.${key} esperado '${expectedVal}', obtido '${actualOutput[key]}'`);
      }
    }

    if (
      exp.expectedRuleStatuses &&
      Array.isArray(body['evaluatedRules'])
    ) {
      const evaluated = body['evaluatedRules'] as { ruleId?: string; status?: string }[];
      for (const [ruleId, expectedStatus] of Object.entries(exp.expectedRuleStatuses)) {
        const found = evaluated.find((r) => r.ruleId === ruleId);
        if (!found) {
          issues.push(`trace ausente para ${ruleId}`);
        } else if (found.status !== expectedStatus) {
          issues.push(`trace ${ruleId} esperado ${expectedStatus}, obtido ${found.status}`);
        }
      }
    }

    return issues.length > 0
      ? { passed: false, details: issues.join('; '), serverEvalTimeMs }
      : {
          passed: true,
          details: `matched=${body['matched']}, fallback=${body['fallbackApplied']}, rule=${actualRuleId ?? 'null'}`,
          serverEvalTimeMs,
        };
  }

  const expectedCode = cenario.expectedError?.code ?? 'INVALID_EVALUATION_INPUT';
  const actualCode = String(body['code'] ?? '');
  return actualCode === expectedCode
    ? { passed: true, details: `HTTP ${actualStatus} (${actualCode}) validado`, serverEvalTimeMs }
    : {
        passed: false,
        details: `code esperado '${expectedCode}', obtido '${actualCode}'`,
        serverEvalTimeMs,
      };
}

async function seedEngineAndDraft(
  request: APIRequestContext,
  controlPlaneUrl: string,
  engineDir: string,
  engineKey: string
): Promise<void> {
  const enginePayload = JSON.parse(fs.readFileSync(path.join(engineDir, 'engine.json'), 'utf8'));
  const draftPayload = JSON.parse(fs.readFileSync(path.join(engineDir, 'draft.json'), 'utf8'));

  const existingEngineRes = await request.get(`${controlPlaneUrl}/api/v1/engines/${engineKey}`);
  if (existingEngineRes.status() === 404) {
    const createRes = await request.post(`${controlPlaneUrl}/api/v1/engines`, {
      data: enginePayload,
    });
    expect(createRes.status(), `Cadastro do motor ${engineKey}`).toBe(201);
  } else {
    expect(existingEngineRes.status(), `Consulta motor ${engineKey}`).toBe(200);
    const existingEngine = await existingEngineRes.json();
    const putEngineRes = await request.put(`${controlPlaneUrl}/api/v1/engines/${engineKey}`, {
      data: {
        name: enginePayload.name,
        description: enginePayload.description,
        inputFields: enginePayload.inputFields,
        outputFields: enginePayload.outputFields,
        version: existingEngine.version,
      },
    });
    expect(putEngineRes.status(), `Sincronizacao do motor ${engineKey}`).toBe(200);
  }

  const existingDraftRes = await request.get(`${controlPlaneUrl}/api/v1/engines/${engineKey}/draft`);
  if (existingDraftRes.status() === 200) {
    const existingDraft = await existingDraftRes.json();
    draftPayload.version = existingDraft.version;
  } else {
    expect(existingDraftRes.status(), `Consulta draft ${engineKey}`).toBe(404);
    draftPayload.version = null;
  }

  const saveDraftRes = await request.put(`${controlPlaneUrl}/api/v1/engines/${engineKey}/draft`, {
    data: draftPayload,
  });
  expect(saveDraftRes.status(), `Gravacao do draft ${engineKey}`).toBe(200);
}

async function waitForRuntimeConvergence(
  request: APIRequestContext,
  runtimeUrl: string,
  expectedEngineKey: string,
  expectedVersion: number
): Promise<{ convergenceMs: number; instanceId: string }> {
  const startMs = performance.now();
  const timeoutMs = 30_000;
  let lastInfo: { engineKey?: string; activeVersion?: number | null; instanceId?: string } = {};

  while (performance.now() - startMs < timeoutMs) {
    const res = await request.get(`${runtimeUrl}/api/v1/runtime/info`);
    if (res.ok()) {
      lastInfo = await res.json();
      if (lastInfo.engineKey === expectedEngineKey && lastInfo.activeVersion === expectedVersion) {
        return {
          convergenceMs: performance.now() - startMs,
          instanceId: lastInfo.instanceId ?? expectedEngineKey,
        };
      }
    }
    await new Promise((r) => setTimeout(r, 250));
  }

  throw new Error(
    `Timeout aguardando runtime ${runtimeUrl} (${expectedEngineKey}) convergir para v${expectedVersion}. Estado atual: ${JSON.stringify(lastInfo)}`
  );
}

async function waitForTopologyConvergence(
  request: APIRequestContext,
  controlPlaneUrl: string,
  expectedTargets: readonly { engineKey: string; publishedVersion: number; instanceId: string }[]
): Promise<TopologyCheckRecord[]> {
  const deadline = Date.now() + 25_000;
  let latestRecords: TopologyCheckRecord[] = [];

  while (Date.now() < deadline) {
    const records: TopologyCheckRecord[] = [];
    for (const target of expectedTargets) {
      const res = await request.get(
        `${controlPlaneUrl}/api/v1/engines/${encodeURIComponent(target.engineKey)}/instances`
      );
      if (res.ok()) {
        const engineTopo = await res.json();
        const match = (engineTopo.instances ?? []).find(
          (i: { instanceId: string }) => i.instanceId === target.instanceId
        );
        if (match) {
          const passed =
            match.connectivityStatus === 'ONLINE' &&
            match.syncStatus === 'SYNCHRONIZED' &&
            !match.outdated &&
            match.activeVersion === target.publishedVersion;
          records.push({
            engineKey: target.engineKey,
            instanceId: match.instanceId,
            activeVersion: match.activeVersion,
            connectivityStatus: match.connectivityStatus,
            syncStatus: match.syncStatus,
            outdated: Boolean(match.outdated),
            passed,
          });
        }
      }
    }
    latestRecords = records;
    if (records.length === expectedTargets.length && records.every((r) => r.passed)) {
      return records;
    }
    await new Promise((r) => setTimeout(r, 500));
  }

  return latestRecords;
}

test('Jornada E2E Integrada US-007 com Quadro de Desempenho, Resultado e Video (US-008)', async ({
  browser,
}) => {
  const startedAt = new Date();
  const suiteStartMs = performance.now();

  const portalUrl = (process.env['PORTAL_URL'] ?? 'http://localhost:4200').replace(/\/$/, '');
  const controlPlaneUrl = (process.env['CONTROL_PLANE_URL'] ?? 'http://localhost:8080').replace(
    /\/$/,
    ''
  );
  const exemplosDir = path.resolve(__dirname, '../../../exemplos');
  const evidenceDir =
    process.env['EVIDENCE_DIR'] ??
    path.resolve(__dirname, '../../../evidencias-e2e', formatTimestampFolder(startedAt));
  const rawVideoDir = path.join(evidenceDir, '.raw-video');
  fs.mkdirSync(rawVideoDir, { recursive: true });

  const engines: readonly EngineDescriptor[] = [
    {
      engineKey: 'elegibilidade-credito-pf',
      runtimeUrl: (process.env['RUNTIME_CREDITO_URL'] ?? 'http://localhost:8081').replace(/\/$/, ''),
    },
    {
      engineKey: 'precificacao-desconto-comercial',
      runtimeUrl: (process.env['RUNTIME_PRECO_URL'] ?? 'http://localhost:8082').replace(/\/$/, ''),
    },
    {
      engineKey: 'analise-fraude-transacao',
      runtimeUrl: (process.env['RUNTIME_FRAUDE_URL'] ?? 'http://localhost:8083').replace(/\/$/, ''),
    },
  ];

  const portalSteps: { step: string; durationMs: number; passed: boolean }[] = [];
  const engineTimings: EnginePhaseTiming[] = [];
  const scenarios: ScenarioExecutionRecord[] = [];
  let topologyChecks: TopologyCheckRecord[] = [];
  let topologyUiVerified = false;
  let fatalError: string | undefined;

  const context = await browser.newContext({
    baseURL: portalUrl,
    viewport: { width: 1366, height: 820 },
    recordVideo: {
      dir: rawVideoDir,
      size: { width: 1366, height: 820 },
    },
  });
  const page: Page = await context.newPage();
  const video = page.video();
  const api = context.request;

  const recordStep = async (name: string, fn: () => Promise<void>): Promise<number> => {
    const t0 = performance.now();
    let passed = false;
    try {
      await fn();
      passed = true;
      return performance.now() - t0;
    } finally {
      portalSteps.push({ step: name, durationMs: performance.now() - t0, passed });
    }
  };

  try {
    const publishedTargets: { engineKey: string; publishedVersion: number; instanceId: string }[] = [];

    for (const descriptor of engines) {
      const { engineKey, runtimeUrl } = descriptor;
      const engineDir = path.join(exemplosDir, engineKey);
      const suite: SimulationSuiteFile = JSON.parse(
        fs.readFileSync(path.join(engineDir, 'simulacoes.json'), 'utf8')
      );

      await recordStep(`API Seed idempotente (${engineKey})`, async () => {
        await seedEngineAndDraft(api, controlPlaneUrl, engineDir, engineKey);
      });

      const portalNavMs = await recordStep(
        `Portal UI: Lista -> Detalhes -> Regras (${engineKey})`,
        async () => {
          await page.goto('/engines');
          await expect(page.getByRole('heading', { name: 'Motores de Decisão' })).toBeVisible();
          await page.locator('#engine-search').fill(engineKey);
          await page.getByRole('button', { name: 'Buscar' }).click();

          const detailBtn = page.getByRole('button', { name: `Visualizar motor ${engineKey}` });
          await expect(detailBtn).toBeVisible();
          await detailBtn.click();

          await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}$`));
          await expect(page.locator('#engine-detail-title')).toBeVisible();

          await page.getByRole('link', { name: 'Tabela de decisão (Rascunho)' }).click();
          await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/rules$`));
          await expect(
            page.getByRole('heading', { name: 'Tabela de Decisão (Rascunho)' })
          ).toBeVisible();
        }
      );

      const firstPositive = suite.cenarios.find((c) => c.expectedHttpStatus === 200)!;
      const sandboxUiMs = await recordStep(`Portal UI: Sandbox (${engineKey})`, async () => {
        await page.getByRole('link', { name: 'Simular no Sandbox' }).click();
        await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/sandbox$`));
        await expect(page.getByRole('heading', { name: 'Sandbox de Simulação' })).toBeVisible();

        const jsonTab = page.getByRole('tab', { name: 'Editor JSON' });
        await jsonTab.click();
        await expect(jsonTab).toHaveAttribute('aria-selected', 'true');
        await page.locator('#sandbox-json-textarea').fill(JSON.stringify(firstPositive.request.input, null, 2));
        await page.getByRole('button', { name: 'Simular' }).click();

        const resultPanel = page.locator('app-simulation-result-panel');
        await expect(resultPanel).toBeVisible();
        if (firstPositive.expectedResponse?.appliedRuleId) {
          await expect(resultPanel).toContainText(firstPositive.expectedResponse.appliedRuleId);
        }
      });

      const sandboxLatencies: number[] = [];
      for (const cenario of suite.cenarios) {
        const t0 = performance.now();
        const res = await api.post(`${controlPlaneUrl}/api/v1/engines/${engineKey}/simulate`, {
          data: cenario.request,
        });
        const latencyMs = performance.now() - t0;
        sandboxLatencies.push(latencyMs);

        const body = (await res.json().catch(() => null)) as Record<string, unknown> | null;
        const validation = validateDecisionResponse(cenario, res.status(), body);
        scenarios.push({
          engineKey,
          scenarioId: cenario.id,
          title: cenario.titulo,
          clientId: cenario.clienteId,
          stage: 'SANDBOX_DRAFT',
          expectedHttpStatus: cenario.expectedHttpStatus,
          actualHttpStatus: res.status(),
          latencyMs,
          serverEvalTimeMs: validation.serverEvalTimeMs,
          passed: validation.passed,
          details: validation.details,
        });
      }

      let publishedVersion = 0;
      const publishUiMs = await recordStep(`Portal UI: Publicação (${engineKey})`, async () => {
        await page.getByRole('link', { name: '← Voltar para detalhes do motor' }).click();
        await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}$`));
        await page.getByRole('link', { name: 'Versões publicadas' }).click();
        await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/versions$`));
        await expect(page.getByRole('heading', { name: /Versões publicadas/i })).toBeVisible();

        await page
          .locator('header.page-header')
          .getByRole('button', { name: 'Publicar', exact: true })
          .click();
        const dialog = page.locator('app-publish-version-dialog [role="dialog"]');
        await expect(dialog).toBeVisible();
        await page.locator('#publish-release-notes').fill(`Publicacao E2E integrada US-008 (${engineKey})`);
        await dialog.getByRole('button', { name: 'Confirmar publicação' }).click();

        const banner = page.locator('.success-banner[role="status"]');
        await expect(banner).toBeVisible({ timeout: 15_000 });
        const text = await banner.innerText();
        const match = text.match(/v(\d+)/);
        if (!match) {
          throw new Error(`Nao foi possivel extrair numero da versao publicada em: '${text}'`);
        }
        publishedVersion = Number(match[1]);
      });

      const convergence = await waitForRuntimeConvergence(
        api,
        runtimeUrl,
        engineKey,
        publishedVersion
      );
      publishedTargets.push({
        engineKey,
        publishedVersion,
        instanceId: convergence.instanceId,
      });

      const runtimeLatencies: number[] = [];
      for (const cenario of suite.cenarios) {
        const t0 = performance.now();
        const res = await api.post(`${runtimeUrl}/api/v1/evaluate`, {
          data: { input: cenario.request.input },
        });
        const latencyMs = performance.now() - t0;
        runtimeLatencies.push(latencyMs);

        const body = (await res.json().catch(() => null)) as Record<string, unknown> | null;
        const validation = validateDecisionResponse(cenario, res.status(), body);
        scenarios.push({
          engineKey,
          scenarioId: cenario.id,
          title: cenario.titulo,
          clientId: cenario.clienteId,
          stage: 'RUNTIME_EVALUATE',
          expectedHttpStatus: cenario.expectedHttpStatus,
          actualHttpStatus: res.status(),
          latencyMs,
          serverEvalTimeMs: validation.serverEvalTimeMs,
          passed: validation.passed,
          details: validation.details,
        });
      }

      const benchmarkSamples: number[] = [];
      const positiveCases = suite.cenarios.filter((c) => c.expectedHttpStatus === 200);
      for (let i = 0; i < BENCHMARK_ITERATIONS_PER_ENGINE; i++) {
        const targetCase = positiveCases[i % positiveCases.length];
        const t0 = performance.now();
        const benchRes = await api.post(`${runtimeUrl}/api/v1/evaluate`, {
          data: { input: targetCase.request.input },
        });
        const elapsed = performance.now() - t0;
        expect(benchRes.status(), `Benchmark ${engineKey} iter ${i}`).toBe(200);
        benchmarkSamples.push(elapsed);
      }

      engineTimings.push({
        engineKey,
        portalNavigationMs: portalNavMs,
        sandboxUiMs,
        publishUiMs,
        hotReloadConvergenceMs: convergence.convergenceMs,
        publishedVersion,
        instanceId: convergence.instanceId,
        sandboxSuiteStats: computeLatencyStats(sandboxLatencies),
        runtimeSuiteStats: computeLatencyStats(runtimeLatencies),
        runtimeBenchmarkStats: computeLatencyStats(benchmarkSamples),
      });
    }

    topologyChecks = await waitForTopologyConvergence(api, controlPlaneUrl, publishedTargets);

    await recordStep('Portal UI: Topologia e Detalhe com Instâncias em Execução', async () => {
      await page.getByRole('link', { name: 'Topologia' }).click();
      await expect(page).toHaveURL(/\/topology$/);
      await expect(page.getByRole('heading', { name: 'Topologia de Instâncias' })).toBeVisible();
      await page.getByRole('button', { name: 'Atualizar agora' }).click();

      for (const target of publishedTargets) {
        const card = page
          .locator('app-engine-topology-group-card')
          .filter({ hasText: target.engineKey });
        await expect(card).toBeVisible({ timeout: 10_000 });
        await expect(card.getByText(target.instanceId)).toBeVisible();
        await expect(card.getByLabel('Conectividade: instância online')).toBeVisible();
        await expect(card.getByLabel('Versão da instância defasada')).toHaveCount(0);
      }
      topologyUiVerified = true;

      // Navega até detalhes do primeiro motor mostrando a seção "Instâncias em execução" no vídeo
      await page.goto('/engines/elegibilidade-credito-pf');
      await expect(page.getByRole('heading', { name: 'Instâncias em execução' })).toBeVisible();
      await expect(page.getByText(publishedTargets[0].instanceId)).toBeVisible();
    });

    const failedScenarios = scenarios.filter((s) => !s.passed);
    expect(failedScenarios, `Cenarios reprovados: ${JSON.stringify(failedScenarios)}`).toHaveLength(0);
    expect(
      topologyChecks.every((t) => t.passed),
      `Instancias nao convergidas: ${JSON.stringify(topologyChecks)}`
    ).toBe(true);
  } catch (err) {
    fatalError = err instanceof Error ? err.message : String(err);
    throw err;
  } finally {
    await page.close().catch(() => undefined);
    await context.close().catch(() => undefined);
    if (video) {
      await video.saveAs(path.join(evidenceDir, 'navegacao-portal.webm'));
    }
    fs.rmSync(rawVideoDir, { recursive: true, force: true });

    const finishedAt = new Date();
    const overallPassed =
      !fatalError &&
      scenarios.length === 34 &&
      scenarios.every((s) => s.passed) &&
      topologyChecks.length === 3 &&
      topologyChecks.every((t) => t.passed) &&
      topologyUiVerified;

    writeEvidenceReports(evidenceDir, {
      startedAtIso: startedAt.toISOString(),
      finishedAtIso: finishedAt.toISOString(),
      totalDurationMs: performance.now() - suiteStartMs,
      portalUrl,
      controlPlaneUrl,
      overallPassed,
      portalSteps,
      engineTimings,
      scenarios,
      topologyChecks,
      topologyUiVerified,
      videoFileName: 'navegacao-portal.webm',
      fatalError,
    });
  }
});
