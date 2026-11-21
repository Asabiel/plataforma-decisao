import { expect, test } from '@playwright/test';
import { EnginesPage } from './pages/engines.page';
import { RulesEditorPage } from './pages/rules-editor.page';
import { SandboxPage } from './pages/sandbox.page';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Sandbox de Simulação — Fluxos E2E (US-003)', () => {
  test('CT-01 -> CT-02 -> CT-09: deve simular com formulário dinâmico, sincronizar com aba JSON, validar trace e fallback mantendo modo read-only', async ({
    page,
  }) => {
    await installEnginesApiMock(page);
    const enginesPage = new EnginesPage(page);
    const rulesPage = new RulesEditorPage(page);
    const sandboxPage = new SandboxPage(page);

    const engineKey = `sandbox-credito-${Date.now()}`;

    await enginesPage.gotoNew();
    await enginesPage.fillMetadata({
      engineKey,
      name: 'Elegibilidade Sandbox E2E',
    });
    await enginesPage.fillContractRow('input', 0, {
      name: 'idade',
      type: 'NUMBER',
      required: true,
    });
    const rendaIdx = await enginesPage.addContractRow('input');
    await enginesPage.fillContractRow('input', rendaIdx, {
      name: 'rendaMensal',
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

    // Cria rascunho de regras para o motor
    await page.getByRole('link', { name: 'Tabela de decisão (Rascunho)' }).click();
    await rulesPage.startNewTable();

    await rulesPage.ruleIdInput(0).fill('regra-vip');
    await rulesPage.rulePriorityInput(0).fill('100');
    await rulesPage.conditionFieldSelect(0, 0).selectOption('idade');
    await rulesPage.conditionOperatorSelect(0, 0).selectOption('GREATER_OR_EQUAL');
    await rulesPage.conditionValueControl(0, 0).fill('21');
    await rulesPage.addCondition(0);
    await rulesPage.conditionFieldSelect(0, 1).selectOption('rendaMensal');
    await rulesPage.conditionOperatorSelect(0, 1).selectOption('EQUALS');
    await rulesPage.conditionValueControl(0, 1).fill('3000.5');
    await rulesPage.ruleOutputControl(0, 'aprovado').selectOption('true');
    await rulesPage.ruleOutputControl(0, 'motivo').fill('APROVADO_VIP');

    await rulesPage.addRule();
    await rulesPage.ruleIdInput(1).fill('regra-padrao');
    await rulesPage.rulePriorityInput(1).fill('1');
    await rulesPage.removeCondition(1, 0);
    await rulesPage.ruleOutputControl(1, 'aprovado').selectOption('false');
    await rulesPage.ruleOutputControl(1, 'motivo').fill('FALLBACK');

    await rulesPage.save();
    await expect(rulesPage.statusBanner()).toContainText('v0');

    // Navega para o Sandbox pelo link no editor de regras
    await page.getByRole('link', { name: 'Simular no Sandbox' }).click();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/sandbox$`));
    await expect(sandboxPage.noticeBanner()).toContainText('somente leitura');

    // CT-02 / CT-09: preenche no formulário dinâmico e alterna para aba JSON sincronizada
    await sandboxPage.inputField('idade').fill('28');
    await sandboxPage.inputField('rendaMensal').fill('3000.50');
    await sandboxPage.switchToJsonTab();
    await expect(sandboxPage.jsonTextarea()).toHaveValue(/"rendaMensal": 3000\.5/);

    await sandboxPage.submitSimulate();

    await expect(sandboxPage.liveStatus()).toContainText('regra regra-vip aplicada');
    await expect(sandboxPage.resultPanel()).toContainText('Match encontrado');
    await expect(sandboxPage.resultPanel()).toContainText('regra-vip');
    await expect(sandboxPage.resultPanel()).toContainText('APROVADO_VIP');
    await expect(sandboxPage.resultPanel()).toContainText('MATCHED');

    // Volta para formulário e testa queda no fallback
    await sandboxPage.switchToFormTab();
    await sandboxPage.inputField('rendaMensal').fill('1500');
    await sandboxPage.submitSimulate();

    await expect(sandboxPage.liveStatus()).toContainText('fallback aplicado (regra-padrao)');
    await expect(sandboxPage.resultPanel()).toContainText('Fallback aplicado');
    await expect(sandboxPage.resultPanel()).toContainText('FALLBACK');
  });

  test('CT-05 / CT-08: deve retornar saída padrão (RN-009) quando nenhuma regra casar e exibir ProblemDetail 404 SNAPSHOT_NOT_FOUND', async ({
    page,
  }) => {
    await installEnginesApiMock(page);
    const enginesPage = new EnginesPage(page);
    const rulesPage = new RulesEditorPage(page);
    const sandboxPage = new SandboxPage(page);

    const engineKey = `sandbox-nomatch-${Date.now()}`;

    await enginesPage.gotoNew();
    await enginesPage.fillMetadata({ engineKey, name: 'Sandbox Sem Fallback' });
    await enginesPage.fillContractRow('input', 0, {
      name: 'idade',
      type: 'NUMBER',
      required: true,
    });
    await enginesPage.fillContractRow('output', 0, { name: 'aprovado', type: 'BOOLEAN' });
    const motivoIdx = await enginesPage.addContractRow('output');
    await enginesPage.fillContractRow('output', motivoIdx, { name: 'motivo', type: 'STRING' });
    await enginesPage.submitCreate();

    await rulesPage.goto(engineKey);
    await rulesPage.startNewTable();
    await rulesPage.conditionOperatorSelect(0, 0).selectOption('GREATER_OR_EQUAL');
    await rulesPage.conditionValueControl(0, 0).fill('60');
    await rulesPage.ruleOutputControl(0, 'aprovado').selectOption('true');
    await rulesPage.ruleOutputControl(0, 'motivo').fill('SENIOR');
    await rulesPage.defaultOutputControl('aprovado').selectOption('false');
    await rulesPage.defaultOutputControl('motivo').fill('SEM_REGRA_APLICAVEL');
    await rulesPage.save();
    await expect(rulesPage.statusBanner()).toContainText('v0');

    await sandboxPage.goto(engineKey);
    await sandboxPage.inputField('idade').fill('25');
    await sandboxPage.submitSimulate();

    await expect(sandboxPage.liveStatus()).toContainText('nenhuma regra casou');
    await expect(sandboxPage.resultPanel()).toContainText('Sem match');
    await expect(sandboxPage.resultPanel()).toContainText('SEM_REGRA_APLICAVEL');
    await expect(sandboxPage.resultPanel()).toContainText('NOT_MATCHED');

    // Alvo PUBLISHED sem versão publicada gera 404 SNAPSHOT_NOT_FOUND
    await sandboxPage.targetSelect().selectOption('PUBLISHED');
    await sandboxPage.submitSimulate();
    await expect(sandboxPage.problemAlert()).toBeVisible();
    await expect(sandboxPage.problemAlert()).toContainText('SNAPSHOT_NOT_FOUND');
  });
});
