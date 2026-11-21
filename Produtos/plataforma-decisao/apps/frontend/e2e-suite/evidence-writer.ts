import fs from 'node:fs';
import path from 'node:path';

export interface LatencyStats {
  readonly count: number;
  readonly minMs: number;
  readonly avgMs: number;
  readonly p50Ms: number;
  readonly p95Ms: number;
  readonly maxMs: number;
}

export interface EnginePhaseTiming {
  readonly engineKey: string;
  readonly portalNavigationMs: number;
  readonly sandboxUiMs: number;
  readonly publishUiMs: number;
  readonly hotReloadConvergenceMs: number;
  readonly publishedVersion: number;
  readonly instanceId: string;
  readonly sandboxSuiteStats: LatencyStats;
  readonly runtimeSuiteStats: LatencyStats;
  readonly runtimeBenchmarkStats: LatencyStats;
}

export interface ScenarioExecutionRecord {
  readonly engineKey: string;
  readonly scenarioId: string;
  readonly title: string;
  readonly clientId: string | null;
  readonly stage: 'SANDBOX_DRAFT' | 'RUNTIME_EVALUATE';
  readonly expectedHttpStatus: number;
  readonly actualHttpStatus: number;
  readonly latencyMs: number;
  readonly serverEvalTimeMs: number | null;
  readonly passed: boolean;
  readonly details: string;
}

export interface TopologyCheckRecord {
  readonly engineKey: string;
  readonly instanceId: string;
  readonly activeVersion: number | null;
  readonly connectivityStatus: string;
  readonly syncStatus: string;
  readonly outdated: boolean;
  readonly passed: boolean;
}

export interface E2eExecutionSummary {
  readonly startedAtIso: string;
  readonly finishedAtIso: string;
  readonly totalDurationMs: number;
  readonly portalUrl: string;
  readonly controlPlaneUrl: string;
  readonly overallPassed: boolean;
  readonly portalSteps: readonly { readonly step: string; readonly durationMs: number; readonly passed: boolean }[];
  readonly engineTimings: readonly EnginePhaseTiming[];
  readonly scenarios: readonly ScenarioExecutionRecord[];
  readonly topologyChecks: readonly TopologyCheckRecord[];
  readonly topologyUiVerified: boolean;
  readonly videoFileName: string;
  readonly fatalError?: string;
}

function roundMs(value: number): number {
  return Math.round(value * 1000) / 1000;
}

export function computeLatencyStats(samples: readonly number[]): LatencyStats {
  if (samples.length === 0) {
    return { count: 0, minMs: 0, avgMs: 0, p50Ms: 0, p95Ms: 0, maxMs: 0 };
  }
  const sorted = [...samples].sort((a, b) => a - b);
  const sum = sorted.reduce((acc, v) => acc + v, 0);
  const percentile = (p: number): number => {
    const idx = Math.min(sorted.length - 1, Math.max(0, Math.ceil((p / 100) * sorted.length) - 1));
    return sorted[idx];
  };
  return {
    count: sorted.length,
    minMs: roundMs(sorted[0]),
    avgMs: roundMs(sum / sorted.length),
    p50Ms: roundMs(percentile(50)),
    p95Ms: roundMs(percentile(95)),
    maxMs: roundMs(sorted[sorted.length - 1]),
  };
}

function formatMs(val: number): string {
  return `${roundMs(val).toFixed(2)} ms`;
}

