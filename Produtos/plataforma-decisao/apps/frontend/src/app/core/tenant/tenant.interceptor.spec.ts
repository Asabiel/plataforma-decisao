import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TenantContextService } from './tenant-context.service';
import { TENANT_HEADER, tenantInterceptor } from './tenant.interceptor';

describe('tenantInterceptor', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  let tenantCtx: TenantContextService;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([tenantInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
    tenantCtx = TestBed.inject(TenantContextService);
  });

  afterEach(() => ctrl.verify());

  it('attaches X-Tenant-Id to /api/v1 requests', () => {
    tenantCtx.setTenant('tenant-a');
    http.get('/api/v1/engines').subscribe();
    const req = ctrl.expectOne('/api/v1/engines');
    expect(req.request.headers.get(TENANT_HEADER)).toBe('tenant-a');
    req.flush([]);
  });

  it('does not override existing header or non-api calls', () => {
    http.get('/api/v1/engines', { headers: { [TENANT_HEADER]: 'explicit' } }).subscribe();
    const req1 = ctrl.expectOne('/api/v1/engines');
    expect(req1.request.headers.get(TENANT_HEADER)).toBe('explicit');
    req1.flush([]);

    http.get('/assets/info.json').subscribe();
    const req2 = ctrl.expectOne('/assets/info.json');
    expect(req2.request.headers.has(TENANT_HEADER)).toBe(false);
    req2.flush({});
  });
});
