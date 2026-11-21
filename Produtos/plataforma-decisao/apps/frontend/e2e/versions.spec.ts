import { expect, test } from '@playwright/test';
import { EnginesPage } from './pages/engines.page';
import { RulesEditorPage } from './pages/rules-editor.page';
import { SandboxPage } from './pages/sandbox.page';
import { VersionsPage } from './pages/versions.page';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Publicação Imutável e Histórico de Versões — Fluxos E2E (US-004)', () => {
  test('CT-01 -> CT-02 -> CT-07: deve bloquear publicação vazia (RN-006), publicar v1 e v2, inspecionar snapshot read-only e simular PUBLISHED', async ({
    page,
  }) => {
    await installEnginesApiMock(page);
    const enginesPage = new EnginesPage(page);
    const rulesPage = new RulesEditorPage(page);
    const versionsPage = new VersionsPage(page);
    const sandboxPage = new SandboxPage(page);

    const engineKey = `versoes-credito-${Date.now()}`;

    await enginesPage.gotoNew();
    await enginesPage.fillMetadata({
      engineKey,
      name: 'Elegibilidade Versões E2E',
    });
    await enginesPage.fillContractRow('input', 0, {
      name: 'scoreCredito',
      type: 'NUMBER',
      required: true,
    });
    await enginesPage.fillContractRow('output', 0, {
      name: 'aprovado',
      type: 'BOOLEAN',
    });
    await enginesPage.submitCreate();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}$`));

    // Cria rascunho apenas com regra desabilitada (enabled=false) para validar bloqueio RN-006
    await page.getByRole('link', { name: 'Tabela de decisão (Rascunho)' }).click();
    await rulesPage.startNewTable();
    await rulesPage.ruleIdInput(0).fill('regra-score-750');
    await rulesPage.rulePriorityInput(0).fill('100');
    await rulesPage.conditionFieldSelect(0, 0).selectOption('scoreCredito');
    await rulesPage.conditionOperatorSelect(0, 0).selectOption('GREATER_OR_EQUAL');
    await rulesPage.conditionValueControl(0, 0).fill('750');
    await rulesPage.ruleOutputControl(0, 'aprovado').selectOption('true');
    await rulesPage.ruleEnabledCheckbox(0).uncheck();
    await rulesPage.save();
    await expect(rulesPage.statusBanner()).toContainText('v0');

    // Acessa Versões publicadas pela barra superior do editor
    await page.getByRole('link', { name: 'Versões publicadas' }).click();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/versions$`));
    await versionsPage.publishWithNotes('Tentativa inválida');
    await expect(versionsPage.dialogAlert()).toContainText('RN-006');
    await versionsPage.cancelDialogButton().click();
    await expect(versionsPage.dialog()).toBeHidden();

    // Volta ao editor e ativa a regra (scoreCredito >= 750)
    await page.getByRole('link', { name: 'Tabela de decisão', exact: true }).click();
    await rulesPage.ruleEnabledCheckbox(0).check();
    await rulesPage.save();
    await expect(rulesPage.statusBanner()).toContainText('v1');

    // Publica v1
    await page.getByRole('link', { name: 'Versões publicadas', exact: true }).click();
    await versionsPage.publishWithNotes('Versão inicial PF');
    await expect(versionsPage.dialog()).toBeHidden();
    await expect(versionsPage.successBanner()).toContainText('v1');
    await expect(versionsPage.versionRow(1)).toContainText('Versão ativa');
    await expect(versionsPage.versionRow(1)).toContainText('Versão inicial PF');

    // Atualiza corte no rascunho para 820 e publica v2 sem apagar histórico v1
    await page.getByRole('link', { name: 'Tabela de decisão', exact: true }).click();
    await rulesPage.conditionValueControl(0, 0).fill('820');
    await rulesPage.save();
    await expect(rulesPage.statusBanner()).toContainText('v2');

    await page.getByRole('link', { name: 'Versões publicadas', exact: true }).click();
    await versionsPage.publishWithNotes('Corte ajustado para 820');
    await expect(versionsPage.successBanner()).toContainText('v2');
    await expect(versionsPage.versionRow(2)).toContainText('Versão ativa');
    await expect(versionsPage.versionRow(1)).not.toContainText('Versão ativa');

    // Inspeciona snapshot read-only da v1 (preserva scoreCredito >= 750)
    await versionsPage.inspectSnapshot(1);
    await expect(versionsPage.drawer()).toContainText('Versão v1');
    await expect(versionsPage.drawer()).toContainText('750');
    await expect(versionsPage.drawer()).toContainText('Versão inicial PF');

    // Simula a versão v1 diretamente no Sandbox
    await versionsPage.drawer().getByRole('link', { name: 'Simular esta versão no Sandbox' }).click();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/sandbox\\?target=PUBLISHED&version=1$`));
    await expect(sandboxPage.targetSelect()).toHaveValue('PUBLISHED');
    await expect(sandboxPage.versionInput()).toHaveValue('1');

    await sandboxPage.inputField('scoreCredito').fill('780');
    await sandboxPage.submitSimulate();
    await expect(sandboxPage.resultPanel()).toContainText('Match encontrado');
    await expect(sandboxPage.resultPanel()).toContainText('regra-score-750');
  });

  test('CT-07: deve navegar a partir do detalhe do motor, fechar modal/gaveta via Esc e persistir histórico após reload', async ({
    page,
  }) => {
    await installEnginesApiMock(page);
    const enginesPage = new EnginesPage(page);
    const rulesPage = new RulesEditorPage(page);
    const versionsPage = new VersionsPage(page);

    const engineKey = `versoes-esc-${Date.now()}`;

    await enginesPage.gotoNew();
    await enginesPage.fillMetadata({
      engineKey,
      name: 'Motor Esc Reload E2E',
    });
    await enginesPage.fillContractRow('input', 0, {
      name: 'renda',
      type: 'NUMBER',
      required: true,
    });
    await enginesPage.fillContractRow('output', 0, {
      name: 'aprovado',
      type: 'BOOLEAN',
    });
    await enginesPage.submitCreate();

    await page.getByRole('link', { name: 'Tabela de decisão (Rascunho)' }).click();
    await rulesPage.startNewTable();
    await rulesPage.ruleIdInput(0).fill('regra-renda');
    await rulesPage.rulePriorityInput(0).fill('50');
    await rulesPage.conditionFieldSelect(0, 0).selectOption('renda');
    await rulesPage.conditionOperatorSelect(0, 0).selectOption('GREATER_THAN');
    await rulesPage.conditionValueControl(0, 0).fill('2000');
    await rulesPage.ruleOutputControl(0, 'aprovado').selectOption('true');
    await rulesPage.save();
    await expect(rulesPage.statusBanner()).toContainText('v0');

    // Volta para detalhe do motor e navega para Versões publicadas
    await page.getByRole('link', { name: '← Voltar para detalhes' }).click();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}$`));
    await page.getByRole('link', { name: 'Versões publicadas', exact: true }).click();
    await expect(page).toHaveURL(new RegExp(`/engines/${engineKey}/versions$`));

    // Testa abertura e fechamento do diálogo modal por tecla Esc
    await versionsPage.openPublishDialog();
    await page.keyboard.press('Escape');
    await expect(versionsPage.dialog()).toBeHidden();

    await versionsPage.publishWithNotes('Primeira versão auditada');
    await expect(versionsPage.versionRow(1)).toContainText('Versão ativa');

    await page.reload();
    await expect(versionsPage.versionRow(1)).toContainText('Versão ativa');
    await expect(versionsPage.versionRow(1)).toContainText('Primeira versão auditada');

    // Testa fechamento da gaveta read-only por tecla Esc
    await versionsPage.inspectSnapshot(1);
    await page.keyboard.press('Escape');
    await expect(versionsPage.drawer()).toBeHidden();
  });
});
