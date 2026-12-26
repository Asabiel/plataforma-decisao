import { test, expect, Page } from '@playwright/test';

const now = '2026-12-26T10:00:00Z';
const runId = '20261226-070000';
const engines = ['credito', 'seguro', 'fraude', 'limite'].map((engineKey, i) => {
  const engineType = i % 2 ? 'APACHE_KIE_DMN' : 'NATIVE';
  const volume = [2730, 3560, 1420, 1924][i];
  const instance = {
    engineKey,
    engineType,
    instanceId: 'runtime-' + i,
    connectivityStatus: i === 1 ? 'OFFLINE' : 'ONLINE',
    syncStatus: i === 1 ? 'OUT_OF_SYNC' : 'SYNCHRONIZED',
    outdated: i === 1,
    activeVersion: 2,
    executionsLastMinute: volume,
    lastHeartbeatAt: now,
    startedAt: now,
    nodeName: 'node-a',
  };
  return {
    engineKey,
    engineType,
    engineName: [
      'Elegibilidade de crédito',
      'Seguro residencial',
      'Prevenção a fraude',
      'Limite de compras',
    ][i],
    registered: true,
    latestPublishedVersion: i === 1 ? 3 : 2,
    totalExecutionsLastMinute: volume,
    instances: [instance],
    onlineCount: i === 1 ? 0 : 1,
    offlineCount: i === 1 ? 1 : 0,
    outOfSyncCount: i === 1 ? 1 : 0,
  };
});
const snapshot = {
  evaluatedAt: now,
  heartbeatTimeoutSeconds: 30,
  totalEngines: 4,
  totalOnlineInstances: 3,
  totalOfflineInstances: 1,
  totalOutOfSyncInstances: 1,
  totalExecutionsLastMinute: 9634,
  engines,
};
const motors = engines.map(({ engineKey, engineType }, i) => ({
  engineKey,
  engineType,
  async: i % 2 === 1,
  sent: 100,
  received: 100,
  errors: 0,
  invalid: 0,
  duplicates: 0,
  missing: 0,
  pending: 0,
  p95Ms: [15, 4450, 23, 3501][i],
  p99Ms: 5000,
}));
async function mock(page: Page) {
  await page.route('**/api/v1/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    if (path.endsWith('/tenants')) {
      return route.fulfill({
        json: [
          {
            tenantId: 'default',
            displayName: 'Principal',
            description: 'Operação compartilhada',
            active: true,
          },
          {
            tenantId: 'credito-pj',
            displayName: 'Crédito PJ',
            description: 'Crédito para empresas',
            active: true,
          },
        ],
      });
    }
    const json = path.endsWith('/topology')
      ? snapshot
      : path.endsWith('/auth/config')
        ? { securityEnabled: false }
        : path.endsWith('/auth/me')
          ? { roles: [] }
          : path.endsWith('engines') || path.includes('change-requests') || path.includes('audit')
            ? { items: [], totalElements: 0, totalPages: 0, page: 0, size: 20 }
            : [];
    return route.fulfill({ json });
  });
  await page.route('**/demo/' + runId, (route) =>
    route.fulfill({ json: { runId, closed: true, updatedAt: now, motors } }),
  );
}
test.beforeEach(async ({ page }) => mock(page));
test('CT-01 · navegação, foco e larguras do Portal', async ({ page }) => {
  test.setTimeout(100000);
  const errors: string[] = [];
  page.on('pageerror', (e) => errors.push(e.message));
  await page.setViewportSize({ width: 320, height: 810 });
  await page.goto('/');
  await expect(page.locator('h1')).toHaveText('Visão geral');
  const menu = page.getByRole('button', { name: 'Menu', exact: true });
  await menu.focus();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('dialog').getByRole('link')).toHaveCount(13);
  await page.keyboard.press('Escape');
  await expect(menu).toBeFocused();
  await menu.click();
  await page.getByRole('dialog').getByRole('link', { name: 'Motores', exact: true }).click();
  await page.getByRole('link', { name: 'Apache KIE / DMN', exact: true }).click();
  await expect(page.locator('h1')).toContainText('DMN');
  const paths = await page
    .locator('aside nav a')
    .evaluateAll((links) => links.map((link) => link.getAttribute('href')!));
  expect(paths).toHaveLength(13);
  for (const path of paths) {
    await page.goto(path);
    await expect(page.locator('main h1').first()).toBeVisible();
    for (const width of [320, 390, 768, 1440]) {
      await page.setViewportSize({ width, height: 900 });
      await page.evaluate(
        () => new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve))),
      );
      const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
      expect.soft(overflow, path + ' ' + width).toBeLessThanOrEqual(1);
      if (
        process.env['PD_PREVIEW'] &&
        [320, 1440].includes(width) &&
        ['/overview', '/topology', '/tenants', '/gitops', '/engines', '/continuity'].includes(path)
      ) {
        await page.screenshot({
          path: process.env['PD_PREVIEW'] + path + '-' + width + '.png',
          fullPage: true,
        });
      }
    }
  }
  expect(errors).toEqual([]);
  await page.getByRole('button', { name: 'Alternar barra lateral' }).click();
  await expect(page.getByRole('link', { name: 'Visão geral' })).toBeVisible();
});
test('CT-02 · da rodada Kafka ao motor e à instância', async ({ page }) => {
  await page.goto('/overview?rodada=' + runId);
  await page.getByRole('button', { name: 'Kafka' }).click();
  await expect(page.locator('.totals b').first()).toHaveText('200');
  await expect(page.locator('.latency a')).toHaveCount(2);
  if (process.env['PD_PREVIEW']) {
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.screenshot({ path: process.env['PD_PREVIEW'] + '/rodada-kafka.png', fullPage: true });
  }
  await page.locator('.latency a').first().click();
  await expect(page.getByRole('searchbox')).toHaveValue('seguro');
  await expect(page.getByRole('button', { name: 'Kafka' })).toHaveAttribute('aria-pressed', 'true');
  await expect(page.getByText('runtime-1', { exact: true }).first()).toBeVisible();
  await page.locator('.latency a').last().click();
  await expect(page.getByRole('searchbox')).toHaveValue('limite');
  await expect(page.getByText('runtime-3', { exact: true }).first()).toBeVisible();
});
test('CT-03 · mantém a leitura e avisa sobre falha de atualização', async ({ page }) => {
  await page.goto('/overview');
  await expect(page.locator('.row').nth(1)).toContainText('Seguro residencial');
  await page.route('**/api/v1/topology', (route) => route.fulfill({ status: 503, json: {} }));
  await page.getByRole('button', { name: 'Atualizar agora' }).click();
  await expect(page.getByText(/Dados desatualizados/)).toBeVisible();
  await expect(page.locator('.row').nth(1)).toContainText('Seguro residencial');
});
test('CT-04 · valida o relatório antes de exibir a evidência', async ({ page }) => {
  await page.goto('/evidence');
  const file = page.locator('input[type=file]');
  const send = (obj: unknown) =>
    file.setInputFiles({
      name: 'continuidade.json',
      mimeType: 'application/json',
      buffer: Buffer.from(JSON.stringify(obj)),
    });
  await send({
    run: 'local',
    context: 'kind',
    passed: true,
    targets: [
      {
        module: 'runtime',
        key: 'credito',
        replicas: [{ pod: 'a', node: 'b', ms: 481 }],
        phases: [{ name: 'rolling-update', samples: 10, errors: 0 }],
      },
    ],
  });
  await expect(page.getByText('481 ms')).toBeVisible();
  await send({});
  await expect(page.getByRole('alert')).toContainText('Arquivo inválido');
  await expect(page.getByText('481 ms')).toHaveCount(0);
});
test('troca de tenant preserva o contexto após recarga e desativa a rodada local', async ({ page }) => {
  await page.goto('/tenants?rodada=' + runId);
  await expect(page.getByTestId('tenants-table')).toContainText('Crédito PJ');
  await Promise.all([
    page.waitForEvent('load'),
    page.getByTestId('tenant-selector').selectOption('credito-pj'),
  ]);
  await expect(page.getByTestId('tenant-selector')).toHaveValue('credito-pj');
  await page.getByRole('link', { name: 'Visão geral' }).click();
  await expect(page).toHaveURL(/\/overview$/);
  await expect(page.locator('.run')).toHaveCount(0);
});
