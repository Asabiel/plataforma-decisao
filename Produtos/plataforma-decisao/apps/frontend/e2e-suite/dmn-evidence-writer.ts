import fs from 'node:fs';
import path from 'node:path';

export interface DmnLatencyStats {
  readonly iterations: number;
  readonly minMs: number;
  readonly avgMs: number;
  readonly p50Ms: number;
  readonly p95Ms: number;
  readonly maxMs: number;
}

export interface DmnEnginePhaseTiming {
  readonly engineKey: string;
  readonly runtimeUrl: string;
  readonly publishedVersion: number;
  readonly editorLazyLoadMs: number;
  readonly sandboxAvgMs: number;
  readonly publishRestMs: number;
  readonly compilationTimeMs: number | null;
  readonly convergenceMs: number;
  readonly warmClientLatency: DmnLatencyStats;
  readonly warmServerLatency: DmnLatencyStats;
}

export interface DmnScenarioExecutionRecord {
  readonly engineKey: string;
  readonly phase: 'SANDBOX_DRAFT' | 'RUNTIME_PUBLISHED';
  readonly scenarioId: string;
  readonly titulo: string;
  readonly expectedStatus: number;
  readonly actualStatus: number;
  readonly passed: boolean;
  readonly durationMs: number;
  readonly details: string;
}

export interface DmnTopologyCheckRecord {
  readonly engineKey: string;
  readonly instanceId: string;
  readonly engineType: string;
  readonly connectivityStatus: string;
  readonly syncStatus: string;
  readonly activeVersion: number | null;
  readonly compilationTimeMs: number | null;
}

export interface DmnComparisonEntry {
  readonly label: string;
  readonly source: 'LIVE' | 'BASELINE_US008';
  readonly avgMs: number;
  readonly p50Ms: number;
  readonly p95Ms: number;
}

export interface DmnE2eExecutionSummary {
  readonly executedAt: string;
  readonly totalDurationMs: number;
  readonly overallPassed: boolean;
  readonly totalAssertions: number;
  readonly passedAssertions: number;
  readonly failedAssertions: number;
  readonly engineTimings: readonly DmnEnginePhaseTiming[];
  readonly scenarios: readonly DmnScenarioExecutionRecord[];
  readonly topologyChecks: readonly DmnTopologyCheckRecord[];
  readonly nativeComparison: DmnComparisonEntry | null;
}

function round(value: number): number {
  return Math.round(value * 100) / 100;
}

function percentile(sorted: readonly number[], p: number): number {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.max(0, Math.ceil((p / 100) * sorted.length) - 1));
  return round(sorted[idx]);
}

export function computeDmnLatencyStats(samples: readonly number[]): DmnLatencyStats {
  if (samples.length === 0) {
    return { iterations: 0, minMs: 0, avgMs: 0, p50Ms: 0, p95Ms: 0, maxMs: 0 };
  }
  const sorted = [...samples].sort((a, b) => a - b);
  const sum = sorted.reduce((acc, v) => acc + v, 0);
  return {
    iterations: sorted.length,
    minMs: round(sorted[0]),
    avgMs: round(sum / sorted.length),
    p50Ms: percentile(sorted, 50),
    p95Ms: percentile(sorted, 95),
    maxMs: round(sorted[sorted.length - 1]),
  };
}

