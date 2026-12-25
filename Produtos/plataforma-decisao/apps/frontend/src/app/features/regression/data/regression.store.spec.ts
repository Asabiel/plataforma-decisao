import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { RegressionStore } from './regression.store';
import { RegressionApiService } from './regression-api.service';
import { SaveTestScenarioRequest } from '../models/regression.model';

const SCENARIO = {
  id: 's1', name: 'Aprovado', engineType: 'NATIVE' as const, engineKey: 'credito-pf', description: null,
  input: { score: 800 }, expectedOutput: { decisao: 'APROVADO' }, expectedMatched: true, enabled: true,
  sourceFormat: 'MANUAL', version: 0, createdBy: 'ana', createdAt: '', updatedAt: '',
};

const REQ: SaveTestScenarioRequest = {
  name: 'Aprovado', description: null, input: { score: 800 },
  expectedOutput: { decisao: 'APROVADO' }, expectedMatched: true, enabled: true,
};

describe('RegressionStore & RegressionApiService', () => {
  let store: RegressionStore;
  let api: RegressionApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [RegressionStore, provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(RegressionStore);
    api = TestBed.inject(RegressionApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  function flushLoad(): void {
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios?page=0&size=50').flush({
      items: [SCENARIO], page: 0, size: 50, totalElements: 1, totalPages: 1,
    });
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/runs?page=0&size=10').flush({
      items: [], page: 0, size: 10, totalElements: 0, totalPages: 0,
    });
  }

  it('loads, creates, updates, imports, removes and runs suite', async () => {
    const loadP = store.load('NATIVE', 'credito-pf');
    expect(store.loading()).toBe(true);
    flushLoad();
    await loadP;
    expect(store.loading()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.scenarios()).toHaveLength(1);
    expect(store.latestRun()).toBeNull();

    store.error.set('stale');
    const createP = store.create('NATIVE', 'credito-pf', REQ);
    expect(store.error()).toBeNull();
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios').flush(SCENARIO);
    await Promise.resolve();
    flushLoad();
    expect(await createP).toBe(true);

    const updP = firstValueFrom(api.update('NATIVE', 'credito-pf', 's1', REQ));
    const updReq = httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/s1');
    expect(updReq.request.method).toBe('PUT');
    updReq.flush(SCENARIO);
    await updP;

    store.error.set('stale');
    const impP = store.importFile('NATIVE', 'credito-pf', new File(['[]'], 'a.json', { type: 'application/json' }));
    expect(store.error()).toBeNull();
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/import').flush({ importedCount: 1, skippedCount: 0, errors: [] });
    await Promise.resolve();
    flushLoad();
    await impP;
    expect(store.importResult()?.importedCount).toBe(1);

    store.error.set('stale');
    const remP = store.remove('NATIVE', 'credito-pf', 's1');
    expect(store.error()).toBeNull();
    const delReq = httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/s1');
    expect(delReq.request.method).toBe('DELETE');
    delReq.flush(null);
    await Promise.resolve();
    flushLoad();
    await remP;

    store.error.set('stale');
    const runP = store.runSuite('NATIVE', 'credito-pf', 'DRAFT');
    expect(store.error()).toBeNull();
    expect(store.running()).toBe(true);
    const runReq = httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/run');
    expect(runReq.request.body).toEqual({ target: 'DRAFT', versionNumber: null });
    const runResult = {
      id: 'run-1', engineType: 'NATIVE' as const, engineKey: 'credito-pf', target: 'DRAFT' as const, targetVersion: 1,
      targetChecksumSha256: 'sha', status: 'PASSED' as const, totalScenarios: 1, passedCount: 1, failedCount: 0,
      durationMs: 12, results: [], executedBy: 'ana', executedAt: '',
    };
    runReq.flush(runResult);
    await runP;
    expect(store.running()).toBe(false);
    expect(store.latestRun()?.status).toBe('PASSED');
    expect(store.runs()).toEqual([runResult]);

    expect(store.exportUrl('APACHE_KIE_DMN', 'dmn-1', 'csv')).toBe('/api/v1/kie-engines/dmn-1/scenarios/export?format=csv');
    expect(store.exportUrl('NATIVE', 'credito-pf', 'json')).toBe('/api/v1/engines/credito-pf/scenarios/export?format=json');
  });

  it('captures ProblemDetail error messages on failed operations', async () => {
    const loadP = store.load('NATIVE', 'credito-pf');
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios?page=0&size=50').flush(
      { detail: 'Erro ao listar' }, { status: 500, statusText: 'Err' }
    );
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/runs?page=0&size=10').flush({
      items: [], page: 0, size: 10, totalElements: 0, totalPages: 0,
    });
    await loadP;
    expect(store.error()).toBe('Erro ao listar');
    expect(store.loading()).toBe(false);

    const createP = store.create('NATIVE', 'credito-pf', REQ);
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios').flush(
      { title: 'Conflito' }, { status: 409, statusText: 'Conflict' }
    );
    expect(await createP).toBe(false);
    expect(store.error()).toBe('Conflito');

    const runP = store.runSuite('NATIVE', 'credito-pf', 'PUBLISHED');
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/run').flush(
      { detail: 'Sem cenários' }, { status: 422, statusText: 'Unprocessable' }
    );
    await runP;
    expect(store.error()).toBe('Sem cenários');
    expect(store.running()).toBe(false);

    const remP = store.remove('NATIVE', 'credito-pf', 's1');
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/s1').flush(
      { detail: 'Erro ao excluir' }, { status: 500, statusText: 'Err' }
    );
    await remP;
    expect(store.error()).toBe('Erro ao excluir');

    const impP = store.importFile('NATIVE', 'credito-pf', new File(['x'], 'a.csv'));
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/import').flush(
      { detail: 'CSV inválido' }, { status: 400, statusText: 'Bad Request' }
    );
    await impP;
    expect(store.error()).toBe('CSV inválido');

    const nullErrP = store.remove('NATIVE', 'credito-pf', 's1');
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/s1').flush(null, { status: 500, statusText: 'Err' });
    await nullErrP;
    expect(store.error()).toBeTruthy();

    const emptyObjP = store.runSuite('NATIVE', 'credito-pf', 'DRAFT');
    httpMock.expectOne('/api/v1/engines/credito-pf/scenarios/run').flush({}, { status: 500, statusText: 'Err' });
    await emptyObjP;
    expect(store.error()).toBeTruthy();
  });
});
