export const FIELD_TYPES = ['STRING', 'NUMBER', 'BOOLEAN', 'LIST'] as const;

export type FieldType = (typeof FIELD_TYPES)[number];

export const ENGINE_KEY_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
export const FIELD_NAME_PATTERN = /^[a-zA-Z][a-zA-Z0-9_]{0,63}$/;

export const ENGINE_LIMITS = {
  minKeyLength: 3,
  maxKeyLength: 64,
  minNameLength: 3,
  maxNameLength: 100,
  maxDescriptionLength: 500,
  maxFieldDescriptionLength: 255,
  minFields: 1,
  maxFields: 50,
  defaultPageSize: 20,
} as const;

export interface InputFieldDto {
  readonly name: string;
  readonly type: FieldType;
  readonly required: boolean;
  readonly description: string | null;
  readonly pii?: boolean;
}

export interface OutputFieldDto {
  readonly name: string;
  readonly type: FieldType;
  readonly description: string | null;
  readonly pii?: boolean;
}

export type MaskingStrategy = 'NONE' | 'REDACT' | 'SHA256_HASH';

export interface AuditPolicyDto {
  readonly enabled: boolean;
  readonly sampleRate: number;
  readonly retentionDays: number;
  readonly maskingMode: MaskingStrategy;
  readonly maskedFields: readonly string[];
}

export interface DriftPolicyDto {
  readonly enabled: boolean;
  readonly primaryOutputField: string | null;
  readonly baselineWindowHours: number;
  readonly currentWindowHours: number;
  readonly maxDeltaPercent: number;
  readonly minSamples: number;
  readonly deadRuleWindowDays: number;
}

export const DEFAULT_DRIFT_POLICY: DriftPolicyDto = {
  enabled: false,
  primaryOutputField: null,
  baselineWindowHours: 24,
  currentWindowHours: 1,
  maxDeltaPercent: 15.0,
  minSamples: 100,
  deadRuleWindowDays: 30,
};

export interface ConnectorBindingDto {
  readonly connectorKey: string;
  readonly order: number;
  readonly enabled: boolean;
  readonly fieldMappings: Record<string, string>;
}

export const DEFAULT_AUDIT_POLICY: AuditPolicyDto = {
  enabled: true,
  sampleRate: 1.0,
  retentionDays: 90,
  maskingMode: 'REDACT',
  maskedFields: [],
};

export interface StaticAnalysisPolicyDto {
  readonly blockOnErrors: boolean;
}

export interface RegressionGatePolicyDto {
  readonly enabled: boolean;
}

export interface GovernancePolicyDto {
  readonly fourEyesRequired: boolean;
}

export interface EnginePoliciesDto {
  readonly staticAnalysisPolicy: StaticAnalysisPolicyDto;
  readonly regressionGatePolicy: RegressionGatePolicyDto;
  readonly governancePolicy: GovernancePolicyDto;
  readonly auditPolicy?: AuditPolicyDto;
}

export const DEFAULT_ENGINE_POLICIES: EnginePoliciesDto = {
  staticAnalysisPolicy: { blockOnErrors: false },
  regressionGatePolicy: { enabled: false },
  governancePolicy: { fourEyesRequired: false },
  auditPolicy: DEFAULT_AUDIT_POLICY,
};

export interface CreateEngineRequest {
  readonly engineKey: string;
  readonly name: string;
  readonly description: string | null;
  readonly inputFields: readonly InputFieldDto[];
  readonly outputFields: readonly OutputFieldDto[];
}

export interface UpdateEngineRequest {
  readonly name: string;
  readonly description: string | null;
  readonly inputFields: readonly InputFieldDto[];
  readonly outputFields: readonly OutputFieldDto[];
  readonly version: number;
  readonly staticAnalysisPolicy?: StaticAnalysisPolicyDto;
  readonly regressionGatePolicy?: RegressionGatePolicyDto;
  readonly governancePolicy?: GovernancePolicyDto;
  readonly auditPolicy?: AuditPolicyDto;
  readonly driftPolicy?: DriftPolicyDto;
}

export interface EngineResponse {
  readonly id: string;
  readonly engineKey: string;
  readonly name: string;
  readonly description: string | null;
  readonly inputFields: readonly InputFieldDto[];
  readonly outputFields: readonly OutputFieldDto[];
  readonly latestPublishedVersion: number | null;
  readonly version: number;
  readonly createdAt: string;
  readonly updatedAt: string;
  readonly staticAnalysisPolicy?: StaticAnalysisPolicyDto;
  readonly regressionGatePolicy?: RegressionGatePolicyDto;
  readonly governancePolicy?: GovernancePolicyDto;
  readonly auditPolicy?: AuditPolicyDto;
  readonly driftPolicy?: DriftPolicyDto;
}

export interface EngineSummaryResponse {
  readonly id: string;
  readonly engineKey: string;
  readonly name: string;
  readonly description: string | null;
  readonly inputFieldCount: number;
  readonly outputFieldCount: number;
  readonly latestPublishedVersion: number | null;
  readonly version: number;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface PagedResponse<T> {
  readonly items: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}

export interface ListEnginesParams {
  readonly page?: number;
  readonly size?: number;
  readonly sort?: string;
  readonly search?: string;
}

export function findDuplicateFieldNames(names: readonly string[]): ReadonlySet<string> {
  const counts = new Map<string, number>();
  for (const rawName of names) {
    const normalized = rawName.trim().toLowerCase();
    if (normalized.length > 0) {
      counts.set(normalized, (counts.get(normalized) ?? 0) + 1);
    }
  }

  const duplicates = new Set<string>();
  for (const [key, count] of counts.entries()) {
    if (count > 1) {
      duplicates.add(key);
    }
  }
  return duplicates;
}