export function writeDmnEvidenceReports(outputDir: string, summary: DmnE2eExecutionSummary): void {
  fs.mkdirSync(outputDir, { recursive: true });

  const perfLines: string[] = [
    '# Quadro de Desempenho — Apache KIE DMN (`US-015`)',
    '',
    `- **Executado em:** ${summary.executedAt}`,
    `- **Duração total da jornada:** ${round(summary.totalDurationMs / 1000)} s`,
    `- **Status geral:** ${summary.overallPassed ? 'APROVADO' : 'FALHOU'} (${summary.passedAssertions}/${summary.totalAssertions} asserções)`,
    '',
    '## 1. Métricas por Motor DMN (Pré-Compilação + Execução Aquecida)',
    '',
    '| Motor (`engineKey`) | Versão | Editor Lazy (ms) | Sandbox Médio (ms) | Publicação REST (ms) | Compilação KIE (ms) | Convergência Kafka (ms) | Runtime Client `avg` / `p95` (ms) | Runtime Server `avg` / `p95` (ms) |',
    '| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |',
  ];

  for (const t of summary.engineTimings) {
    perfLines.push(
      `| \`${t.engineKey}\` | v${t.publishedVersion} | ${round(t.editorLazyLoadMs)} | ${round(t.sandboxAvgMs)} | ${round(t.publishRestMs)} | ${t.compilationTimeMs !== null ? round(t.compilationTimeMs) : 'N/A'} | ${round(t.convergenceMs)} | ${t.warmClientLatency.avgMs} / ${t.warmClientLatency.p95Ms} | ${t.warmServerLatency.avgMs} / ${t.warmServerLatency.p95Ms} |`
    );
  }

  perfLines.push(
    '',
    '## 2. Estatísticas Detalhadas — Avaliação Síncrona Aquecida (`10` iterações/motor)',
    '',
    '| Motor | Métrica | Iterações | `min` (ms) | `avg` (ms) | `p50` (ms) | `p95` (ms) | `max` (ms) |',
    '| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |'
  );

  for (const t of summary.engineTimings) {
    const c = t.warmClientLatency;
    const s = t.warmServerLatency;
    perfLines.push(
      `| \`${t.engineKey}\` | Client HTTP | ${c.iterations} | ${c.minMs} | ${c.avgMs} | ${c.p50Ms} | ${c.p95Ms} | ${c.maxMs} |`,
      `| \`${t.engineKey}\` | Server (\`evaluationTimeMs\`) | ${s.iterations} | ${s.minMs} | ${s.avgMs} | ${s.p50Ms} | ${s.p95Ms} | ${s.maxMs} |`
    );
  }

  if (summary.nativeComparison) {
    const n = summary.nativeComparison;
    perfLines.push(
      '',
      '## 3. Quadro Comparativo — Apache KIE DMN vs Nativo (`engine-runtime`)',
      '',
      '| Runtime | Origem da Medição | `avg` (ms) | `p50` (ms) | `p95` (ms) |',
      '| :--- | :--- | :---: | :---: | :---: |',
      `| ${n.label} | ${n.source === 'LIVE' ? 'Medição ao vivo (`:8081`)' : 'Baseline registrado na `US-008`'} | ${n.avgMs} | ${n.p50Ms} | ${n.p95Ms} |`
    );
    for (const t of summary.engineTimings) {
      perfLines.push(
        `| Apache KIE DMN (\`${t.engineKey}\`) | Medição ao vivo (\`${t.runtimeUrl}\`) | ${t.warmClientLatency.avgMs} | ${t.warmClientLatency.p50Ms} | ${t.warmClientLatency.p95Ms} |`
      );
    }
  }

  fs.writeFileSync(path.join(outputDir, 'quadro-desempenho-dmn.md'), perfLines.join('\n') + '\n', 'utf-8');

  const resultLines: string[] = [
    '# Resultado da Execução E2E — Apache KIE DMN (`US-015`)',
    '',
    `- **Executado em:** ${summary.executedAt}`,
    `- **Status geral:** **${summary.overallPassed ? 'APROVADO' : 'FALHOU'}**`,
    `- **Asserções:** ${summary.passedAssertions} aprovadas / ${summary.failedAssertions} falharam (total: ${summary.totalAssertions})`,
    '',
    '## 1. Convergência e Topologia (`APACHE_KIE_DMN`)',
    '',
    '| Motor | Instância | `engineType` | Conectividade | Sincronismo | Versão Ativa | Compilação (ms) |',
    '| :--- | :--- | :---: | :---: | :---: | :---: | :---: |',
  ];

  for (const tc of summary.topologyChecks) {
    resultLines.push(
      `| \`${tc.engineKey}\` | \`${tc.instanceId}\` | \`${tc.engineType}\` | \`${tc.connectivityStatus}\` | \`${tc.syncStatus}\` | ${tc.activeVersion !== null ? 'v' + tc.activeVersion : '—'} | ${tc.compilationTimeMs !== null ? round(tc.compilationTimeMs) : '—'} |`
    );
  }

  resultLines.push(
    '',
    '## 2. Resultado Cenário a Cenário',
    '',
    '| Motor | Fase | Cenário | Título | HTTP | Status | Duração (ms) | Detalhes |',
    '| :--- | :--- | :--- | :--- | :---: | :---: | :---: | :--- |'
  );

  for (const sc of summary.scenarios) {
    resultLines.push(
      `| \`${sc.engineKey}\` | \`${sc.phase}\` | \`${sc.scenarioId}\` | ${sc.titulo} | ${sc.actualStatus}/${sc.expectedStatus} | ${sc.passed ? 'OK' : 'FALHA'} | ${round(sc.durationMs)} | ${sc.details} |`
    );
  }

  fs.writeFileSync(path.join(outputDir, 'resultado-execucao-dmn.md'), resultLines.join('\n') + '\n', 'utf-8');
}
