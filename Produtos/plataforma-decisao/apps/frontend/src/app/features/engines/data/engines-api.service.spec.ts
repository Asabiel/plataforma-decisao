import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CreateEngineRequest, EngineResponse, PagedResponse, EngineSummaryResponse } from '../models/engine.model';
import { EnginesApiService } from './engines-api.service';

describe('EnginesApiService', () => {
  let service: EnginesApiService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(EnginesApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve enviar parâmetros de paginação, ordenação e busca em list()', () => {
    const mockPage: PagedResponse<EngineSummaryResponse> = {
      items: [],
      page: 1,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    };

    let result: PagedResponse<EngineSummaryResponse> | undefined;
    service.list({ page: 1, size: 10, sort: 'name,asc', search: '  credito ' }).subscribe((res) => {
      result = res;
    });

    const req = controller.expectOne(
      (r) =>
        r.url === '/api/v1/engines' &&
        r.params.get('page') === '1' &&
        r.params.get('size') === '10' &&
        r.params.get('sort') === 'name,asc' &&
        r.params.get('search') === 'credito'
    );
    expect(req.request.method).toBe('GET');
    req.flush(mockPage);
    expect(result).toEqual(mockPage);
  });

  it('deve usar parâmetros padrão e omitir search quando ausente ou apenas espaços', () => {
    service.list().subscribe();
    const defaultReq = controller.expectOne(
      (r) =>
        r.url === '/api/v1/engines' &&
        r.params.get('page') === '0' &&
        r.params.get('size') === '20' &&
        r.params.get('sort') === 'createdAt,desc' &&
        !r.params.has('search')
    );
    expect(defaultReq.request.method).toBe('GET');
    defaultReq.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });

    service.list({ search: '   ' }).subscribe();
    const blankSearchReq = controller.expectOne(
      (r) => r.url === '/api/v1/engines' && !r.params.has('search')
    );
    blankSearchReq.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
  });

  it('deve consultar por engineKey, cadastrar e atualizar motor via REST', () => {
    const sampleResponse: EngineResponse = {
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: null,
      inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: null }],
      outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
      latestPublishedVersion: null,
      version: 0,
      createdAt: '2026-11-20T17:15:00Z',
      updatedAt: '2026-11-20T17:15:00Z',
    };

    const createPayload: CreateEngineRequest = {
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: null,
      inputFields: sampleResponse.inputFields,
      outputFields: sampleResponse.outputFields,
    };

    service.create(createPayload).subscribe((res) => expect(res).toEqual(sampleResponse));
    const postReq = controller.expectOne('/api/v1/engines');
    expect(postReq.request.method).toBe('POST');
    expect(postReq.request.body).toEqual(createPayload);
    postReq.flush(sampleResponse);

    service.getByKey('elegibilidade-credito').subscribe((res) => expect(res.engineKey).toBe('elegibilidade-credito'));
    const getReq = controller.expectOne('/api/v1/engines/elegibilidade-credito');
    expect(getReq.request.method).toBe('GET');
    getReq.flush(sampleResponse);

    service
      .update('elegibilidade-credito', {
        name: 'Elegibilidade PF',
        description: 'Atualizado',
        inputFields: sampleResponse.inputFields,
        outputFields: sampleResponse.outputFields,
        version: 0,
      })
      .subscribe((res) => expect(res.version).toBe(1));
    const putReq = controller.expectOne('/api/v1/engines/elegibilidade-credito');
    expect(putReq.request.method).toBe('PUT');
    putReq.flush({ ...sampleResponse, version: 1 });
  });
});
