import { Locator, Page, expect } from '@playwright/test';

export class SandboxPage {
  constructor(private readonly page: Page) {}

  async goto(engineKey: string): Promise<void> {
    await this.page.goto(`/engines/${encodeURIComponent(engineKey)}/sandbox`);
    await expect(this.page.getByRole('heading', { name: 'Sandbox de Simulação' })).toBeVisible();
  }

  noticeBanner(): Locator {
    return this.page.getByRole('note');
  }

  targetSelect(): Locator {
    return this.page.locator('#sandbox-target-select');
  }

  versionInput(): Locator {
    return this.page.locator('#sandbox-version-input');
  }

  formTab(): Locator {
    return this.page.getByRole('tab', { name: 'Formulário Dinâmico' });
  }

  jsonTab(): Locator {
    return this.page.getByRole('tab', { name: 'Editor JSON' });
  }

  jsonTextarea(): Locator {
    return this.page.locator('#sandbox-json-textarea');
  }

  inputField(fieldName: string): Locator {
    return this.page.locator(`#sandbox-input-${fieldName}`);
  }

  async switchToJsonTab(): Promise<void> {
    await this.jsonTab().click();
    await expect(this.jsonTab()).toHaveAttribute('aria-selected', 'true');
  }

  async switchToFormTab(): Promise<void> {
    await this.formTab().click();
    await expect(this.formTab()).toHaveAttribute('aria-selected', 'true');
  }

  async submitSimulate(): Promise<void> {
    await this.page.getByRole('button', { name: 'Simular' }).click();
  }

  liveStatus(): Locator {
    return this.page.locator('[role="status"][aria-live="polite"]');
  }

  resultPanel(): Locator {
    return this.page.locator('app-simulation-result-panel');
  }

  problemAlert(): Locator {
    return this.page.locator('app-problem-detail-alert').getByRole('alert');
  }
}
