import { Locator, Page, expect } from '@playwright/test';

export class VersionsPage {
  constructor(private readonly page: Page) {}

  async goto(engineKey: string): Promise<void> {
    await this.page.goto(`/engines/${encodeURIComponent(engineKey)}/versions`);
    await expect(this.page.getByRole('heading', { name: /Versões publicadas/i })).toBeVisible();
  }

  publishButton(): Locator {
    return this.page.getByRole('button', { name: /^Publicar( v1)?$/i });
  }

  dialog(): Locator {
    return this.page.locator('app-publish-version-dialog [role="dialog"]');
  }

  releaseNotesInput(): Locator {
    return this.page.locator('#publish-release-notes');
  }

  confirmPublishButton(): Locator {
    return this.dialog().getByRole('button', { name: 'Confirmar publicação' });
  }

  cancelDialogButton(): Locator {
    return this.dialog().getByRole('button', { name: 'Cancelar' });
  }

  dialogAlert(): Locator {
    return this.dialog().locator('app-problem-detail-alert [role="alert"]');
  }

  successBanner(): Locator {
    return this.page.locator('.success-banner[role="status"]');
  }

  versionRow(versionNumber: number): Locator {
    return this.page.locator(`tbody tr[data-version="${versionNumber}"]`);
  }

  drawer(): Locator {
    return this.page.locator('app-version-snapshot-drawer aside[role="dialog"]');
  }

  async openPublishDialog(): Promise<void> {
    await this.publishButton().first().click();
    await expect(this.dialog()).toBeVisible();
  }

  async publishWithNotes(notes: string): Promise<void> {
    await this.openPublishDialog();
    if (notes.length > 0) {
      await this.releaseNotesInput().fill(notes);
    }
    await this.confirmPublishButton().click();
  }

  async inspectSnapshot(versionNumber: number): Promise<void> {
    await this.versionRow(versionNumber)
      .getByRole('button', { name: 'Visualizar snapshot' })
      .click();
    await expect(this.drawer()).toBeVisible();
  }
}
