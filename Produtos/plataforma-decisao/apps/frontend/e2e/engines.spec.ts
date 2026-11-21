import { expect, test } from '@playwright/test';
import { EnginesPage } from './pages/engines.page';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Motores de Decisão — Fluxos E2E (US-001)', () => {
  test('CT-01 -> CT-02 -> CT-03 -> CT-12: deve cadastrar, listar, detalhar, editar mantendo engineKey imutável e persistir após reload', async ({
    page,
  }) => {
    await installEnginesApiMock(page);
    const enginesPage = new EnginesPage(page);

    const engineKey = `elegibilidade-credito-${Date.now()}`;
    const initialName = 'Elegibilidade de Crédito PF';
    const updatedName = 'Elegibilidade de Crédito PF v2';
    const updatedDescription = 'Motor atualizado e verificado após reload E2E';

    await enginesPage.gotoList();
    if (process.env['E2E_LIVE_BACKEND'] !== 'true') {
      await expect(page.getByRole('heading', { name: 'Nenhum motor cadastrado' })).toBeVisible();
    }

    await enginesPage.clickNewEngine();
    await enginesPage.fillMetadata({
      engineKey,
      name: initialName,
      description: 'Avalia elegibilidade inicial PF',
    });

    await enginesPage.fillContractRow('input', 0, {
      name: 'idade',
      type: 'NUMBER',
      required: true,
      description: 'Idade do solicitante',
    });
    const secondInputIndex = await enginesPage.addContractRow('input');
    await enginesPage.fillContractRow('input', secondInputIndex, {
      name: 'rendaMensal',
      type: 'NUMBER',
      required: true,
    });

    await enginesPage.fillContractRow('output', 0, {
      name: 'aprovado',
      type: 'BOOLEAN',
    });

    await enginesPage.submitCreate();

    // CT-03: página de detalhes após cadastro
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}$`));
    await expect(page.getByRole('heading', { name: initialName })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Contrato de Entrada (2)' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Contrato de Saída (1)' })).toBeVisible();
    await expect(page.getByText('rendaMensal')).toBeVisible();

    // CT-02: retornar à listagem e validar persistência após reload
    await page.getByRole('link', { name: /Voltar para motores/i }).click();
    await expect(page).toHaveURL(/\/engines$/);
    const engineRow = page.locator('tr', { hasText: engineKey });
    await expect(engineRow).toBeVisible();
    await expect(engineRow).toContainText('2 entrada(s) / 1 saída(s)');

    await page.reload();
    await expect(engineRow).toBeVisible();
    await expect(engineRow).toContainText(initialName);

    // CT-12: abrir edição com engineKey somente leitura, atualizar metadados e contrato
    await enginesPage.openEditFromList(engineKey);
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/edit$`));
    await expect(page.getByRole('heading', { name: 'Editar Motor de Decisão' })).toBeVisible();

    const keyInput = enginesPage.engineKeyInput();
    await expect(keyInput).toHaveValue(engineKey);
    await expect(keyInput).toHaveAttribute('readonly', '');
    await expect(keyInput).toHaveAttribute('aria-readonly', 'true');
    await expect(keyInput).not.toBeEditable();

    await enginesPage.fillMetadata({
      name: updatedName,
      description: updatedDescription,
    });
    const secondOutputIndex = await enginesPage.addContractRow('output');
    await enginesPage.fillContractRow('output', secondOutputIndex, {
      name: 'motivoDecisao',
      type: 'STRING',
      description: 'Justificativa da decisão',
    });

    await enginesPage.submitEdit();

    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}$`));
    await expect(page.getByRole('heading', { name: updatedName })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Contrato de Saída (2)' })).toBeVisible();
    await expect(page.getByText('motivoDecisao')).toBeVisible();

    // Persistência após reload completo na tela de detalhes
    await page.reload();
    await expect(page.getByRole('heading', { name: updatedName })).toBeVisible();
    await expect(page.getByText(updatedDescription)).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Contrato de Saída (2)' })).toBeVisible();
    await expect(page.getByText('motivoDecisao')).toBeVisible();
  });

  test('CT-11: deve exibir ProblemDetail 409 RN-001 ao tentar cadastrar engineKey duplicado mantendo dados preenchidos', async ({
    page,
  }) => {
    const duplicateKey = `elegibilidade-duplicado-${Date.now()}`;
    await installEnginesApiMock(page, [
      {
        id: 'eng-seed-1',
        engineKey: duplicateKey,
        name: 'Motor Já Existente',
        description: 'Seed inicial',
        inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: null }],
        outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
        latestPublishedVersion: null,
        version: 0,
        createdAt: '2026-11-20T18:00:00Z',
        updatedAt: '2026-11-20T18:00:00Z',
      },
    ]);

    const enginesPage = new EnginesPage(page);

    if (process.env['E2E_LIVE_BACKEND'] === 'true') {
      await enginesPage.gotoNew();
      await enginesPage.fillMetadata({ engineKey: duplicateKey, name: 'Motor Pré-Existente' });
      await enginesPage.fillContractRow('input', 0, { name: 'idade', type: 'NUMBER' });
      await enginesPage.fillContractRow('output', 0, { name: 'aprovado', type: 'BOOLEAN' });
      await enginesPage.submitCreate();
      await expect(page).toHaveURL(new RegExp(`/engines/${duplicateKey}$`));
    }

    await enginesPage.gotoNew();
    const typedName = 'Tentativa Motor Conflitante';
    const typedDesc = 'Texto preenchido que deve ser preservado após 409';

    await enginesPage.fillMetadata({
      engineKey: duplicateKey,
      name: typedName,
      description: typedDesc,
    });
    await enginesPage.fillContractRow('input', 0, {
      name: 'cpfSolicitante',
      type: 'STRING',
      required: true,
    });
    await enginesPage.fillContractRow('output', 0, {
      name: 'apto',
      type: 'BOOLEAN',
    });

    await enginesPage.submitCreate();

    const alert = enginesPage.alert();
    await expect(alert).toBeVisible();
    await expect(alert).toContainText('RN-001');
    await expect(alert).toContainText(duplicateKey);

    await expect(page).toHaveURL(/\/engines\/new$/);
    await expect(enginesPage.engineKeyInput()).toHaveValue(duplicateKey);
    await expect(enginesPage.nameInput()).toHaveValue(typedName);
    await expect(enginesPage.descriptionInput()).toHaveValue(typedDesc);
    await expect(enginesPage.inputSection().locator('.field-row').first().getByLabel('Nome do campo *')).toHaveValue(
      'cpfSolicitante'
    );
    await expect(enginesPage.outputSection().locator('.field-row').first().getByLabel('Nome do campo *')).toHaveValue(
      'apto'
    );
  });
});
