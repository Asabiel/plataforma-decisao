import { HttpErrorResponse } from '@angular/common/http';
import {
  ProblemDetail,
  ProblemDetailError,
  normalizeHttpError,
} from './problem-detail.model';

describe('normalizeHttpError', () => {
  it('deve preservar ProblemDetail retornado pelo backend RFC 9457', () => {
    const response = new HttpErrorResponse({
      status: 422,
      error: {
        type: 'https://api.plataforma-decisao.local/errors/business-rule-violation',
        title: 'Regra de negócio violada',
        status: 422,
        detail: 'engineKey inválido.',
        code: 'RN-001',
        correlationId: 'corr-abc',
        errors: [{ field: 'engineKey', message: 'Formato inválido' }],
      },
    });

    const normalized = normalizeHttpError(response);

    expect(normalized.status).toBe(422);
    expect(normalized.code).toBe('RN-001');
    expect(normalized.detail).toBe('engineKey inválido.');
    expect(normalized.correlationId).toBe('corr-abc');
    expect(normalized.errors).toEqual([{ field: 'engineKey', message: 'Formato inválido' }]);
  });

  it('deve tratar falha de rede (status 0) com código NETWORK_ERROR', () => {
    const response = new HttpErrorResponse({ status: 0, statusText: 'Unknown Error' });

    const normalized = normalizeHttpError(response);

    expect(normalized.status).toBe(0);
    expect(normalized.code).toBe('NETWORK_ERROR');
    expect(normalized.detail).toContain('Control Plane');
  });

  it('deve retornar erro já encapsulado em ProblemDetailError ou ProblemDetail', () => {
    const problem: ProblemDetail = {
      title: 'Conflito',
      status: 409,
      detail: 'Já existe motor cadastrado.',
      code: 'RN-001',
      errors: [],
    };

    expect(normalizeHttpError(new ProblemDetailError(problem))).toEqual(problem);
    expect(normalizeHttpError(problem)).toEqual(problem);
  });

  it('deve retornar erro genérico seguro para exceções desconhecidas', () => {
    const normalized = normalizeHttpError(new Error('segredo interno'));

    expect(normalized.status).toBe(500);
    expect(normalized.code).toBe('CLIENT_ERROR');
    expect(normalized.detail).not.toContain('segredo interno');
  });
});
