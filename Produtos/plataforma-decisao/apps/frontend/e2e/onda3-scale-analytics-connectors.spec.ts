import { expect, test } from '@playwright/test';

test.describe('Onda 3 — Escala, Analytics & Conectores (US-025 a US-027)', () => {
  test('exibe endpoints de integração, analytics/drift com acknowledge e gestão de conectores', async ({ page }) => {
    const engine = {
      id: 'eng-1',
      engineKey: 'credito-onda3',
      name: 'Crédito Onda 3',
      description: 'Motor com analytics e conectores',
      inputFields: [{ name: 'score', type: 'NUMBER', required: true, description: 'Score' }],
      outputFields: [{ name: 'decision', type: 'STRING', description: 'Decisão' }],
      latestPublishedVersion: 1,
      version: 1,
      createdAt: '2026-12-25T10:00:00Z',
      updatedAt: '2026-12-25T10:00:00Z',
    };

    let alerts = [
      {
        id: 'alert-1',
        engineType: 'NATIVE',
        engineKey: 'credito-onda3',
        metricName: 'decision',
        fieldValue: 'APROVADO',
        baselinePercent: 80.0,
        currentPercent: 50.0,
        deltaPercent: 30.0,
        sampleCount: 200,
        status: 'OPEN',
        detectedAt: '2026-12-25T12:00:00Z',
        acknowledgedBy: null,
        acknowledgedAt: null,
        note: null,
      },
    ];

    let connectors: Array<Record<string, unknown>> = [];

    await page.route('**/api/v1/engines/credito-onda3', (route) =>
      route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(engine) }),
    );
    await page.route('**/api/v1/topology/engines/**', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ engineKey: 'credito-onda3', totalExecutionsLastMinute: 12, instances: [] }),
      }),
    );
    await page.route('**/api/v1/change-requests**', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
      }),
    );
    await page.route('**/api/v1/engines/credito-onda3/analytics/summary**', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          engineType: 'NATIVE',
          engineKey: 'credito-onda3',
          window: '24h',
          ruleVersion: null,
          totalEvaluations: 200,
          shadowEvaluations: 15,
          matchedCount: 180,
          unmatchedCount: 20,
          errorCount: 0,
          matchRatePercent: 90,
          errorRatePercent: 0,
          avgLatencyMs: 3.4,
          sampled: false,
          primaryOutputField: 'decision',
          outputDistribution: { APROVADO: 100, NEGADO: 100 },
        }),
      }),
    );
    await page.route('**/api/v1/engines/credito-onda3/analytics/rule-hit-rate**', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify([
          { ruleId: 'rule-1', hitCount: 180, hitRatePercent: 90, dead: false },
          { ruleId: 'rule-dead', hitCount: 0, hitRatePercent: 0, dead: true },
        ]),
      }),
    );
    await page.route('**/api/v1/engines/credito-onda3/analytics/dead-rules**', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify([
          { ruleId: 'rule-dead', ruleName: 'Regra Antiga', enabled: true, windowDays: 30, lastMatchedAt: null },
        ]),
      }),
    );
    await page.route('**/api/v1/engines/credito-onda3/analytics/drift-alerts?*', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ items: alerts, page: 0, size: 50, totalElements: alerts.length, totalPages: 1 }),
      }),
    );
    await page.route('**/api/v1/engines/credito-onda3/analytics/drift-alerts', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ items: alerts, page: 0, size: 50, totalElements: alerts.length, totalPages: 1 }),
      }),
    );
    await page.route('**/api/v1/engines/credito-onda3/analytics/drift-alerts/alert-1/acknowledge', (route) => {
      alerts = [{ ...alerts[0], status: 'ACKNOWLEDGED', acknowledgedBy: 'qa-user', note: 'Reconhecido' }];
      return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(alerts[0]) });
    });

    await page.route('**/api/v1/connectors**', async (route) => {
      const url = route.request().url();
      const method = route.request().method();
      if (url.endsWith('/test') && method === 'POST') {
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({ status: 'OK', latencyMs: 11, httpStatus: 200, mappedOutput: { score: 785 }, warning: null }),
        });
      }
      if (method === 'GET') {
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({ items: connectors, page: 0, size: 50, totalElements: connectors.length, totalPages: 1 }),
        });
      }
      if (method === 'POST') {
        const body = route.request().postDataJSON() as Record<string, unknown>;
        const created = { ...body, id: 'c1', configVersion: 1, dispatchStatus: 'PENDING', version: 0, createdAt: '2026-12-25T12:00:00Z', updatedAt: '2026-12-25T12:00:00Z' };
        connectors = [created];
        return route.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify(created) });
      }
      if (method === 'DELETE') {
        connectors = [];
        return route.fulfill({ status: 204 });
      }
      return route.fulfill({ status: 200, body: '{}' });
    });

    // 1. Detalhe do motor exibe Endpoints de Integração (Gateway + Kafka + Direto)
    await page.goto('/engines/credito-onda3');
    await expect(page.getByTestId('integration-endpoints')).toContainText('/api/v1/gateway/evaluate/NATIVE/credito-onda3');
    await expect(page.getByTestId('integration-endpoints')).toContainText('plataforma-decisao.decisions.input.v1');

    // 2. Navega para Analytics & Drift, vê banner, regras mortas e reconhece alerta
    await page.getByRole('link', { name: /Analytics/i }).click();
    await expect(page.getByTestId('drift-banner')).toBeVisible();
    await expect(page.getByTestId('analytics-kpis')).toContainText('200');
    await page.getByTestId('tab-dead-rules').click();
    await expect(page.getByTestId('dead-rules-panel')).toContainText('rule-dead');
    await page.getByTestId('tab-drift-alerts').click();
    await page.getByTestId('ack-alert-1').click();
    await expect(page.getByTestId('drift-alerts-panel')).toContainText('ACKNOWLEDGED');

    // 3. Navega para Conectores, cadastra, testa conectividade e remove
    await page.getByRole('link', { name: 'Conectores' }).click();
    await page.getByTestId('new-connector-btn').click();
    await expect(page.getByTestId('secret-warning')).toBeVisible();
    await page.getByTestId('input-connector-key').fill('bureau-score');
    await page.getByTestId('input-connector-name').fill('Bureau Score');
    await page.getByTestId('input-connector-url').fill('https://api.vendor.com');
    await page.getByTestId('input-connector-path').fill('/v1/score');
    await page.getByTestId('save-connector-btn').click();
    await expect(page.getByText('bureau-score')).toBeVisible();

    await page.getByTestId('test-bureau-score').click();
    await expect(page.getByTestId('connector-test-result')).toContainText('OK');
    await expect(page.getByTestId('connector-test-result')).toContainText('785');

    await page.getByTestId('delete-bureau-score').click();
    await expect(page.getByText('Nenhum conector cadastrado ainda.')).toBeVisible();
  });
});
