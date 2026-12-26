import { expect, test } from '@playwright/test';
import { installEnginesApiMock } from './support/mock-engines-api';

test('CT-07 / CT-08: exibe topologia exclusiva DMN, instâncias no detalhe DMN e filtro por tipo em /topology', async ({
  page,
}) => {
  const nowIso = new Date().toISOString();
  const staleIso = new Date(Date.now() - 60_000).toISOString();

  await installEnginesApiMock(
    page,
    [
      {
        id: 'native-1',
        engineKey: 'motor-compartilhado',
        name: 'Motor Nativo Homônimo',
        description: 'Tabela nativa',
        inputFields: [{ name: 'score', type: 'NUMBER', required: true, description: null }],
        outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
        latestPublishedVersion: 1,
        version: 1,
        createdAt: nowIso,
        updatedAt: nowIso,
      },
    ],
    [
      {
        instanceId: 'nativo-replica-1',
        engineType: 'NATIVE',
        engineKey: 'motor-compartilhado',
        activeVersion: 1,
        connectivityStatus: 'ONLINE',
        syncStatus: 'SYNCHRONIZED',
        outdated: false,
        hostAddress: 'pd-nativo-1',
        executionsLastMinute: 15,
        startedAt: nowIso,
        lastHeartbeatAt: nowIso,
      },
      {
        instanceId: 'kie-credito-1',
        engineType: 'APACHE_KIE_DMN',
        engineKey: 'motor-compartilhado',
        activeVersion: 2,
        connectivityStatus: 'ONLINE',
        syncStatus: 'SYNCHRONIZED',
        outdated: false,
        hostAddress: 'pd-kie-credito-1',
        nodeName: 'k8s-zone-a',
        executionsLastMinute: 85,
        startedAt: nowIso,
        lastHeartbeatAt: nowIso,
      },
      {
        instanceId: 'kie-credito-2',
        engineType: 'APACHE_KIE_DMN',
        engineKey: 'motor-compartilhado',
        activeVersion: 1,
        connectivityStatus: 'OFFLINE',
        syncStatus: 'OUT_OF_SYNC',
        outdated: true,
        hostAddress: 'pd-kie-credito-2',
        executionsLastMinute: 0,
        startedAt: staleIso,
        lastHeartbeatAt: staleIso,
      },
    ],
    [
      {
        id: 'kie-1',
        engineKey: 'motor-compartilhado',
        engineType: 'APACHE_KIE_DMN',
        name: 'Motor DMN Homônimo',
        description: 'DRD DMN',
        modelNamespace: 'https://plataforma-decisao.local/dmn/motor-compartilhado',
        modelName: 'MotorCompartilhadoDRD',
        latestPublishedVersion: 2,
        version: 1,
        createdAt: nowIso,
        updatedAt: nowIso,
      },
    ]
  );

  // CT-07: Área exclusiva DMN -> Topologia DMN
  await page.goto('/kie-engines');
  await page.getByRole('link', { name: 'Topologia DMN' }).click();
  await expect(page).toHaveURL(/\/kie-engines\/topology$/);
  await expect(page.getByRole('heading', { name: 'Topologia DMN (Apache KIE)' })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'kie-credito-1', exact: true })).toBeVisible();
  await expect(page.getByRole('cell', { name: '85', exact: true })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'kie-credito-2', exact: true })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'nativo-replica-1', exact: true })).toHaveCount(0);

  // Detalhe do motor DMN exibe seção Instâncias DMN em Execução
  await page.getByRole('link', { name: 'Detalhes' }).first().click();
  await expect(page).toHaveURL(/\/kie-engines\/motor-compartilhado$/);
  await expect(page.getByRole('heading', { name: 'Instâncias DMN em Execução' })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'kie-credito-1', exact: true })).toBeVisible();

  // CT-08: Painel global /topology exibe ambos com badges distintos e permite filtrar por tipo
  await page.goto('/topology');
  await expect(page.getByText('Motor Nativo Homônimo')).toBeVisible();
  await expect(page.getByText('Motor DMN Homônimo')).toBeVisible();

  await page.getByRole('button', { name: 'Mais filtros' }).click();
  await page.getByLabel('Filtrar por tipo de motor').selectOption('APACHE_KIE_DMN');
  await expect(page.getByText('Motor DMN Homônimo')).toBeVisible();
  await expect(page.getByText('Motor Nativo Homônimo')).toHaveCount(0);

  await page.getByLabel('Filtrar por tipo de motor').selectOption('NATIVE');
  await expect(page.getByText('Motor Nativo Homônimo')).toBeVisible();
  await expect(page.getByText('Motor DMN Homônimo')).toHaveCount(0);
});
