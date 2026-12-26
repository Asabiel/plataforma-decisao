import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MlModelsApiService } from './ml-models-api.service';

describe('MlModelsApiService', () => {
  let api: MlModelsApiService;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(MlModelsApiService);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  it('calls list, get, create, versions, upload and deprecate endpoints', () => {
    api.list().subscribe();
    ctrl.expectOne('/api/v1/ml-models').flush([]);

    api.get('m1').subscribe();
    ctrl.expectOne('/api/v1/ml-models/m1').flush({});

    api.create({ modelKey: 'm1', name: 'M1', format: 'ONNX' }).subscribe();
    const createReq = ctrl.expectOne('/api/v1/ml-models');
    expect(createReq.request.method).toBe('POST');
    createReq.flush({});

    api.listVersions('m1').subscribe();
    ctrl.expectOne('/api/v1/ml-models/m1/versions').flush([]);

    const file = new File(['abc'], 'm1.onnx');
    api.uploadVersion('m1', file, 'v1').subscribe();
    const upReq = ctrl.expectOne('/api/v1/ml-models/m1/versions?releaseNotes=v1');
    expect(upReq.request.method).toBe('POST');
    upReq.flush({});

    api.deprecate('m1').subscribe();
    const delReq = ctrl.expectOne('/api/v1/ml-models/m1');
    expect(delReq.request.method).toBe('DELETE');
    delReq.flush({});

    api.getBindings('NATIVE', 'credito').subscribe();
    ctrl.expectOne('/api/v1/engines/credito/ml-bindings').flush([]);
    api.saveBindings('APACHE_KIE_DMN', 'credito-dmn', []).subscribe();
    const bindReq = ctrl.expectOne('/api/v1/kie-engines/credito-dmn/ml-bindings');
    expect(bindReq.request.method).toBe('PUT');
    bindReq.flush([]);
  });
});
