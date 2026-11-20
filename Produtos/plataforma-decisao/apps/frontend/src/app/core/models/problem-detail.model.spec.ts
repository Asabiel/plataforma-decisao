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

    expect(normalized.type).toBe('https://api.plataforma-decisao.local/errors/business-rule-violation');
    expect(normalized.status).toBe(422);
    expect(normalized.code).toBe('RN-001');
    expect(normalized.detail).toBe('engineKey inválido.');
    expect(normalized.correlationId).toBe('corr-abc');
    expect(normalized.errors).toEqual([{ field: 'engineKey', message: 'Formato inválido' }]);
  });

  it('deve preencher metadados opcionais e aplicar fallbacks em ProblemDetail JSON incompleto', () => {
    const response = new HttpErrorResponse({
      status: 409,
      error: {
        type: 'urn:problem:conflict',
        title: '   ',
        detail: '',
        instance: '/api/v1/engines/credito',
        timestamp: '2026-11-20T12:00:00Z',
        errors: [null, 'invalido', { field: ' ', message: '   ' }],
      },
    });

    const normalized = normalizeHttpError(response);

    expect(normalized).toEqual({
      type: 'urn:problem:conflict',
      title: 'Conflito de estado',
      status: 409,
      detail: 'Não foi possível concluir a solicitação.',
      instance: '/api/v1/engines/credito',
      code: undefined,
      correlationId: undefined,
      timestamp: '2026-11-20T12:00:00Z',
      errors: [{ field: 'campo', message: 'Valor inválido.' }],
    });
  });

  it('deve resolver títulos padrão por status HTTP e tratar corpo não-objeto', () => {
    const cases: ReadonlyArray<[number, string]> = [
      [400, 'Requisição inválida'],
      [404, 'Recurso não encontrado'],
      [409, 'Conflito de estado'],
      [422, 'Regra de negócio violada'],
      [418, 'Erro na requisição'],
      [500, 'Erro interno do servidor'],
      [503, 'Erro interno do servidor'],
    ];

    for (const [status, expectedTitle] of cases) {
      const normalized = normalizeHttpError(
        new HttpErrorResponse({ status, error: 'plain-text-error' })
      );
      expect(normalized).toEqual({
        title: expectedTitle,
        status,
        detail: 'Ocorreu um erro ao processar a solicitação.',
        code: 'HTTP_ERROR',
        errors: [],
      });
    }

    const withArrayBody = normalizeHttpError(new HttpErrorResponse({ status: 400, error: [] }));
    expect(withArrayBody.title).toBe('Requisição inválida');
    expect(withArrayBody.code).toBe('HTTP_ERROR');

    const withInvalidErrorsField = normalizeHttpError(
      new HttpErrorResponse({ status: 400, error: { title: 'Erro', status: 400, errors: 'nao-array' } })
    );
    expect(withInvalidErrorsField.errors).toEqual([]);
  });

  it('deve tratar falha de rede (status 0) com código NETWORK_ERROR', () => {
    const response = new HttpErrorResponse({ status: 0, statusText: 'Unknown Error' });

    const normalized = normalizeHttpError(response);

    expect(normalized.title).toBe('Serviço indisponível');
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

    const err = new ProblemDetailError(problem);
    expect(err.name).toBe('ProblemDetailError');
    expect(normalizeHttpError(err)).toEqual(problem);
    expect(normalizeHttpError(problem)).toEqual(problem);
  });

  it('deve rejeitar objetos parciais ou primitivos como ProblemDetail válido e aplicar fallback CLIENT_ERROR', () => {
    const candidates: readonly unknown[] = [
      null,
      'string',
      42,
      ['array'],
      { title: 123, status: 400, detail: 'D' },
      { title: 'T', status: '400', detail: 'D' },
      { title: 'T', status: 400, detail: 123 },
      new Error('segredo interno'),
    ];

    for (const candidate of candidates) {
      const normalized = normalizeHttpError(candidate);
      expect(normalized).toEqual({
        title: 'Erro inesperado',
        status: 500,
        detail: 'Ocorreu uma falha inesperada na aplicação.',
        code: 'CLIENT_ERROR',
        errors: [],
      });
    }
  });
});
