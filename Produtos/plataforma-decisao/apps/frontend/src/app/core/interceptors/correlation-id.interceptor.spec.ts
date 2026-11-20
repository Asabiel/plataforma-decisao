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
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
    controller.verify();
  });

  it('deve gerar e enviar X-Correlation-Id via crypto.randomUUID quando disponível', () => {
    const spy = vi
      .spyOn(globalThis.crypto, 'randomUUID')
      .mockReturnValue('11111111-1111-4111-8111-111111111111');

    http.get('/api/v1/engines').subscribe();

    const req = controller.expectOne('/api/v1/engines');
    const header = req.request.headers.get('X-Correlation-Id');
    expect(CORRELATION_ID_HEADER).toBe('X-Correlation-Id');
    expect(spy).toHaveBeenCalledTimes(1);
    expect(header).toBe('11111111-1111-4111-8111-111111111111');
    req.flush({});
  });

  it('deve gerar fallback corr-... quando crypto.randomUUID não estiver disponível', () => {
    vi.stubGlobal('crypto', undefined);
    vi.spyOn(Math, 'random').mockReturnValue(0.1234567890123456);

    http.get('/api/v1/engines').subscribe();

    const req = controller.expectOne('/api/v1/engines');
    const header = req.request.headers.get('X-Correlation-Id') ?? '';
    expect(header).toMatch(/^corr-[a-z0-9]+-[a-z0-9]{1,8}$/);
    const randomPart = header.split('-')[2];
    expect(randomPart.length).toBeLessThanOrEqual(8);
    req.flush({});
  });

  it('deve preservar X-Correlation-Id já informado na requisição', () => {
    http.get('/api/v1/engines', { headers: { 'X-Correlation-Id': 'trace-fixo-1' } }).subscribe();

    const req = controller.expectOne('/api/v1/engines');
    expect(req.request.headers.get('X-Correlation-Id')).toBe('trace-fixo-1');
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
