import { expect, test } from '@playwright/test';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Publicação Imutável DMN & Histórico de Versões (US-012)', () => {
  test('CT-07..CT-08: deve publicar v1, inspecionar snapshot readOnly, publicar v2 após editar rascunho, simular PUBLISHED v1 e isolar área nativa', async ({
    page,
  }) => {
    const suffix = Date.now();
    const dmnKey = `credito-pub-e2e-${suffix}`;
    const dmnNamespace = `https://plataforma-decisao.local/dmn/${dmnKey}`;
    const v1Xml = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/" name="CreditoPubE2E" namespace="${dmnNamespace}">
  <inputData name="score"/>
  <decision name="Classificacao"/>
  <decisionTable><rule><inputEntry><text>&gt;= 700</text></inputEntry></rule></decisionTable>
</definitions>`;

    await installEnginesApiMock(
      page,
      [],
      [],
      [
        {
          id: 'kie-pub-e2e-1',
          engineKey: dmnKey,
          engineType: 'APACHE_KIE_DMN',
          name: 'Motor Crédito Publicação DMN',
          description: 'Motor DMN E2E para publicação imutável US-012',
          modelNamespace: dmnNamespace,
          modelName: 'CreditoPubE2E',
          latestPublishedVersion: null,
          version: 0,
          createdAt: '2026-11-22T00:00:00Z',
          updatedAt: '2026-11-22T00:00:00Z',
        },
      ],
      [
        {
          id: 'draft-pub-1',
          engineKey: dmnKey,
          dmnXml: v1Xml,
          modelSummary: {
            modelNamespace: dmnNamespace,
            modelName: 'CreditoPubE2E',
            decisionNames: ['Classificacao'],
            inputDataNames: ['score'],
          },
          xmlSizeBytes: Buffer.byteLength(v1Xml, 'utf8'),
          basedOnVersion: null,
          version: 0,
          updatedBy: 'ana.dmn',
          createdAt: '2026-11-22T00:05:00Z',
          updatedAt: '2026-11-22T00:05:00Z',
        },
      ]
    );

    // 1. Acessa detalhe do motor DMN e navega para Versões e Publicação
    await page.goto(`/kie-engines/${dmnKey}`);
    await expect(page.getByRole('heading', { name: 'Motor Crédito Publicação DMN' })).toBeVisible();
    await page.getByRole('link', { name: 'Versões e Publicação' }).click();

    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}/versions$`));
    await expect(page.getByRole('heading', { name: 'Nenhuma versão DMN publicada ainda' })).toBeVisible();

    // 2. Publica v1 via modal acessível
    await page.getByRole('button', { name: 'Publicar v1' }).click();
    const publishDialog = page.getByRole('dialog');
    await expect(publishDialog).toBeVisible();
    await expect(publishDialog).toContainText('CreditoPubE2E');
    await publishDialog.locator('#kie-publish-release-notes').fill('Corte inicial 700 pontos');
    await publishDialog.getByRole('button', { name: 'Confirmar publicação' }).click();

    await expect(page.locator('.success-banner')).toContainText('Snapshot DMN v1 publicado com sucesso');
    await expect(page.locator('.active-indicator')).toContainText('v1');
    const v1Row = page.locator('tbody tr[data-version="1"]');
    await expect(v1Row).toContainText('Versão ativa');
    await expect(v1Row).toContainText('SENT · Enviada');
    await expect(v1Row).toContainText('Corte inicial 700 pontos');

    // 3. Abre drawer de inspeção somente leitura (SHA-256, metadata, XML sem controles de edição)
    await v1Row.getByRole('button', { name: 'Visualizar snapshot' }).click();
    const drawer = page.locator('app-kie-version-snapshot-drawer aside[role="dialog"]');
    await expect(drawer).toBeVisible();
    await expect(drawer).toContainText('Snapshot DMN somente leitura');
    await expect(drawer).toContainText(/[0-9a-f]{64}/);
    await expect(drawer).toContainText('SENT · Enviada');
    await expect(drawer.getByRole('button', { name: /Salvar|Excluir|Editar/i })).toHaveCount(0);

    await drawer.getByRole('tab', { name: 'XML DMN (somente leitura)' }).click();
    await expect(drawer.locator('pre.xml-pre')).toContainText('&gt;= 700');

    await drawer.press('Escape');
    await expect(drawer).toHaveCount(0);

    // 4. Edita rascunho DMN via XML para cutoff 850 e publica v2
    await page.getByRole('link', { name: 'Editor DMN' }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}/editor$`));
    await expect(page.locator('.visual-host__loading')).toHaveCount(0, { timeout: 20_000 });
    await page.getByRole('tab', { name: 'Código XML (.dmn)' }).click();
    const xmlEditor = page.locator('#dmn-xml-editor');
    await xmlEditor.fill(v1Xml.replace('&gt;= 700', '&gt;= 850'));
    await page.getByRole('button', { name: 'Salvar rascunho' }).click();
    await expect(page.getByRole('status')).toContainText('versão 1');

    await page.getByRole('link', { name: 'Versões e Publicação' }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}/versions$`));
    await page.getByRole('button', { name: 'Publicar nova versão' }).click();
    await page.getByRole('dialog').locator('#kie-publish-release-notes').fill('Corte ajustado para 850');
    await page.getByRole('dialog').getByRole('button', { name: 'Confirmar publicação' }).click();

    await expect(page.locator('.success-banner')).toContainText('Snapshot DMN v2 publicado com sucesso');
    const rows = page.locator('tbody tr');
    await expect(rows).toHaveCount(2);
    await expect(rows.nth(0)).toHaveAttribute('data-version', '2');
    await expect(rows.nth(0)).toContainText('Versão ativa');
    await expect(rows.nth(1)).toHaveAttribute('data-version', '1');
    await expect(rows.nth(1)).not.toContainText('Versão ativa');

    // 5. Simula v1 (cutoff 700) no Sandbox DMN e compara com DRAFT (cutoff 850)
    await page.locator('tbody tr[data-version="1"]').getByRole('link', { name: 'Simular no Sandbox' }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}/sandbox\\?target=PUBLISHED&version=1$`));
    await expect(page.locator('#kie-sandbox-target-select')).toHaveValue('PUBLISHED');
    await page.locator('#kie-sandbox-input-score').fill('760');
    await page.getByRole('button', { name: 'Simular DMN' }).click();
    await expect(page.locator('app-kie-dmn-simulation-result-panel')).toContainText('APROVADO');

    await page.locator('#kie-sandbox-target-select').selectOption('DRAFT');
    await page.getByRole('button', { name: 'Simular DMN' }).click();
    await expect(page.locator('app-kie-dmn-simulation-result-panel')).toContainText('REPROVADO');

    // 6. CT-08: Valida isolamento da área nativa (/engines)
    await page.goto('/engines');
    await expect(page.getByText(dmnKey)).toHaveCount(0);
  });
});
