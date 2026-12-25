export type ExperimentMode = 'SHADOW' | 'SPLIT';
export type ExperimentStatus = 'ACTIVE' | 'PROMOTED' | 'STOPPED';

export interface ExperimentDto {
  readonly id: string;
  readonly engineType: 'NATIVE' | 'APACHE_KIE_DMN';
  readonly engineKey: string;
  readonly mode: ExperimentMode;
  readonly status: ExperimentStatus;
  readonly championVersion: number;
  readonly challengerVersion: number;
  readonly challengerPercentage: number;
  readonly routingKeyField: string | null;
  readonly policyVersion: number;
  readonly dispatchStatus: string;
  readonly createdBy: string | null;
  readonly approvedBy: string | null;
  readonly promotedVersionNumber: number | null;
  readonly createdAt: string;
  readonly endedAt: string | null;
  readonly version: number;
  readonly totalComparisons: number;
  readonly divergentCount: number;
}

export interface CreateExperimentPayload {
  readonly mode: ExperimentMode;
  readonly championVersion: number;
  readonly challengerVersion: number;
  readonly challengerPercentage: number;
  readonly routingKeyField?: string | null;
}

export interface ShadowComparisonDto {
  readonly id: string;
  readonly experimentId: string;
  readonly decisionId: string | null;
  readonly championVersion: number;
  readonly challengerVersion: number;
  readonly divergent: boolean;
  readonly championSummary: Readonly<Record<string, unknown>>;
  readonly challengerSummary: Readonly<Record<string, unknown>>;
  readonly diffFields: readonly string[];
  readonly championTimeMs: number;
  readonly challengerTimeMs: number;
  readonly occurredAt: string;
}

export interface PagedResult<T> {
  readonly items: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}

export function divergenceRate(exp: ExperimentDto): number {
  if (!exp.totalComparisons || exp.totalComparisons <= 0) {
    return 0;
  }
  return Math.round((exp.divergentCount * 1000) / exp.totalComparisons) / 10;
}