export function writeEvidenceReports(evidenceDir: string, summary: E2eExecutionSummary): void {
  fs.mkdirSync(evidenceDir, { recursive: true });

  const allRuntimeSamples = summary.scenarios
    .filter((s) => s.stage === 'RUNTIME_EVALUATE')
    .map((s) => s.latencyMs);
  const overallRuntimeStats = computeLatencyStats(allRuntimeSamples);

  const passedCount = summary.scenarios.filter((s) => s.passed).length;
  const failedCount = summary.scenarios.length - passedCount;

  // 1. quadro-desempenho.md (+ .json)
  const perfLines: string[] = [
    '# Quadro de Desempenho — Validação E2E Integrada (`US-008` / Casos `US-007`)',
    '',
    `- **Executado em:** \`${summary.startedAtIso}\` -> \`${summary.finishedAtIso}\``,
    `- **Duração total da suíte:** **${formatMs(summary.totalDurationMs)}**`,
    `- **Ambiente:** Portal \`${summary.portalUrl}\` | Control Plane \`${summary.controlPlaneUrl}\``,
    '',
    '## 1. Desempenho por Etapa e Motor (Jornada Portal + Hot-Reload Kafka)',
    '',
    '| Motor (`engineKey`) | Versão Publicada | Instância Runtime | Navegação Portal | Simulação UI (Sandbox) | Publicação UI | Convergência Hot-Reload (Kafka) |',
    '| :--- | :---: | :--- | ---: | ---: | ---: | ---: |',
  ];

  for (const timing of summary.engineTimings) {
    perfLines.push(
      `| \`${timing.engineKey}\` | \`v${timing.publishedVersion}\` | \`${timing.instanceId}\` | ${formatMs(timing.portalNavigationMs)} | ${formatMs(timing.sandboxUiMs)} | ${formatMs(timing.publishUiMs)} | ${formatMs(timing.hotReloadConvergenceMs)} |`
    );
  }

  perfLines.push(
    '',
    '## 2. Latência de Avaliação & Simulação por Motor (min / avg / p50 / p95 / max)',
    '',
    '| Motor (`engineKey`) | Origem da Medição | Amostras | Mínimo | Média | p50 | p95 | Máximo |',
    '| :--- | :--- | :---: | ---: | ---: | ---: | ---: | ---: |'
  );

  for (const timing of summary.engineTimings) {
    const s = timing.sandboxSuiteStats;
    const r = timing.runtimeSuiteStats;
    const b = timing.runtimeBenchmarkStats;
    perfLines.push(
      `| \`${timing.engineKey}\` | Sandbox Control Plane (\`POST /simulate\`) | ${s.count} | ${formatMs(s.minMs)} | ${formatMs(s.avgMs)} | ${formatMs(s.p50Ms)} | ${formatMs(s.p95Ms)} | ${formatMs(s.maxMs)} |`,
      `| \`${timing.engineKey}\` | Runtime Isolado — Suíte \`US-007\` (\`POST /evaluate\`) | ${r.count} | ${formatMs(r.minMs)} | ${formatMs(r.avgMs)} | ${formatMs(r.p50Ms)} | ${formatMs(r.p95Ms)} | ${formatMs(r.maxMs)} |`,
      `| \`${timing.engineKey}\` | Runtime Isolado — Benchmark (\`POST /evaluate\`) | ${b.count} | ${formatMs(b.minMs)} | ${formatMs(b.avgMs)} | ${formatMs(b.p50Ms)} | ${formatMs(b.p95Ms)} | ${formatMs(b.maxMs)} |`
    );
  }

  perfLines.push(
    '',
    '## 3. Etapas Gerais de Navegação no Portal & Resumo Global',
    '',
    '| Etapa | Duração | Status |',
    '| :--- | ---: | :---: |'
  );
  for (const step of summary.portalSteps) {
    perfLines.push(`| ${step.step} | ${formatMs(step.durationMs)} | ${step.passed ? 'OK' : 'FALHA'} |`);
  }
  perfLines.push(
    '',
    `- **Resumo Global Runtime (\`US-007\`):** ${overallRuntimeStats.count} avaliações | min ${formatMs(overallRuntimeStats.minMs)} | avg ${formatMs(overallRuntimeStats.avgMs)} | p95 ${formatMs(overallRuntimeStats.p95Ms)} | max ${formatMs(overallRuntimeStats.maxMs)}`,
    ''
  );

  fs.writeFileSync(path.join(evidenceDir, 'quadro-desempenho.md'), perfLines.join('\n'), 'utf8');
  fs.writeFileSync(
    path.join(evidenceDir, 'quadro-desempenho.json'),
    JSON.stringify({ ...summary, overallRuntimeStats }, null, 2),
    'utf8'
  );

  // 2. resultado-execucao.md (+ .json)
  const statusBanner = summary.overallPassed ? 'APROVADO' : 'REPROVADO';
  const resultLines: string[] = [
    '# Resultado da Execução E2E Integrada (`US-008` / Casos `US-007`)',
    '',
    `- **Status Geral:** **${statusBanner}**`,
    `- **Início:** \`${summary.startedAtIso}\` | **Término:** \`${summary.finishedAtIso}\``,
    `- **Verificações de Cenários (\`Sandbox DRAFT\` + \`Runtime PUBLISHED\`):** **${passedCount}/${summary.scenarios.length} aprovadas** (${failedCount} reprovadas)`,
    `- **Painel de Topologia no Portal (\`/topology\`):** ${summary.topologyUiVerified ? 'Verificado (`ONLINE` e sincronizado)' : 'FALHA / PENDENTE'}`,
    `- **Vídeo gerado:** \`${summary.videoFileName}\``,
  ];
  if (summary.fatalError) {
    resultLines.push(`- **Erro fatal capturado:** \`${summary.fatalError}\``);
  }

  resultLines.push(
    '',
    '## 1. Versões Publicadas e Saúde das Instâncias em Execução',
    '',
    '| Motor (`engineKey`) | Instância | Versão Ativa | Conectividade | Sincronização | Defasada (`RN-010`) | Status |',
    '| :--- | :--- | :---: | :---: | :---: | :---: | :---: |'
  );
  for (const t of summary.topologyChecks) {
    resultLines.push(
      `| \`${t.engineKey}\` | \`${t.instanceId}\` | \`${t.activeVersion !== null ? `v${t.activeVersion}` : 'N/A'}\` | \`${t.connectivityStatus}\` | \`${t.syncStatus}\` | \`${t.outdated}\` | ${t.passed ? 'APROVADO' : 'REPROVADO'} |`
    );
  }

  resultLines.push(
    '',
    '## 2. Resultado Detalhado por Cenário (`17` Casos da `US-007` x 2 Camadas)',
    '',
    '| Motor | Cenário | Cliente | Camada | HTTP (Esp./Obt.) | Latência | Eval Engine | Resultado | Detalhes |',
    '| :--- | :--- | :---: | :--- | :---: | ---: | ---: | :---: | :--- |'
  );
  for (const s of summary.scenarios) {
    const serverTime = s.serverEvalTimeMs !== null ? `${s.serverEvalTimeMs.toFixed(3)} ms` : '—';
    resultLines.push(
      `| \`${s.engineKey}\` | \`${s.scenarioId}\` | ${s.clientId ? `\`${s.clientId}\`` : '—'} | \`${s.stage}\` | \`${s.expectedHttpStatus}/${s.actualHttpStatus}\` | ${formatMs(s.latencyMs)} | ${serverTime} | ${s.passed ? 'APROVADO' : 'REPROVADO'} | ${s.details} |`
    );
  }
  resultLines.push('');

  fs.writeFileSync(path.join(evidenceDir, 'resultado-execucao.md'), resultLines.join('\n'), 'utf8');
  fs.writeFileSync(
    path.join(evidenceDir, 'resultado-execucao.json'),
    JSON.stringify(summary, null, 2),
    'utf8'
  );
}
