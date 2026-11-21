import { InputFieldDto } from '../../engines/models/engine.model';
import { formatTypedValue, parseAutoScalar } from '../../rules/models/rule-draft.model';

export type SimulationTarget = 'DRAFT' | 'PUBLISHED';
export type RuleEvaluationStatus =
  | 'MATCHED'
  | 'NOT_MATCHED'
  | 'SKIPPED_DISABLED'
  | 'SKIPPED_AFTER_FIRST';
export type SandboxInputMode = 'FORM' | 'JSON';

export interface SimulationRequest {
  readonly target: SimulationTarget;
  readonly versionNumber: number | null;
  readonly input: Readonly<Record<string, unknown>>;
}

export interface ConditionEvaluationTraceDto {
  readonly field: string;
  readonly operator: string;
  readonly expectedValue: unknown;
  readonly actualValue: unknown;
  readonly satisfied: boolean;
}

export interface RuleEvaluationTraceDto {
  readonly ruleId: string;
  readonly order: number;
  readonly priority: number;
  readonly description: string | null;
  readonly status: RuleEvaluationStatus;
  readonly fallback: boolean;
  readonly conditionResults: readonly ConditionEvaluationTraceDto[];
}

export interface SimulationResponse {
  readonly engineKey: string;
  readonly target: SimulationTarget;
  readonly ruleVersion: number | null;
  readonly matched: boolean;
  readonly fallbackApplied: boolean;
  readonly appliedRuleId: string | null;
  readonly appliedRuleDescription: string | null;
  readonly output: Readonly<Record<string, unknown>>;
  readonly evaluatedRules: readonly RuleEvaluationTraceDto[];
  readonly evaluationTimeMs: number;
}

export type JsonParseAttempt =
  | { readonly ok: true; readonly value: Record<string, unknown> }
  | { readonly ok: false; readonly error: string };

export function buildInitialFormValues(
  inputFields: readonly InputFieldDto[]
): Record<string, string> {
  const values: Record<string, string> = {};
  for (const field of inputFields) {
    if (!field.required) {
      values[field.name] = '';
      continue;
    }
    switch (field.type) {
      case 'NUMBER':
        values[field.name] = '0';
        break;
      case 'BOOLEAN':
        values[field.name] = 'false';
        break;
      default:
        values[field.name] = '';
        break;
    }
  }
  return values;
}

export function serializeFormToPayload(
  rawValues: Readonly<Record<string, string>>,
  inputFields: readonly InputFieldDto[]
): Record<string, unknown> {
  const payload: Record<string, unknown> = {};
  for (const field of inputFields) {
    const raw = rawValues[field.name] ?? '';
    const trimmed = raw.trim();
    if (trimmed.length === 0) {
      continue;
    }

    switch (field.type) {
      case 'STRING':
        payload[field.name] = raw;
        break;
      case 'BOOLEAN':
        payload[field.name] = trimmed === 'true';
        break;
      case 'NUMBER': {
        const num = Number(trimmed);
        payload[field.name] = Number.isFinite(num) ? num : trimmed;
        break;
      }
      case 'LIST':
        payload[field.name] = trimmed
          .split(',')
          .map((part) => part.trim())
          .filter((part) => part.length > 0)
          .map((part) => parseAutoScalar(part));
        break;
    }
  }
  return payload;
}

export function formatPayloadToFormValues(
  payload: Readonly<Record<string, unknown>>,
  inputFields: readonly InputFieldDto[]
): Record<string, string> {
  const formValues: Record<string, string> = {};
  for (const field of inputFields) {
    const raw = payload[field.name];
    formValues[field.name] = formatTypedValue(raw);
  }
  return formValues;
}

export function tryParseJsonInput(rawJson: string): JsonParseAttempt {
  const trimmed = rawJson.trim();
  if (trimmed.length === 0) {
    return {
      ok: false,
      error: 'Informe um objeto JSON válido (ex.: {}) para simular.',
    };
  }
  try {
    const parsed: unknown = JSON.parse(trimmed);
    if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
      return {
        ok: false,
        error: 'O payload JSON de entrada deve ser um objeto JSON ({ campo: valor }).',
      };
    }
    return { ok: true, value: parsed as Record<string, unknown> };
  } catch {
    return {
      ok: false,
      error: 'JSON inválido: verifique a sintaxe antes de continuar.',
    };
  }
}
