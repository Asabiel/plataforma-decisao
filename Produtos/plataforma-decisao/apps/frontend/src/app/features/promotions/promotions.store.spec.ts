import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { PromotionBundleManifest, PromotionsApiService } from './promotions-api.service';
import { PromotionsStore } from './promotions.store';

describe('PromotionsStore', () => {
  let api: Record<string, ReturnType<typeof vi.fn>>;
  let store: PromotionsStore;

  beforeEach(() => {
    api = {
      listHistory: vi.fn().mockReturnValue(of([{ bundleId: 'b1' }])),
      exportBundle: vi.fn().mockReturnValue(of({ bundleId: 'b1', signatureAlgorithm: 'HMAC_SHA256' })),
      importBundle: vi.fn().mockReturnValue(of({ bundleId: 'b1', status: 'APPLIED_AS_DRAFT' })),
    };
    TestBed.configureTestingModule({ providers: [{ provide: PromotionsApiService, useValue: api }] });
    store = TestBed.inject(PromotionsStore);
  });

  it('loads history, exports, imports and handles errors', async () => {
    const err = new HttpErrorResponse({ status: 422, error: { detail: 'SIGNATURE_INVALID' } });

    api['listHistory'].mockReturnValueOnce(throwError(() => err));
    await store.loadHistory();
    expect(store.error()?.detail).toBe('SIGNATURE_INVALID');
    expect(store.loading()).toBe(false);

    await store.loadHistory();
    expect(store.history()).toEqual([{ bundleId: 'b1' }]);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['exportBundle'].mockReturnValueOnce(throwError(() => err));
    expect(await store.exportBundle('NATIVE', 'c', 1)).toBeNull();
    expect(store.error()?.detail).toBe('SIGNATURE_INVALID');
    expect(store.loading()).toBe(false);

    const exported = await store.exportBundle('NATIVE', 'c', 1);
    expect(exported).toEqual({ bundleId: 'b1', signatureAlgorithm: 'HMAC_SHA256' });
    expect(store.exportedBundle()).toEqual(exported);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['importBundle'].mockReturnValueOnce(throwError(() => err));
    expect(await store.importBundle({} as PromotionBundleManifest, 'AS_DRAFT', 'r')).toBeNull();
    expect(store.error()?.detail).toBe('SIGNATURE_INVALID');
    expect(store.loading()).toBe(false);

    const imported = { bundleId: 'b2', status: 'APPLIED_AS_DRAFT' };
    api['importBundle'].mockReturnValueOnce(of(imported));
    expect(await store.importBundle({} as PromotionBundleManifest, 'AS_DRAFT', 'r', 'i1')).toEqual(imported);
    expect(store.history()).toEqual([imported, { bundleId: 'b1' }]);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);
  });
});
