import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { VersionsApiService } from './versions-api.service';

describe('VersionsApiService', () => {
  let service: VersionsApiService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(VersionsApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve listar versões paginadas e consultar snapshots por número ou latest', () => {
    service.listVersions('motor teste', 1, 10).subscribe();
    const listReq = controller.expectOne(
      (req) =>
        req.url === '/api/v1/engines/motor%20teste/versions' &&
        req.params.get('page') === '1' &&
        req.params.get('size') === '10'
    );
    expect(listReq.request.method).toBe('GET');
    listReq.flush({ items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });

    service.listVersions('credito-pf').subscribe();
    const defaultReq = controller.expectOne(
      (req) =>
        req.url === '/api/v1/engines/credito-pf/versions' &&
        req.params.get('page') === '0' &&
        req.params.get('size') === '20'
    );
    defaultReq.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });

    service.getVersion('credito-pf', 3).subscribe();
    const getReq = controller.expectOne('/api/v1/engines/credito-pf/versions/3');
    expect(getReq.request.method).toBe('GET');
    getReq.flush({});

    service.getLatestVersion('credito-pf').subscribe();
    const latestReq = controller.expectOne('/api/v1/engines/credito-pf/versions/latest');
    expect(latestReq.request.method).toBe('GET');
    latestReq.flush({});
  });

  it('deve enviar POST /publish com Idempotency-Key quando informada e sem header quando ausente', () => {
    service
      .publish('credito pf', { expectedDraftVersion: 2, releaseNotes: 'v1' }, '  req-123  ')
      .subscribe();
    const reqWithKey = controller.expectOne('/api/v1/engines/credito%20pf/publish');
    expect(reqWithKey.request.method).toBe('POST');
    expect(reqWithKey.request.headers.get('Idempotency-Key')).toBe('req-123');
    expect(reqWithKey.request.body).toEqual({ expectedDraftVersion: 2, releaseNotes: 'v1' });
    reqWithKey.flush({ versionNumber: 1 });

    service.publish('credito-pf', { expectedDraftVersion: 0, releaseNotes: null }, '   ').subscribe();
    const reqWithoutKey = controller.expectOne('/api/v1/engines/credito-pf/publish');
    expect(reqWithoutKey.request.headers.has('Idempotency-Key')).toBe(false);
    reqWithoutKey.flush({ versionNumber: 1 });
  });
});
