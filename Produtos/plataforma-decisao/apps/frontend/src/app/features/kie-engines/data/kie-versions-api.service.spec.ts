import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieVersionsApiService } from './kie-versions-api.service';

describe('KieVersionsApiService', () => {
  let service: KieVersionsApiService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(KieVersionsApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve listar versões DMN paginadas e consultar snapshot específico ou latest', () => {
    service.listVersions('credito dmn', 1, 10).subscribe();
    const listReq = controller.expectOne('/api/v1/kie-engines/credito%20dmn/versions?page=1&size=10');
    expect(listReq.request.method).toBe('GET');
    listReq.flush({ items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });

    service.listVersions('credito-dmn').subscribe();
    const defaultListReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20');
    expect(defaultListReq.request.method).toBe('GET');
    defaultListReq.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });

    service.getVersion('credito-dmn', 2).subscribe();
    const verReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/versions/2');
    expect(verReq.request.method).toBe('GET');
    verReq.flush({});

    service.getLatestVersion('credito-dmn').subscribe();
    const latestReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/versions/latest');
    expect(latestReq.request.method).toBe('GET');
    latestReq.flush({});
  });

  it('deve enviar POST /publish com Idempotency-Key válida e omitir quando vazia ou indefinida', () => {
    service.publish('credito-dmn', { expectedDraftVersion: 2, releaseNotes: 'v1' }, '  idem-123  ').subscribe();
    const withKey = controller.expectOne('/api/v1/kie-engines/credito-dmn/publish');
    expect(withKey.request.method).toBe('POST');
    expect(withKey.request.headers.get('Idempotency-Key')).toBe('idem-123');
    expect(withKey.request.body).toEqual({ expectedDraftVersion: 2, releaseNotes: 'v1' });
    withKey.flush({});

    service.publish('credito-dmn', { expectedDraftVersion: 0, releaseNotes: null }, '   ').subscribe();
    const blankKey = controller.expectOne('/api/v1/kie-engines/credito-dmn/publish');
    expect(blankKey.request.headers.has('Idempotency-Key')).toBe(false);
    blankKey.flush({});

    service.publish('credito-dmn', { expectedDraftVersion: 0, releaseNotes: null }).subscribe();
    const undefinedKey = controller.expectOne('/api/v1/kie-engines/credito-dmn/publish');
    expect(undefinedKey.request.headers.has('Idempotency-Key')).toBe(false);
    undefinedKey.flush({});
  });
});
