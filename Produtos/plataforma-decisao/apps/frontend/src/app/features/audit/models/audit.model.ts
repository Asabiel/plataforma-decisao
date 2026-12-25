export interface AuditSummaryDto {
  readonly decisionId: string;
  readonly correlationId: string | null;
  readonly engineType: 'NATIVE' | 'APACHE_KIE_DMN';
  readonly engineKey: string;
  readonly ruleVersion: number;
  readonly variant: string;
  readonly instanceId: string | null;
  readonly matched: boolean;
  readonly appliedRuleId: string | null;
  readonly hasErrors: boolean;
  readonly evaluationTimeMs: number;
  readonly evaluatedAt: string;
  readonly expiresAt: string;
}

export interface AuditDetailDto extends AuditSummaryDto {
  readonly inputMasked: Readonly<Record<string, unknown>>;
  readonly outputMasked: Readonly<Record<string, unknown>>;
  readonly trace: readonly Readonly<Record<string, unknown>>[];
}

export interface AuditFilterParams {
  readonly engineType?: string;
  readonly engineKey?: string;
  readonly ruleVersion?: number | null;
  readonly variant?: string;
  readonly correlationId?: string;
  readonly matched?: string;
  readonly from?: string;
  readonly to?: string;
  readonly page?: number;
  readonly size?: number;
}
