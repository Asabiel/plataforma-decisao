import { expect, test } from '@playwright/test';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Sandbox DMN Read-Only (Apache KIE) — E2E (US-011)', () => {
  test('CT-01..CT-06: deve simular DRD em DRAFT, sincronizar Formulário <-> JSON, validar JSON inválido, filtrar decisões e tratar 404 PUBLISHED', async ({
    page,
  }) => {
    const suffix = Date.now();
    const dmnKey = `credito-sandbox-${suffix}`;
    const dmnNamespace = `https://plataforma-decisao.local/dmn/${dmnKey}`;

    await installEnginesApiMock(
      page,
      [],
      [],
      [
        {
          id: 'kie-sb-1',
          engineKey: dmnKey,
          engineType: 'APACHE_KIE_DMN',
          name: 'Motor Crédito Sandbox DMN',
          description: 'Motor DMN com DRD para simulação E2E no Sandbox',
          modelNamespace: dmnNamespace,
          modelName: 'CreditoDrdE2E',
          latestPublishedVersion: null,
          version: 0,
          createdAt: '2026-11-22T00:00:00Z',
          updatedAt: '2026-11-22T00:00:00Z',
        },
      ],
      [
        {
          id: 'draft-sb-1',
          engineKey: dmnKey,
          dmnXml: '<definitions name="CreditoDrdE2E"><inputData name="score"/><decision name="FaixaRisco"/><decision name="Classificacao"/></definitions>',
          modelSummary: {
            modelNamespace: dmnNamespace,
            modelName: 'CreditoDrdE2E',
            decisionNames: ['Classificacao', 'FaixaRisco'],
            inputDataNames: ['score'],
          },
          xmlSizeBytes: 148,
          basedOnVersion: null,
          version: 0,
          updatedBy: 'ana',
          createdAt: '2026-11-22T00:05:00Z',
          updatedAt: '2026-11-22T00:05:00Z',
        },
      ]
    );

    // 1. Navega a partir dos detalhes do motor DMN para Sandbox DMN
    await page.goto(`/kie-engines/${dmnKey}`);
    await expect(page.getByRole('heading', { name: 'Motor Crédito Sandbox DMN' })).toBeVisible();
    await page.getByRole('link', { name: 'Sandbox DMN' }).click();

    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}/sandbox$`));
    await expect(page.getByRole('heading', { name: 'Sandbox DMN' })).toBeVisible();
    await expect(page.getByRole('note')).toContainText('somente leitura');

    // 2. Preenche campo dinâmico no Formulário e valida sincronização com Editor JSON
    await page.locator('#kie-sandbox-input-score').fill('780');
    await page.getByRole('tab', { name: 'Editor JSON' }).click();
    const jsonTextarea = page.locator('#kie-sandbox-json-textarea');
    await expect(jsonTextarea).toBeVisible();
    await expect(jsonTextarea).toHaveValue(/"score": 780/);

    // 3. Digita JSON inválido e confirma bloqueio preservando texto para correção
    await jsonTextarea.fill('{ "score": ');
    await expect(page.locator('p[role="alert"]')).toContainText('JSON inválido');
    await expect(page.getByRole('button', { name: 'Simular DMN' })).toBeDisabled();
    await expect(jsonTextarea).toHaveValue('{ "score": ');

    // Corrige JSON e simula DRAFT completo (todas as decisões do DRD)
    await jsonTextarea.fill('{"score": 820}');
    await expect(page.locator('p[role="alert"]')).toHaveCount(0);
    await page.getByRole('button', { name: 'Simular DMN' }).click();

    const resultPanel = page.locator('app-kie-dmn-simulation-result-panel');
    await expect(resultPanel).toContainText('Avaliação sem erros');
    await expect(resultPanel).toContainText('750');
    await expect(resultPanel).toContainText('APROVADO');
    await expect(resultPanel).toContainText('FaixaRisco');
    await expect(resultPanel).toContainText('Classificacao');

    // 4. Filtra decisão específica FaixaRisco via checkbox
    await page.getByLabel('FaixaRisco').check();
    await page.getByRole('button', { name: 'Simular DMN' }).click();

    const outputsPreview = resultPanel.locator('.json-preview');
    await expect(outputsPreview).toContainText('FaixaRisco');
    await expect(outputsPreview).not.toContainText('Classificacao');

    // 5. Seleciona PUBLISHED e valida tratamento ProblemDetail 404 KIE_SNAPSHOT_NOT_FOUND
    await page.locator('#kie-sandbox-target-select').selectOption('PUBLISHED');
    await page.getByRole('button', { name: 'Simular DMN' }).click();
    await expect(page.locator('app-problem-detail-alert')).toContainText('KIE_SNAPSHOT_NOT_FOUND');
  });
});
