import { Locator, Page, expect } from '@playwright/test';

export class RulesEditorPage {
  constructor(private readonly page: Page) {}

  async goto(engineKey: string): Promise<void> {
    await this.page.goto(`/engines/${encodeURIComponent(engineKey)}/rules`);
    await expect(
      this.page.getByRole('heading', { name: 'Tabela de Decisão (Rascunho)' })
    ).toBeVisible();
  }

  emptyHeading(): Locator {
    return this.page.getByRole('heading', { name: 'Nenhum rascunho criado' });
  }

  async startNewTable(): Promise<void> {
    await this.page.getByRole('button', { name: 'Criar tabela de decisão' }).click();
    await expect(this.hitPolicySelect()).toBeVisible();
  }

  hitPolicySelect(): Locator {
    return this.page.locator('#hit-policy-select');
  }

  async selectHitPolicy(policy: 'FIRST' | 'PRIORITY'): Promise<void> {
    await this.hitPolicySelect().selectOption(policy);
  }

  async addRule(): Promise<void> {
    await this.page.getByRole('button', { name: '+ Adicionar regra' }).click();
  }

  async addCondition(ruleIndex: number): Promise<void> {
    await this.page
      .getByRole('region', { name: `Condições da regra ${ruleIndex + 1}` })
      .getByRole('button', { name: '+ Adicionar condição' })
      .click();
  }

  async removeCondition(ruleIndex: number, condIndex: number): Promise<void> {
    await this.page
      .getByRole('button', {
        name: `Remover condição ${condIndex + 1} da regra ${ruleIndex + 1}`,
      })
      .click();
  }

  ruleIdInput(ruleIndex: number): Locator {
    return this.page.locator(`#rule-${ruleIndex}-id`);
  }

  rulePriorityInput(ruleIndex: number): Locator {
    return this.page.locator(`#rule-${ruleIndex}-priority`);
  }

  ruleDescriptionInput(ruleIndex: number): Locator {
    return this.page.locator(`#rule-${ruleIndex}-desc`);
  }

  ruleEnabledCheckbox(ruleIndex: number): Locator {
    return this.page.locator(`#rule-${ruleIndex}-enabled`);
  }

  conditionFieldSelect(ruleIndex: number, condIndex: number): Locator {
    return this.page.locator(`#rule-${ruleIndex}-cond-${condIndex}-field`);
  }

  conditionOperatorSelect(ruleIndex: number, condIndex: number): Locator {
    return this.page.locator(`#rule-${ruleIndex}-cond-${condIndex}-op`);
  }

  conditionValueControl(ruleIndex: number, condIndex: number): Locator {
    return this.page.locator(`#rule-${ruleIndex}-cond-${condIndex}-val`);
  }

  ruleOutputControl(ruleIndex: number, fieldName: string): Locator {
    return this.page.locator(`#rule-${ruleIndex}-out-${fieldName}`);
  }

  defaultOutputControl(fieldName: string): Locator {
    return this.page.locator(`#default-out-${fieldName}`);
  }

  moveRuleUpButton(ruleNumberOneBased: number): Locator {
    return this.page.getByRole('button', { name: `Mover regra ${ruleNumberOneBased} para cima` });
  }

  moveRuleDownButton(ruleNumberOneBased: number): Locator {
    return this.page.getByRole('button', { name: `Mover regra ${ruleNumberOneBased} para baixo` });
  }

  async moveRuleUp(ruleNumberOneBased: number): Promise<void> {
    await this.moveRuleUpButton(ruleNumberOneBased).click();
  }

  async save(): Promise<void> {
    await this.page.getByRole('button', { name: 'Salvar rascunho' }).click();
  }

  statusBanner(): Locator {
    return this.page.getByRole('status');
  }

  alert(): Locator {
    return this.page.locator('app-problem-detail-alert').getByRole('alert');
  }
}
