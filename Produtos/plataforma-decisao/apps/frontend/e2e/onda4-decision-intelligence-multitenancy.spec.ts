import { expect, test } from '@playwright/test';

test.describe('Onda 4 — Decision Intelligence Híbrida e Ciclo Multi-Ambiente', () => {
  test('navega pelas telas de Modelos ML, Promoções, Tenants e GitOps com seletor de tenant', async ({ page }) => {
    await page.route('**/api/v1/auth/config', (route) =>
      route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ securityEnabled: false }) }),
    );
    await page.route('**/api/v1/change-requests?*', (route) =>
      route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ items: [], totalElements: 0 }) }),
    );
    await page.route('**/api/v1/engines?*', (route) =>
      route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }) }),
    );
    await page.route('**/api/v1/ml-models', (route) => {
      if (route.request().method() === 'POST') {
        return route.fulfill({
          status: 201,
          contentType: 'application/json',
          body: JSON.stringify({ id: 'm1', tenantId: 'default', modelKey: 'score-onnx', name: 'Score ONNX', description: '', format: 'ONNX', status: 'ACTIVE', latestVersion: 0, createdBy: 'alice', createdAt: '', updatedAt: '' }),
        });
      }
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify([{ id: 'm1', tenantId: 'default', modelKey: 'score-onnx', name: 'Score ONNX', description: '', format: 'ONNX', status: 'ACTIVE', latestVersion: 1, createdBy: 'alice', createdAt: '', updatedAt: '' }]),
      });
    });
    await page.route('**/api/v1/promotions/history*', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify([{ id: 'p1', bundleId: 'bundle-1234', tenantId: 'default', sourceEnvironment: 'DEV', targetEnvironment: 'HML', engineType: 'NATIVE', engineKey: 'credito', sourceVersionNumber: 1, targetVersionNumber: null, mode: 'AS_DRAFT', status: 'APPLIED_AS_DRAFT', changeRequestId: null, checksumSha256: 'abcd', signatureAlgorithm: 'HMAC_SHA256', importedBy: 'alice', importedAt: '2026-12-25T12:00:00Z' }]),
      }),
    );
    await page.route('**/api/v1/tenants', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify([
          { tenantId: 'default', displayName: 'Default', description: 'Padrão', active: true, createdAt: '', updatedAt: '' },
          { tenantId: 'credito-pj', displayName: 'Crédito PJ', description: 'PJ', active: true, createdAt: '', updatedAt: '' },
        ]),
      }),
    );
    await page.route('**/api/v1/gitops/sync-runs?*', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify([{ id: 'r1', configId: 'c1', tenantId: 'default', commitSha: 'abcdef123456', branch: 'main', status: 'APPLIED', appliedFiles: ['rules/credito.json'], createdChangeRequestIds: ['cr-1'], errorMessage: null, receivedAt: '2026-12-25T12:00:00Z' }]),
      }),
    );
    await page.route('**/api/v1/gitops/configs/*', (route) =>
      route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ id: 'c1', tenantId: 'default', repositoryUrl: 'https://github.com/org/rules.git', branch: 'main', pathPrefix: 'rules/', webhookSecretEnvVarName: 'GITOPS_WEBHOOK_SECRET', autoCreateChangeRequest: true, enabled: true, updatedBy: 'admin', updatedAt: '' }),
      }),
    );

    await page.goto('/ml-models');
    await expect(page.getByTestId('ml-models-table')).toContainText('score-onnx');
    await expect(page.getByTestId('tenant-selector')).toBeVisible();

    await page.goto('/promotions');
    await expect(page.getByTestId('promotions-table')).toContainText('APPLIED_AS_DRAFT');

    await page.goto('/tenants');
    await expect(page.getByTestId('tenants-table')).toContainText('credito-pj');
    await page.getByTestId('tenant-selector').selectOption('credito-pj');
    await expect(page.getByTestId('tenant-selector')).toHaveValue('credito-pj');

    await page.goto('/gitops');
    await expect(page.getByTestId('gitops-runs-table')).toContainText('APPLIED');
  });
});
