import { FieldType, InputFieldDto } from '../../engines/models/engine.model';

export const HIT_POLICIES = ['FIRST', 'PRIORITY'] as const;
export type HitPolicy = (typeof HIT_POLICIES)[number];

export const CONDITION_OPERATORS = [
  'EQUALS',
  'NOT_EQUALS',
  'GREATER_THAN',
  'GREATER_OR_EQUAL',
  'LESS_THAN',
  'LESS_OR_EQUAL',
  'IN',
  'CONTAINS',
] as const;

export type ConditionOperator = (typeof CONDITION_OPERATORS)[number];

export const OPERATORS_BY_FIELD_TYPE: Readonly<Record<FieldType, readonly ConditionOperator[]>> = {
  STRING: ['EQUALS', 'NOT_EQUALS', 'CONTAINS', 'IN'],
  NUMBER: ['EQUALS', 'NOT_EQUALS', 'GREATER_THAN', 'GREATER_OR_EQUAL', 'LESS_THAN', 'LESS_OR_EQUAL', 'IN'],
  BOOLEAN: ['EQUALS', 'NOT_EQUALS'],
  LIST: ['CONTAINS', 'EQUALS', 'NOT_EQUALS'],
};

export function allowedOperatorsForType(fieldType: FieldType): readonly ConditionOperator[] {
  return OPERATORS_BY_FIELD_TYPE[fieldType];
}

export function resolveInputFieldType(
  fieldName: string,
  inputFields: readonly InputFieldDto[]
): FieldType {
  const found = inputFields.find((item) => item.name === fieldName);
  return found?.type ?? 'STRING';
}

export function parseTypedValue(
  rawText: string,
  fieldType: FieldType,
  operator?: ConditionOperator
): unknown {
  const trimmed = rawText.trim();

  if (operator === 'IN') {
    if (trimmed.length === 0) {
      return [];
    }
    return trimmed
      .split(',')
      .map((part) => part.trim())
      .filter((part) => part.length > 0)
      .map((part) => parseScalarToken(part, fieldType));
  }

  if (fieldType === 'LIST') {
    if (operator === 'CONTAINS') {
      return parseAutoScalar(trimmed);
    }
    if (trimmed.length === 0) {
      return [];
    }
    return trimmed
      .split(',')
      .map((part) => part.trim())
      .filter((part) => part.length > 0)
      .map((part) => parseAutoScalar(part));
  }

  return parseScalarToken(trimmed, fieldType);
}

function parseScalarToken(token: string, fieldType: FieldType): unknown {
  if (fieldType === 'BOOLEAN') {
    return token === 'true';
  }
  if (fieldType === 'NUMBER') {
    const num = Number(token);
    return token.length > 0 && Number.isFinite(num) ? num : token;
  }
  return token;
}

export function parseAutoScalar(token: string): unknown {
  if (token === 'true') {
    return true;
  }
  if (token === 'false') {
    return false;
  }
  if (token.length > 0 && /^-?\d+(?:\.\d+)?$/.test(token)) {
    return Number(token);
  }
  return token;
}

export function formatTypedValue(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (Array.isArray(value)) {
    return value.map((item) => String(item)).join(', ');
  }
  return String(value);
}

export interface RuleConditionDto {
  readonly field: string;
  readonly operator: ConditionOperator;
  readonly value: unknown;
}

export interface DecisionRuleDto {
  readonly id: string;
  readonly order?: number;
  readonly priority: number;
  readonly description: string | null;
  readonly enabled: boolean;
  readonly conditions: readonly RuleConditionDto[];
  readonly outputs: Readonly<Record<string, unknown>>;
}

export interface SaveRuleDraftRequest {
  readonly ruleType: 'DECISION_TABLE';
  readonly hitPolicy: HitPolicy;
  readonly rules: readonly DecisionRuleDto[];
  readonly defaultOutput: Readonly<Record<string, unknown>>;
  readonly version: number | null;
}

export interface RuleDraftResponse {
  readonly id: string;
  readonly engineKey: string;
  readonly ruleType: 'DECISION_TABLE';
  readonly hitPolicy: HitPolicy;
  readonly rules: readonly DecisionRuleDto[];
  readonly defaultOutput: Readonly<Record<string, unknown>>;
  readonly basedOnVersion: number | null;
  readonly version: number;
  readonly updatedBy: string | null;
  readonly createdAt: string;
  readonly updatedAt: string;
}
