import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { ConnectorsApiService } from './connectors-api.service';

describe('ConnectorsApiService', () => {
  let service: ConnectorsApiService;
  let http: HttpTestingController;

  const payload = {
    connectorKey: 'bureau-score',
    name: 'Bureau',
    baseUrl: 'https://api.vendor.com',
    pathTemplate: '/v1/score',
    httpMethod: 'POST' as const,
    authType: 'NONE' as const,
    secretEnvVarName: null,
    timeoutMs: 500,
    cacheTtlSeconds: 60,
    fallbackPolicy: 'FAIL_OPEN_DEFAULT' as const,
    defaultValues: {},
    requestMapping: {},
    responseMapping: {},
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [ConnectorsApiService, provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ConnectorsApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('calls connectors CRUD and test endpoints with expected params', () => {
    service.list().subscribe();
    const r1 = http.expectOne('/api/v1/connectors?page=0&size=50');
    expect(r1.request.method).toBe('GET');
    r1.flush({ items: [] });

    service.list('  bur  ').subscribe();
    const r2 = http.expectOne('/api/v1/connectors?page=0&size=50&search=bur');
    expect(r2.request.method).toBe('GET');
    r2.flush({ items: [] });

    service.create(payload).subscribe();
    const r3 = http.expectOne('/api/v1/connectors');
    expect(r3.request.method).toBe('POST');
    expect(r3.request.body).toEqual(payload);
    r3.flush({});

    service.update('bureau/1', payload).subscribe();
    const r4 = http.expectOne('/api/v1/connectors/bureau%2F1');
    expect(r4.request.method).toBe('PUT');
    r4.flush({});

    service.remove('bureau/1').subscribe();
    const r5 = http.expectOne('/api/v1/connectors/bureau%2F1');
    expect(r5.request.method).toBe('DELETE');
    r5.flush(null);

    service.test('bureau/1', { cpf: '123' }).subscribe();
    const r6 = http.expectOne('/api/v1/connectors/bureau%2F1/test');
    expect(r6.request.method).toBe('POST');
    expect(r6.request.body).toEqual({ sampleInput: { cpf: '123' } });
    r6.flush({ status: 'OK' });

    service.getEngineBindings('NATIVE', 'credito').subscribe();
    http.expectOne('/api/v1/engines/credito/connectors').flush([]);
    service.saveEngineBindings('APACHE_KIE_DMN', 'credito-dmn', []).subscribe();
    const r7 = http.expectOne('/api/v1/kie-engines/credito-dmn/connectors');
    expect(r7.request.method).toBe('PUT');
    r7.flush([]);
  });
});
