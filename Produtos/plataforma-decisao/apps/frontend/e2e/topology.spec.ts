import { expect, test } from '@playwright/test';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Topologia em Tempo Real e Instâncias Isoladas — Fluxos E2E (US-006)', () => {
  test('CT-07: deve navegar pelo menu Topologia e exibir painel acessível', async ({ page }) => {
    await installEnginesApiMock(page);
    await page.goto('/engines');

    await page.getByRole('link', { name: 'Topologia' }).click();
    await expect(page).toHaveURL(/\/topology$/);
    await expect(page.getByRole('heading', { name: 'Topologia de Instâncias' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Atualizar agora' })).toBeVisible();

    if (process.env['E2E_LIVE_BACKEND'] !== 'true') {
      await expect(page.getByText('Nenhuma instância de motor detectada ainda')).toBeVisible();
    } else {
      await expect(page.getByRole('region', { name: 'Resumo da topologia em tempo real' })).toBeVisible();
    }
  });

  test('CT-07: deve renderizar instâncias ONLINE, OFFLINE e DEFASADA, filtrar e exibir no detalhe do motor', async ({
    page,
  }) => {
    if (process.env['E2E_LIVE_BACKEND'] === 'true') {
      await page.goto('/topology');
      await expect(page.getByRole('heading', { name: 'Topologia de Instâncias' })).toBeVisible();
      await page.getByRole('button', { name: 'Atualizar agora' }).click();
      await expect(page.locator('[role="alert"]')).toHaveCount(0);
      return;
    }

    await installEnginesApiMock(
      page,
      [
        {
          id: 'eng-topo-1',
          engineKey: 'elegibilidade-credito',
          name: 'Elegibilidade de Crédito',
          description: 'Motor Topologia E2E',
          inputFields: [{ name: 'score', type: 'NUMBER', required: true, description: null }],
          outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
          latestPublishedVersion: 3,
          version: 0,
          createdAt: '2026-11-21T14:00:00Z',
          updatedAt: '2026-11-21T14:00:00Z',
        },
      ],
      [
        {
          instanceId: 'credito-01',
          engineKey: 'elegibilidade-credito',
          activeVersion: 3,
          connectivityStatus: 'ONLINE',
          syncStatus: 'SYNCHRONIZED',
          outdated: false,
          hostAddress: '172.18.0.10',
          nodeName: 'k8s-node-1',
          executionsLastMinute: 120,
          startedAt: '2026-11-21T14:00:00Z',
          lastHeartbeatAt: '2026-11-21T15:09:55Z',
        },
        {
          instanceId: 'credito-02',
          engineKey: 'elegibilidade-credito',
          activeVersion: 2,
          connectivityStatus: 'OFFLINE',
          syncStatus: 'OUT_OF_SYNC',
          outdated: true,
          hostAddress: '172.18.0.11',
          executionsLastMinute: 0,
          startedAt: '2026-11-21T14:00:00Z',
          lastHeartbeatAt: '2026-11-21T15:08:00Z',
        },
      ]
    );

    await page.goto('/topology');
    await expect(page.getByText('Atenção: há instâncias offline ou com versão defasada')).toBeVisible();
    await page.getByRole('button', { name: /Elegibilidade de Crédito/ }).click();
    await expect(page.getByText('credito-01')).toBeVisible();
    await expect(page.getByText('credito-02')).toBeVisible();
    await expect(page.getByText('Execuções (últ. 1 min)')).toBeVisible();
    await expect(page.getByText('k8s-node-1')).toBeVisible();
    await expect(page.getByLabel('Versão da instância defasada')).toBeVisible();

    await page.getByRole('button', { name: 'Mais filtros' }).click();
    await page.getByLabel('Filtrar por conectividade').selectOption('ONLINE');
    await expect(page.getByText('credito-01')).toBeVisible();
    await expect(page.getByText('credito-02')).toHaveCount(0);

    await page.getByRole('button', { name: 'Limpar' }).click();
    await expect(page.getByText('credito-02')).toBeVisible();

    await page.getByRole('link', { name: 'Detalhes' }).click();
    await expect(page).toHaveURL(/\/engines\/elegibilidade-credito$/);
    await expect(page.getByRole('heading', { name: 'Instâncias em execução' })).toBeVisible();
    await expect(page.getByText('credito-01')).toBeVisible();
  });
});
