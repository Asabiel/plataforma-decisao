import { HttpErrorResponse } from '@angular/common/http';

export interface FieldViolation {
  readonly field: string;
  readonly message: string;
}

export interface ProblemDetail {
  readonly type?: string;
  readonly title: string;
  readonly status: number;
  readonly detail: string;
  readonly instance?: string;
  readonly code?: string;
  readonly correlationId?: string;
  readonly timestamp?: string;
  readonly errors?: readonly FieldViolation[];
}

export class ProblemDetailError extends Error {
  constructor(readonly problem: ProblemDetail) {
    super(problem.detail);
    this.name = 'ProblemDetailError';
  }
}

export function normalizeHttpError(error: unknown): ProblemDetail {
  if (error instanceof ProblemDetailError) {
    return error.problem;
  }

  if (isProblemDetail(error)) {
    return error;
  }

  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return {
        title: 'Serviço indisponível',
        status: 0,
        detail: 'Não foi possível conectar ao servidor. Verifique se o Control Plane está em execução.',
        code: 'NETWORK_ERROR',
        errors: [],
      };
    }

    if (isRecord(error.error)) {
      const body = error.error;
      const status = typeof body['status'] === 'number' ? body['status'] : error.status;
      const title = readNonBlankString(body['title']) ?? defaultTitleForStatus(status);
      const detail = readNonBlankString(body['detail']) ?? 'Não foi possível concluir a solicitação.';

      return {
        type: readNonBlankString(body['type']),
        title,
        status,
        detail,
        instance: readNonBlankString(body['instance']),
        code: readNonBlankString(body['code']),
        correlationId: readNonBlankString(body['correlationId']),
        timestamp: readNonBlankString(body['timestamp']),
        errors: parseViolations(body['errors']),
      };
    }

    return {
      title: defaultTitleForStatus(error.status),
      status: error.status,
      detail: 'Ocorreu um erro ao processar a solicitação.',
      code: 'HTTP_ERROR',
      errors: [],
    };
  }

  return {
    title: 'Erro inesperado',
    status: 500,
    detail: 'Ocorreu uma falha inesperada na aplicação.',
    code: 'CLIENT_ERROR',
    errors: [],
  };
}

function isProblemDetail(value: unknown): value is ProblemDetail {
  if (!isRecord(value)) {
    return false;
  }
  return (
    typeof value['title'] === 'string' &&
    typeof value['status'] === 'number' &&
    typeof value['detail'] === 'string'
  );
}

function parseViolations(raw: unknown): readonly FieldViolation[] {
  if (!Array.isArray(raw)) {
    return [];
  }
  return raw
    .filter((item): item is Record<string, unknown> => isRecord(item))
    .map((item) => ({
      field: readNonBlankString(item['field']) ?? 'campo',
      message: readNonBlankString(item['message']) ?? 'Valor inválido.',
    }));
}

function defaultTitleForStatus(status: number): string {
  switch (status) {
    case 400:
      return 'Requisição inválida';
    case 404:
      return 'Recurso não encontrado';
    case 409:
      return 'Conflito de estado';
    case 422:
      return 'Regra de negócio violada';
    default:
      return status >= 500 ? 'Erro interno do servidor' : 'Erro na requisição';
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function readNonBlankString(value: unknown): string | undefined {
  if (typeof value !== 'string') {
    return undefined;
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : undefined;
}
