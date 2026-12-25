import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PromotionBundleManifest, PromotionsApiService } from './promotions-api.service';

describe('PromotionsApiService', () => {
  let api: PromotionsApiService;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(PromotionsApiService);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  it('calls export, import and history endpoints', () => {
    api.exportBundle('NATIVE', 'credito', 1).subscribe();
    ctrl.expectOne('/api/v1/engines/credito/versions/1/export-bundle').flush({});

    api.exportBundle('APACHE_KIE_DMN', 'credito-dmn', 2).subscribe();
    ctrl.expectOne('/api/v1/kie-engines/credito-dmn/versions/2/export-bundle').flush({});

    api.importBundle({} as PromotionBundleManifest, 'AS_DRAFT', 'r', 'k-1').subscribe();
    const imp = ctrl.expectOne('/api/v1/promotions/import');
    expect(imp.request.headers.get('Idempotency-Key')).toBe('k-1');
    imp.flush({});

    api.importBundle({} as PromotionBundleManifest, 'PROMOTE', 'r').subscribe();
    const imp2 = ctrl.expectOne('/api/v1/promotions/import');
    expect(imp2.request.headers.has('Idempotency-Key')).toBe(false);
    imp2.flush({});

    api.listHistory('credito').subscribe();
    ctrl.expectOne('/api/v1/promotions/history?engineKey=credito').flush([]);

    api.listHistory().subscribe();
    ctrl.expectOne('/api/v1/promotions/history').flush([]);
  });
});
