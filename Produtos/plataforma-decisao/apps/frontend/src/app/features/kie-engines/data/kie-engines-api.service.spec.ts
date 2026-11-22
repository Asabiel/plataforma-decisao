import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieEngineResponse } from '../models/kie-engine.model';
import { KieEnginesApiService } from './kie-engines-api.service';

describe('KieEnginesApiService', () => {
  let service: KieEnginesApiService;
  let controller: HttpTestingController;

  const sample: KieEngineResponse = {
    id: 'kie-1',
    engineKey: 'credito-dmn',
    engineType: 'APACHE_KIE_DMN',
    name: 'Crédito DMN',
    description: 'Motor DMN de crédito',
    modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
    modelName: 'CreditoPF',
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-21T19:00:00Z',
    updatedAt: '2026-11-21T19:00:00Z',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(KieEnginesApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve listar /api/v1/kie-engines com parâmetros padrão e omitir busca vazia', () => {
    let resultSize = -1;
    service.list({ search: '   ' }).subscribe((res) => {
      resultSize = res.totalElements;
    });

    const req = controller.expectOne(
      (r) =>
        r.url === '/api/v1/kie-engines' &&
        r.params.get('page') === '0' &&
        r.params.get('size') === '20' &&
        r.params.get('sort') === 'createdAt,desc' &&
        !r.params.has('search')
    );
    expect(req.request.method).toBe('GET');
    req.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    expect(resultSize).toBe(0);
  });

  it('deve listar com parâmetros customizados e buscar por termo trimado', () => {
    service.list({ page: 2, size: 10, sort: 'name,asc', search: ' credito ' }).subscribe();

    const req = controller.expectOne(
      (r) =>
        r.url === '/api/v1/kie-engines' &&
        r.params.get('page') === '2' &&
        r.params.get('size') === '10' &&
        r.params.get('sort') === 'name,asc' &&
        r.params.get('search') === 'credito'
    );
    req.flush({ items: [sample], page: 2, size: 10, totalElements: 1, totalPages: 1 });
  });

  it('deve consultar detalhe, criar (POST) e atualizar (PUT) codificando engineKey', () => {
    service.getByKey('credito dmn').subscribe();
    const getReq = controller.expectOne('/api/v1/kie-engines/credito%20dmn');
    expect(getReq.request.method).toBe('GET');
    getReq.flush(sample);

    service
      .create({
        engineKey: 'credito-dmn',
        name: 'Crédito DMN',
        description: null,
        modelNamespace: sample.modelNamespace,
        modelName: 'CreditoPF',
      })
      .subscribe();
    const postReq = controller.expectOne('/api/v1/kie-engines');
    expect(postReq.request.method).toBe('POST');
    postReq.flush(sample);

    service
      .update('credito-dmn', {
        name: 'Crédito DMN v2',
        description: 'Atualizado',
        modelNamespace: sample.modelNamespace,
        modelName: 'CreditoPFV2',
        version: 0,
      })
      .subscribe();
    const putReq = controller.expectOne('/api/v1/kie-engines/credito-dmn');
    expect(putReq.request.method).toBe('PUT');
    putReq.flush({ ...sample, version: 1 });
  });
});
