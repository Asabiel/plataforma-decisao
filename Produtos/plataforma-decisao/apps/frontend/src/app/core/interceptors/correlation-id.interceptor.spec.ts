import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ProblemDetailError } from '../models/problem-detail.model';
import { CORRELATION_ID_HEADER, correlationIdInterceptor } from './correlation-id.interceptor';
import { problemDetailInterceptor } from './problem-detail.interceptor';

describe('HTTP Interceptors', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(withInterceptors([correlationIdInterceptor, problemDetailInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve gerar e enviar X-Correlation-Id quando ausente', () => {
    http.get('/api/v1/engines').subscribe();

    const req = controller.expectOne('/api/v1/engines');
    const header = req.request.headers.get(CORRELATION_ID_HEADER);
    expect(header).toBeTruthy();
    expect(header?.length).toBeGreaterThan(8);
    req.flush({});
  });

  it('deve preservar X-Correlation-Id já informado na requisição', () => {
    http.get('/api/v1/engines', { headers: { [CORRELATION_ID_HEADER]: 'trace-fixo-1' } }).subscribe();

    const req = controller.expectOne('/api/v1/engines');
    expect(req.request.headers.get(CORRELATION_ID_HEADER)).toBe('trace-fixo-1');
    req.flush({});
  });

  it('deve converter erro HTTP em ProblemDetailError via problemDetailInterceptor', () => {
    let captured: unknown;
    http.get('/api/v1/engines/nao-existe').subscribe({
      error: (err: unknown) => {
        captured = err;
      },
    });

    const req = controller.expectOne('/api/v1/engines/nao-existe');
    req.flush(
      { title: 'Motor não encontrado', status: 404, detail: 'Motor ausente.', code: 'ENGINE_NOT_FOUND' },
      { status: 404, statusText: 'Not Found' }
    );

    expect(captured).toBeInstanceOf(ProblemDetailError);
    expect((captured as ProblemDetailError).problem.code).toBe('ENGINE_NOT_FOUND');
  });
});
