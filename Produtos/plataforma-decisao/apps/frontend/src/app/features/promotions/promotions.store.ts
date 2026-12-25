import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../core/models/problem-detail.model';
import { PromotionBundleManifest, PromotionRecord, PromotionsApiService } from './promotions-api.service';

@Injectable({ providedIn: 'root' })
export class PromotionsStore {
  private readonly api = inject(PromotionsApiService);

  readonly history = signal<PromotionRecord[]>([]);
  readonly exportedBundle = signal<PromotionBundleManifest | null>(null);
  readonly loading = signal(false);
  readonly error = signal<ProblemDetail | null>(null);

  async loadHistory(engineKey = ''): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      this.history.set(await firstValueFrom(this.api.listHistory(engineKey)));
    } catch (err) {
      this.error.set(normalizeHttpError(err));
    } finally {
      this.loading.set(false);
    }
  }

  async exportBundle(engineType: 'NATIVE' | 'APACHE_KIE_DMN', engineKey: string, version: number): Promise<PromotionBundleManifest | null> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const bundle = await firstValueFrom(this.api.exportBundle(engineType, engineKey, version));
      this.exportedBundle.set(bundle);
      return bundle;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return null;
    } finally {
      this.loading.set(false);
    }
  }

  async importBundle(bundle: PromotionBundleManifest, mode: 'AS_DRAFT' | 'PROMOTE', reason: string, idempotencyKey?: string): Promise<PromotionRecord | null> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const rec = await firstValueFrom(this.api.importBundle(bundle, mode, reason, idempotencyKey));
      this.history.update((list) => [rec, ...list]);
      return rec;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return null;
    } finally {
      this.loading.set(false);
    }
  }
}
