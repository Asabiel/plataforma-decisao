import { expect, test } from '@playwright/test';
import { EnginesPage } from './pages/engines.page';
import { RulesEditorPage } from './pages/rules-editor.page';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Tabela de Decisão em Rascunho — Fluxos E2E (US-002)', () => {
  test('CT-01 -> CT-02 -> CT-11 -> CT-12: deve criar rascunho a partir do estado vazio, filtrar operadores, reordenar e persistir v0 e v1 após reload', async ({
    page,
  }) => {
    await installEnginesApiMock(page);
    const enginesPage = new EnginesPage(page);
    const rulesPage = new RulesEditorPage(page);

    const engineKey = `regras-credito-${Date.now()}`;

    await enginesPage.gotoNew();
    await enginesPage.fillMetadata({
      engineKey,
      name: 'Elegibilidade com Tabela E2E',
      description: 'Motor para validação E2E da US-002',
    });

    await enginesPage.fillContractRow('input', 0, {
      name: 'idade',
      type: 'NUMBER',
      required: true,
    });
    const boolIdx = await enginesPage.addContractRow('input');
    await enginesPage.fillContractRow('input', boolIdx, {
      name: 'clienteVip',
      type: 'BOOLEAN',
      required: false,
    });

    await enginesPage.fillContractRow('output', 0, {
      name: 'aprovado',
      type: 'BOOLEAN',
    });
    const strOutIdx = await enginesPage.addContractRow('output');
    await enginesPage.fillContractRow('output', strOutIdx, {
      name: 'motivo',
      type: 'STRING',
    });

    await enginesPage.submitCreate();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}$`));

    // Abre a tela de Tabela de Decisão pelo detalhe do motor
    await page.getByRole('link', { name: 'Tabela de decisão (Rascunho)' }).click();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/rules$`));

    // CT-11: estado vazio para motor sem rascunho (404 DRAFT_NOT_FOUND)
    await expect(rulesPage.emptyHeading()).toBeVisible();
    await rulesPage.startNewTable();

    // CT-11: filtrar operadores para campo BOOLEAN (clienteVip -> apenas EQUALS e NOT_EQUALS)
    await rulesPage.conditionFieldSelect(0, 0).selectOption('clienteVip');
    const boolOperators = await rulesPage
      .conditionOperatorSelect(0, 0)
      .locator('option')
      .allInnerTexts();
    expect(boolOperators).toEqual(['EQUALS', 'NOT_EQUALS']);

    // Configura regra 1 condicional (regra-vip: idade >= 21)
    await rulesPage.ruleIdInput(0).fill('regra-vip');
    await rulesPage.rulePriorityInput(0).fill('150');
    await rulesPage.ruleDescriptionInput(0).fill('Cliente maior de 21 anos');
    await rulesPage.conditionFieldSelect(0, 0).selectOption('idade');
    await rulesPage.conditionOperatorSelect(0, 0).selectOption('GREATER_OR_EQUAL');
    await rulesPage.conditionValueControl(0, 0).fill('21');
    await rulesPage.ruleOutputControl(0, 'aprovado').selectOption('true');
    await rulesPage.ruleOutputControl(0, 'motivo').fill('APROVADO_VIP');

    // Configura regra 2 fallback (regra-padrao: sem condições)
    await rulesPage.addRule();
    await rulesPage.ruleIdInput(1).fill('regra-padrao');
    await rulesPage.rulePriorityInput(1).fill('10');
    await rulesPage.ruleDescriptionInput(1).fill('Regra fallback');
    await rulesPage.removeCondition(1, 0);
    await rulesPage.ruleOutputControl(1, 'aprovado').selectOption('false');
    await rulesPage.ruleOutputControl(1, 'motivo').fill('NAO_ELEGIVEL');

    // Configura saída padrão da tabela
    await rulesPage.defaultOutputControl('aprovado').selectOption('false');
    await rulesPage.defaultOutputControl('motivo').fill('SEM_REGRA_APLICAVEL');

    // CT-12: reordenação acessível movendo regra 2 para cima
    await rulesPage.moveRuleUp(2);
    await expect(rulesPage.ruleIdInput(0)).toHaveValue('regra-padrao');
    await expect(rulesPage.ruleIdInput(1)).toHaveValue('regra-vip');

    // CT-01: salva primeiro rascunho (v0) e valida após page.reload()
    await rulesPage.save();
    await expect(rulesPage.statusBanner()).toContainText('v0');

    await page.reload();
    await expect(page.getByText('Versão do rascunho: v0')).toBeVisible();
    await expect(rulesPage.hitPolicySelect()).toHaveValue('PRIORITY');
    await expect(rulesPage.ruleIdInput(0)).toHaveValue('regra-padrao');
    await expect(rulesPage.ruleIdInput(1)).toHaveValue('regra-vip');
    await expect(rulesPage.conditionFieldSelect(1, 0)).toHaveValue('idade');
    await expect(rulesPage.conditionOperatorSelect(1, 0)).toHaveValue('GREATER_OR_EQUAL');
    await expect(rulesPage.conditionValueControl(1, 0)).toHaveValue('21');
    await expect(rulesPage.ruleOutputControl(1, 'motivo')).toHaveValue('APROVADO_VIP');
    await expect(rulesPage.defaultOutputControl('motivo')).toHaveValue('SEM_REGRA_APLICAVEL');

    // CT-02: altera Hit Policy para FIRST, reordena regra-vip para cima e salva v1
    await rulesPage.selectHitPolicy('FIRST');
    await rulesPage.moveRuleUp(2);
    await expect(rulesPage.ruleIdInput(0)).toHaveValue('regra-vip');
    await expect(rulesPage.rulePriorityInput(0)).toHaveValue('150');
    await rulesPage.rulePriorityInput(0).fill('200');
    await expect(rulesPage.rulePriorityInput(0)).toHaveValue('200');
    await rulesPage.save();
    await expect(rulesPage.statusBanner()).toContainText('v1');

    await page.reload();
    await expect(page.getByText('Versão do rascunho: v1')).toBeVisible();
    await expect(rulesPage.hitPolicySelect()).toHaveValue('FIRST');
    await expect(rulesPage.ruleIdInput(0)).toHaveValue('regra-vip');
    await expect(rulesPage.rulePriorityInput(0)).toHaveValue('200');
    await expect(rulesPage.ruleIdInput(1)).toHaveValue('regra-padrao');
  });

  test('CT-12: deve exibir ProblemDetail 422 INVALID_RULE_DEFINITION e preservar regras editadas na tela', async ({
    page,
  }) => {
    await installEnginesApiMock(page);
    const enginesPage = new EnginesPage(page);
    const rulesPage = new RulesEditorPage(page);

    const engineKey = `regras-erro-${Date.now()}`;

    await enginesPage.gotoNew();
    await enginesPage.fillMetadata({
      engineKey,
      name: 'Motor Preservação Erro Regras',
    });
    await enginesPage.fillContractRow('input', 0, {
      name: 'idade',
      type: 'NUMBER',
      required: true,
    });
    await enginesPage.fillContractRow('output', 0, {
      name: 'aprovado',
      type: 'BOOLEAN',
    });
    const motivoIdx = await enginesPage.addContractRow('output');
    await enginesPage.fillContractRow('output', motivoIdx, {
      name: 'motivo',
      type: 'STRING',
    });
    await enginesPage.submitCreate();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}$`));

    await rulesPage.goto(engineKey);
    await expect(rulesPage.emptyHeading()).toBeVisible();
    await rulesPage.startNewTable();

    // Força 422 INVALID_RULE_DEFINITION usando mesmo ID nas duas regras
    await rulesPage.ruleIdInput(0).fill('regra-duplicada');
    await rulesPage.conditionOperatorSelect(0, 0).selectOption('GREATER_OR_EQUAL');
    await rulesPage.conditionValueControl(0, 0).fill('25');
    await rulesPage.ruleOutputControl(0, 'aprovado').selectOption('true');
    await rulesPage.ruleOutputControl(0, 'motivo').fill('REGRA_UM');

    await rulesPage.addRule();
    await rulesPage.ruleIdInput(1).fill('regra-duplicada');
    await rulesPage.conditionOperatorSelect(1, 0).selectOption('LESS_THAN');
    await rulesPage.conditionValueControl(1, 0).fill('25');
    await rulesPage.ruleOutputControl(1, 'aprovado').selectOption('false');
    await rulesPage.ruleOutputControl(1, 'motivo').fill('REGRA_DOIS');

    await rulesPage.save();

    const alert = rulesPage.alert();
    await expect(alert).toBeVisible();
    await expect(alert).toContainText('INVALID_RULE_DEFINITION');

    // Estado da tela permanece preservado
    await expect(rulesPage.ruleIdInput(0)).toHaveValue('regra-duplicada');
    await expect(rulesPage.conditionValueControl(0, 0)).toHaveValue('25');
    await expect(rulesPage.ruleOutputControl(0, 'motivo')).toHaveValue('REGRA_UM');
    await expect(rulesPage.ruleIdInput(1)).toHaveValue('regra-duplicada');
    await expect(rulesPage.conditionValueControl(1, 0)).toHaveValue('25');
    await expect(rulesPage.ruleOutputControl(1, 'motivo')).toHaveValue('REGRA_DOIS');
  });
});
