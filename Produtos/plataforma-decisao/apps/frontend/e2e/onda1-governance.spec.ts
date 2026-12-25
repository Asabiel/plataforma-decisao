import { expect, test } from '@playwright/test';

test.describe('Onda 1 — Governança (EP-006)', () => {
  test('exibe diff de versões, análise estática, suíte de regressão e fila de aprovações 4-olhos', async ({ page }) => {
    await page.route('**/api/v1/auth/config', (route) =>
      route.fulfill({ json: { securityEnabled: false, issuerUri: null, clientId: null } })
    );
    await page.route('**/api/v1/auth/me', (route) =>
      route.fulfill({ json: { actorId: 'alice', displayName: 'Alice', roles: ['AUTHOR', 'APPROVER'] } })
    );
    await page.route('**/api/v1/change-requests**', (route) => {
      const url = route.request().url();
      if (url.endsWith('/cr-1')) {
        return route.fulfill({
          json: {
            id: 'cr-1',
            engineType: 'NATIVE',
            engineKey: 'credito-pf',
            type: 'PUBLISH_NATIVE',
            status: 'PENDING_APPROVAL',
            requesterId: 'alice',
            requesterName: 'Alice',
            approverId: null,
            approverName: null,
            targetDraftVersion: 2,
            targetChecksumSha256: 'sha256-abc',
            targetRollbackVersion: null,
            payloadSnapshot: {},
            staticAnalysisSummary: { errorCount: 0, warningCount: 0 },
            regressionRunId: 'run-1',
            reason: 'Publicar v2',
            decisionComment: null,
            resultVersionNumber: null,
            failureReason: null,
            version: 0,
            createdAt: '2026-12-24T12:00:00Z',
            decidedAt: null,
          },
        });
      }
      return route.fulfill({
        json: {
          items: [
            {
              id: 'cr-1',
              engineType: 'NATIVE',
              engineKey: 'credito-pf',
              type: 'PUBLISH_NATIVE',
              status: 'PENDING_APPROVAL',
              requesterId: 'alice',
              requesterName: 'Alice',
              approverId: null,
              approverName: null,
              targetDraftVersion: 2,
              targetChecksumSha256: 'sha256-abc',
              targetRollbackVersion: null,
              payloadSnapshot: {},
              staticAnalysisSummary: null,
              regressionRunId: 'run-1',
              reason: 'Publicar v2',
              decisionComment: null,
              resultVersionNumber: null,
              failureReason: null,
              version: 0,
              createdAt: '2026-12-24T12:00:00Z',
              decidedAt: null,
            },
          ],
          page: 0,
          size: 50,
          totalElements: 1,
          totalPages: 1,
        },
      });
    });
    await page.route('**/api/v1/engines/credito-pf/versions/diff**', (route) =>
      route.fulfill({
        json: {
          engineKey: 'credito-pf',
          fromRef: '1',
          toRef: 'DRAFT',
          diff: {
            hasDifferences: true,
            hitPolicyChanged: false,
            beforeHitPolicy: 'FIRST',
            afterHitPolicy: 'FIRST',
            contractChanges: [],
            ruleChanges: [
              { ruleId: 'r1', changeType: 'MODIFIED', changedFields: ['conditions'], beforeSummary: 'score >= 700', afterSummary: 'score >= 650' },
            ],
            defaultOutputChanged: false,
          },
        },
      })
    );
    await page.route('**/api/v1/engines/credito-pf/scenarios**', (route) =>
      route.fulfill({
        json: {
          items: [
            { id: 's1', engineType: 'NATIVE', engineKey: 'credito-pf', name: 'Score 800', description: null, input: { score: 800 }, expectedOutput: { decisao: 'APROVADO' }, expectedMatched: true, enabled: true, sourceFormat: 'MANUAL', version: 0, createdBy: 'alice', createdAt: '2026-12-24T12:00:00Z', updatedAt: '2026-12-24T12:00:00Z' },
          ],
          page: 0,
          size: 50,
          totalElements: 1,
          totalPages: 1,
        },
      })
    );
    await page.route('**/api/v1/engines/credito-pf/scenarios/runs**', (route) =>
      route.fulfill({ json: { items: [], page: 0, size: 10, totalElements: 0, totalPages: 0 } })
    );
    await page.route('**/api/v1/engines/credito-pf/scenarios/run', (route) =>
      route.fulfill({
        json: {
          id: 'run-1',
          engineType: 'NATIVE',
          engineKey: 'credito-pf',
          target: 'DRAFT',
          targetVersion: 2,
          targetChecksumSha256: 'sha',
          status: 'PASSED',
          totalScenarios: 1,
          passedCount: 1,
          failedCount: 0,
          durationMs: 14,
          results: [
            { scenarioId: 's1', scenarioName: 'Score 800', passed: true, actualMatched: true, expectedOutput: { decisao: 'APROVADO' }, actualOutput: { decisao: 'APROVADO' }, fieldDiffs: {}, errorMessage: null },
          ],
          executedBy: 'alice',
          executedAt: '2026-12-24T12:00:00Z',
        },
      })
    );

    // 1. Fila de aprovações + autoaprovação desabilitada (RN-022)
    await page.goto('/approvals');
    await expect(page.getByText('Fila de Aprovações (4-Olhos)')).toBeVisible();
    await page.getByRole('link', { name: 'Revisar' }).click();
    await expect(page.getByTestId('self-approval-warning')).toBeVisible();
    await expect(page.getByTestId('approve-btn')).toBeDisabled();

    // 2. Comparação de versões (US-018)
    await page.goto('/engines/credito-pf/versions/diff?from=1&to=DRAFT');
    await expect(page.getByTestId('native-diff-viewer')).toBeVisible();
    await expect(page.getByText('score >= 650')).toBeVisible();

    // 3. Suíte de regressão (US-020)
    await page.goto('/engines/credito-pf/tests');
    await expect(page.getByText('Score 800')).toBeVisible();
    await page.getByRole('button', { name: 'Executar Suíte (DRAFT)' }).click();
    await expect(page.getByTestId('latest-regression-run')).toBeVisible();
    await expect(page.getByText('PASSED')).toBeVisible();
  });
});
