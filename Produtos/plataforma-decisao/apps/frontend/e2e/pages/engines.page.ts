import { Locator, Page, expect } from '@playwright/test';

export interface ContractFieldFormInput {
  readonly name: string;
  readonly type: 'STRING' | 'NUMBER' | 'BOOLEAN' | 'LIST';
  readonly required?: boolean;
  readonly description?: string;
}

export class EnginesPage {
  constructor(private readonly page: Page) {}

  async gotoList(): Promise<void> {
    await this.page.goto('/engines');
    await expect(this.page.getByRole('heading', { name: 'Motores de Decisão' })).toBeVisible();
  }

  async gotoNew(): Promise<void> {
    await this.page.goto('/engines/new');
    await expect(this.page.getByRole('heading', { name: 'Cadastrar Motor de Decisão' })).toBeVisible();
  }

  async clickNewEngine(): Promise<void> {
    await this.page.getByRole('link', { name: 'Novo motor' }).click();
    await expect(this.page.getByRole('heading', { name: 'Cadastrar Motor de Decisão' })).toBeVisible();
  }

  engineKeyInput(): Locator {
    return this.page.getByLabel('engineKey *');
  }

  nameInput(): Locator {
    return this.page.getByLabel('Nome *');
  }

  descriptionInput(): Locator {
    return this.page.getByRole('region', { name: 'Identificação e metadados' }).getByLabel('Descrição');
  }

  inputSection(): Locator {
    return this.page.getByRole('group', { name: 'Campos de Entrada' });
  }

  outputSection(): Locator {
    return this.page.getByRole('group', { name: 'Campos de Saída' });
  }

  async fillMetadata(data: { engineKey?: string; name: string; description?: string }): Promise<void> {
    if (data.engineKey !== undefined) {
      await this.engineKeyInput().fill(data.engineKey);
    }
    await this.nameInput().fill(data.name);
    if (data.description !== undefined) {
      await this.descriptionInput().fill(data.description);
    }
  }

  async addContractRow(section: 'input' | 'output'): Promise<number> {
    const group = section === 'input' ? this.inputSection() : this.outputSection();
    const rows = group.locator('.field-row');
    const nextIndex = await rows.count();
    await group.getByRole('button', { name: '+ Adicionar campo' }).click();
    await expect(rows).toHaveCount(nextIndex + 1);
    return nextIndex;
  }

  async fillContractRow(
    section: 'input' | 'output',
    index: number,
    field: ContractFieldFormInput
  ): Promise<void> {
    const group = section === 'input' ? this.inputSection() : this.outputSection();
    const row = group.locator('.field-row').nth(index);
    await row.getByLabel('Nome do campo *').fill(field.name);
    await row.getByLabel('Tipo *').selectOption(field.type);

    if (section === 'input' && field.required !== undefined) {
      const checkbox = row.getByLabel('Obrigatório');
      if (field.required) {
        await checkbox.check();
      } else {
        await checkbox.uncheck();
      }
    }

    if (field.description !== undefined) {
      await row.getByLabel('Descrição').fill(field.description);
    }
  }

  async submitCreate(): Promise<void> {
    await this.page.getByRole('button', { name: 'Cadastrar motor' }).click();
  }

  async submitEdit(): Promise<void> {
    await this.page.getByRole('button', { name: 'Salvar alterações' }).click();
  }

  async openDetailsFromList(engineKey: string): Promise<void> {
    await this.page.getByRole('button', { name: `Visualizar motor ${engineKey}` }).click();
  }

  async openEditFromList(engineKey: string): Promise<void> {
    await this.page.getByRole('button', { name: `Editar motor ${engineKey}` }).click();
  }

  alert(): Locator {
    return this.page.getByRole('alert');
  }
}
