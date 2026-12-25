import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TenantsApiService } from './tenants-api.service';

describe('TenantsApiService', () => {
  let api: TenantsApiService;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(TenantsApiService);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  it('calls list, create and patch status', () => {
    api.list().subscribe();
    ctrl.expectOne('/api/v1/tenants').flush([]);

    api.create({ tenantId: 't1', displayName: 'T1' }).subscribe();
    expect(ctrl.expectOne('/api/v1/tenants').request.method).toBe('POST');

    api.updateStatus('t1', false).subscribe();
    expect(ctrl.expectOne('/api/v1/tenants/t1').request.method).toBe('PATCH');
  });
});
