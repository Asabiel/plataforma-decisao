import { expect, test } from '@playwright/test';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Motores DMN (Apache KIE) — Área Exclusiva E2E (US-009)', () => {
  test('CT-02..CT-08: deve navegar para área DMN, cadastrar, validar duplicidade preservando formulário, editar e manter segregação total com motores nativos', async ({
    page,
  }) => {
    const suffix = Date.now();
    const dmnKey = `credito-dmn-${suffix}`;
    const dmnSecondKey = `fraude-dmn-${suffix}`;

    await installEnginesApiMock(page, [
      {
        id: 'native-1',
        engineKey: `motor-nativo-${suffix}`,
        name: 'Motor Nativo Isolado',
        description: 'Não deve aparecer em /kie-engines',
        inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: null }],
        outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
        latestPublishedVersion: null,
        version: 0,
        createdAt: '2026-11-21T19:00:00Z',
        updatedAt: '2026-11-21T19:00:00Z',
      },
    ]);

    // 1. Acessa Portal e navega pelo item exclusivo Motores DMN (KIE)
    await page.goto('/engines');
    await expect(page.getByRole('heading', { name: 'Motores de Decisão' })).toBeVisible();
    await page.getByRole('link', { name: 'Motores DMN (KIE)' }).click();

    await expect(page).toHaveURL(/\/kie-engines$/);
    await expect(page.getByRole('heading', { name: 'Motores DMN (Apache KIE)' })).toBeVisible();
    if (process.env['E2E_LIVE_BACKEND'] !== 'true') {
      await expect(page.getByRole('heading', { name: 'Nenhum motor DMN cadastrado' })).toBeVisible();
      await expect(page.getByText(`motor-nativo-${suffix}`)).toHaveCount(0);
    }

    // 2. Cadastra primeiro motor DMN
    await page.getByRole('link', { name: 'Novo motor DMN' }).click();
    await expect(page).toHaveURL(/\/kie-engines\/new$/);

    await page.getByLabel('engineKey *').fill(dmnKey);
    await page.getByLabel('Nome *').fill('Avaliação de Crédito DMN');
    await page.getByLabel('Namespace do Modelo DMN *').fill(`https://plataforma-decisao.local/dmn/${dmnKey}`);
    await page.getByLabel('Nome do Modelo DMN *').fill('CreditoPF');
    await page.getByLabel('Descrição').fill('Motor DMN com DRD para concessão PF');
    await page.getByRole('button', { name: 'Cadastrar motor DMN' }).click();

    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}$`));
    await expect(page.getByRole('heading', { name: 'Avaliação de Crédito DMN' })).toBeVisible();
    await expect(page.getByText('APACHE_KIE_DMN').first()).toBeVisible();
    await expect(page.getByText('CreditoPF')).toBeVisible();

    await page.reload();
    await expect(page.getByRole('heading', { name: 'Avaliação de Crédito DMN' })).toBeVisible();

    // 3. Testa rejeição de engineKey duplicado (409) preservando formulário
    await page.getByRole('link', { name: /Voltar para motores DMN/i }).click();
    await page.getByRole('link', { name: 'Novo motor DMN' }).click();
    await page.getByLabel('engineKey *').fill(dmnKey);
    await page.getByLabel('Nome *').fill('Tentativa Duplicada DMN');
    await page.getByLabel('Namespace do Modelo DMN *').fill('https://plataforma-decisao.local/dmn/dup');
    await page.getByLabel('Nome do Modelo DMN *').fill('ModeloDup');
    await page.getByRole('button', { name: 'Cadastrar motor DMN' }).click();

    await expect(page.getByRole('alert')).toContainText('KIE_ENGINE_ALREADY_EXISTS');
    await expect(page.getByLabel('engineKey *')).toHaveValue(dmnKey);
    await expect(page.getByLabel('Nome *')).toHaveValue('Tentativa Duplicada DMN');

    // Corrige engineKey para criar segundo motor DMN e validar busca
    await page.getByLabel('engineKey *').fill(dmnSecondKey);
    await page.getByLabel('Nome *').fill('Antifraude DMN');
    await page.getByLabel('Nome do Modelo DMN *').fill('FraudeScore');
    await page.getByRole('button', { name: 'Cadastrar motor DMN' }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnSecondKey}$`));

    await page.getByRole('link', { name: /Voltar para motores DMN/i }).click();
    await expect(page.locator('tr', { hasText: dmnKey })).toBeVisible();
    await expect(page.locator('tr', { hasText: dmnSecondKey })).toBeVisible();

    // Filtra pelo modelo DMN
    await page.getByLabel('Buscar por engineKey, nome ou modelo DMN').fill('FraudeScore');
    await page.getByRole('button', { name: 'Buscar' }).click();
    await expect(page.locator('tr', { hasText: dmnSecondKey })).toBeVisible();
    await expect(page.locator('tr', { hasText: dmnKey })).toHaveCount(0);

    await page.getByLabel('Buscar por engineKey, nome ou modelo DMN').fill('');
    await page.getByRole('button', { name: 'Buscar' }).click();

    // 4. Edição controlada mantendo engineKey somente leitura
    await page.getByRole('button', { name: `Editar motor DMN ${dmnKey}` }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}/edit$`));

    const keyField = page.getByLabel('engineKey *');
    await expect(keyField).toHaveAttribute('readonly', '');
    await expect(keyField).toHaveAttribute('aria-readonly', 'true');

    await page.getByLabel('Nome *').fill('Avaliação de Crédito DMN v2');
    await page.getByLabel('Nome do Modelo DMN *').fill('CreditoPFV2');
    await page.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}$`));
    await expect(page.getByRole('heading', { name: 'Avaliação de Crédito DMN v2' })).toBeVisible();
    await expect(page.getByText('CreditoPFV2')).toBeVisible();

    // 5. Garante que motores DMN NÃO aparecem na rota nativa /engines
    await page.getByRole('link', { name: 'Motores', exact: true }).click();
    await expect(page).toHaveURL(/\/engines$/);
    await expect(page.getByText(dmnKey)).toHaveCount(0);
    await expect(page.getByText(dmnSecondKey)).toHaveCount(0);
  });
});
