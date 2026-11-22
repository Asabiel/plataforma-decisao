export type KieSimulationTarget = 'DRAFT' | 'PUBLISHED';
export type KieSandboxInputMode = 'FORM' | 'JSON';

export interface SimulateKieDmnRequest {
  readonly target: KieSimulationTarget;
  readonly versionNumber: number | null;
  readonly input: Readonly<Record<string, unknown>>;
  readonly decisionNames: readonly string[];
}

export interface KieDmnDecisionResultDto {
  readonly decisionId: string;
  readonly decisionName: string;
  readonly status: string;
  readonly result: unknown;
  readonly messages: readonly string[];
}

export interface KieDmnMessageDto {
  readonly severity: string;
  readonly messageType: string;
  readonly sourceId: string | null;
  readonly text: string;
}

export interface SimulateKieDmnResponse {
  readonly engineKey: string;
  readonly target: KieSimulationTarget;
  readonly ruleVersion: number | null;
  readonly modelNamespace: string;
  readonly modelName: string;
  readonly hasErrors: boolean;
  readonly evaluationTimeMs: number;
  readonly outputs: Readonly<Record<string, unknown>>;
  readonly decisions: readonly KieDmnDecisionResultDto[];
  readonly messages: readonly KieDmnMessageDto[];
}

export type KieJsonParseAttempt =
  | { readonly ok: true; readonly value: Record<string, unknown> }
  | { readonly ok: false; readonly error: string };

const NUMERIC_PATTERN = /^-?\d+(?:\.\d+)?$/;

export function parseDynamicInputValue(raw: string): unknown {
  const trimmed = raw.trim();
  if (trimmed === 'true') {
    return true;
  }
  if (trimmed === 'false') {
    return false;
  }
  if (trimmed === 'null') {
    return null;
  }
  if (NUMERIC_PATTERN.test(trimmed)) {
    const parsedNum = Number(trimmed);
    if (Number.isFinite(parsedNum)) {
      return parsedNum;
    }
  }
  if ((trimmed.startsWith('[') && trimmed.endsWith(']')) || (trimmed.startsWith('{') && trimmed.endsWith('}'))) {
    try {
      return JSON.parse(trimmed) as unknown;
    } catch {
      return raw;
    }
  }
  return raw;
}

export function buildDefaultInputMap(inputDataNames: readonly string[]): Record<string, string> {
  const map: Record<string, string> = {};
  for (const name of inputDataNames) {
    if (name && name.trim().length > 0) {
      map[name] = '';
    }
  }
  return map;
}

export function formatInputFieldValue(value: unknown): string {
  if (value === undefined) {
    return '';
  }
  if (value === null) {
    return 'null';
  }
  if (typeof value === 'string') {
    return value;
  }
  if (typeof value === 'number' || typeof value === 'boolean') {
    return String(value);
  }
  return JSON.stringify(value);
}

export function serializeFormInputsToPayload(
  rawValues: Readonly<Record<string, string>>,
  inputDataNames: readonly string[]
): Record<string, unknown> {
  const payload: Record<string, unknown> = {};
  for (const name of inputDataNames) {
    const raw = rawValues[name];
    if (raw === undefined || raw.trim().length === 0) {
      continue;
    }
    payload[name] = parseDynamicInputValue(raw);
  }
  return payload;
}

export function formatPayloadToInputMap(
  payload: Readonly<Record<string, unknown>>,
  inputDataNames: readonly string[]
): Record<string, string> {
  const map: Record<string, string> = {};
  for (const name of inputDataNames) {
    map[name] = formatInputFieldValue(payload[name]);
  }
  return map;
}

export function parseJsonObjectPayload(jsonText: string): KieJsonParseAttempt {
  const trimmed = jsonText.trim();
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
      error: 'JSON inválido: verifique a sintaxe antes de executar a simulação DMN.',
    };
  }
}
