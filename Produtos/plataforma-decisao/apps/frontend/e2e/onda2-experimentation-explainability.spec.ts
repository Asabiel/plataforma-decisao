import { expect, test } from '@playwright/test';

test.describe('Onda 2 — Experimentação Segura e Explicabilidade (EP-007)', () => {
  test('exibe experimentos, backtesting com matriz de impacto e auditoria com Decision Trace LGPD', async ({ page }) => {
    await page.route('**/api/v1/auth/config', (route) =>
      route.fulfill({ json: { securityEnabled: false, issuerUri: null, clientId: null } })
    );
    await page.route('**/api/v1/auth/me', (route) =>
      route.fulfill({ json: { actorId: 'alice', displayName: 'Alice', roles: ['AUTHOR', 'APPROVER', 'OPERATOR'] } })
    );
    await page.route('**/api/v1/change-requests**', (route) =>
      route.fulfill({ json: { items: [], page: 0, size: 50, totalElements: 0, totalPages: 0 } })
    );

    // Experimentos (US-022)
    await page.route('**/api/v1/engines/credito-pf/experiments/active', (route) =>
      route.fulfill({
        json: {
          id: 'exp-1',
          engineType: 'NATIVE',
          engineKey: 'credito-pf',
          mode: 'SPLIT',
          status: 'ACTIVE',
          championVersion: 1,
          challengerVersion: 2,
          challengerPercentage: 20,
          routingKeyField: 'clienteId',
          policyVersion: 1,
          dispatchStatus: 'SENT',
          createdBy: 'alice',
          approvedBy: null,
          promotedVersionNumber: null,
          createdAt: '2026-12-25T12:00:00Z',
          endedAt: null,
          version: 0,
          totalComparisons: 100,
          divergentCount: 5,
        },
      })
    );
    await page.route('**/api/v1/engines/credito-pf/experiments/exp-1/divergences**', (route) =>
      route.fulfill({
        json: {
          items: [
            {
              id: 'cmp-1',
              experimentId: 'exp-1',
              decisionId: 'dec-1',
              championVersion: 1,
              challengerVersion: 2,
              divergent: true,
              championSummary: { decisao: 'APROVADO' },
              challengerSummary: { decisao: 'REVISAO' },
              diffFields: ['decisao'],
              championTimeMs: 1.0,
              challengerTimeMs: 1.2,
              occurredAt: '2026-12-25T12:05:00Z',
            },
          ],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        },
      })
    );
    await page.route('**/api/v1/engines/credito-pf/experiments?*', (route) =>
      route.fulfill({ json: { items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } })
    );

    await page.goto('/engines/credito-pf/experiments');
    await expect(page.getByTestId('active-experiment-card')).toBeVisible();
    await expect(page.getByText('Champion v1 vs Challenger v2')).toBeVisible();
    await expect(page.getByText('Challenger 20%')).toBeVisible();

    // Backtesting (US-023)
    const btJob = {
      id: 'bt-1',
      engineType: 'NATIVE',
      engineKey: 'credito-pf',
      name: 'Estudo Score v2',
      status: 'COMPLETED',
      sourceType: 'UPLOAD_CSV',
      baselineVersion: 1,
      candidateTarget: 'DRAFT',
      candidateVersion: null,
      primaryOutputField: 'decisao',
      totalRows: 100,
      processedRows: 100,
      changedRows: 12,
      errorRows: 0,
      impactSummary: {
        totalRows: 100,
        unchangedRows: 88,
        changedRows: 12,
        changedPercentage: 12,
        errorRows: 0,
        baselineDistribution: { APROVADO: 80, NEGADO: 20 },
        candidateDistribution: { APROVADO: 68, REVISAO: 12, NEGADO: 20 },
        transitionMatrix: [
          { fromValue: 'APROVADO', toValue: 'APROVADO', count: 68 },
          { fromValue: 'APROVADO', toValue: 'REVISAO', count: 12 },
        ],
        avgBaselineMs: 0.4,
        p95BaselineMs: 1.1,
        avgCandidateMs: 0.5,
        p95CandidateMs: 1.2,
      },
      errorMessage: null,
      createdAt: '2026-12-25T12:00:00Z',
      completedAt: '2026-12-25T12:00:05Z',
    };
    await page.route('**/api/v1/engines/credito-pf/backtests?*', (route) =>
      route.fulfill({ json: { items: [btJob], page: 0, size: 20, totalElements: 1, totalPages: 1 } })
    );
    await page.route('**/api/v1/engines/credito-pf/backtests/bt-1', (route) =>
      route.fulfill({ json: btJob })
    );
    await page.route('**/api/v1/engines/credito-pf/backtests/bt-1/divergences**', (route) =>
      route.fulfill({ json: { items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } })
    );

    await page.goto('/engines/credito-pf/backtesting');
    await expect(page.getByText('Estudo Score v2')).toBeVisible();
    await page.getByRole('button', { name: 'Abrir' }).click();
    await expect(page.getByTestId('impact-matrix-table')).toBeVisible();
    await expect(page.getByText('REVISAO')).toBeVisible();

    // Auditoria & Decision Trace (US-024)
    const auditRecord = {
      decisionId: 'dec-999',
      correlationId: 'corr-999',
      engineType: 'NATIVE',
      engineKey: 'credito-pf',
      ruleVersion: 1,
      variant: 'CHAMPION',
      instanceId: 'pod-1',
      matched: true,
      appliedRuleId: 'r1',
      hasErrors: false,
      evaluationTimeMs: 0.8,
      evaluatedAt: '2026-12-25T12:00:00Z',
      expiresAt: '2027-03-25T12:00:00Z',
      inputMasked: { cpf: '***', score: 750 },
      outputMasked: { decisao: 'APROVADO' },
      trace: [{ ruleId: 'r1', status: 'MATCHED', conditions: [{ field: 'score', matched: true }] }],
    };
    await page.route('**/api/v1/audit/decisions?*', (route) =>
      route.fulfill({ json: { items: [auditRecord], page: 0, size: 20, totalElements: 1, totalPages: 1 } })
    );
    await page.route('**/api/v1/audit/decisions/dec-999', (route) =>
      route.fulfill({ json: auditRecord })
    );

    await page.goto('/audit');
    await expect(page.getByText('Campos sensíveis mascarados (LGPD)')).toBeVisible();
    await expect(page.getByText('dec-999')).toBeVisible();
    await page.getByRole('link', { name: 'Ver trace' }).click();
    await expect(page.getByTestId('decision-trace-section')).toBeVisible();
    await expect(page.getByRole('cell', { name: 'MATCHED', exact: true })).toBeVisible();
  });
});
