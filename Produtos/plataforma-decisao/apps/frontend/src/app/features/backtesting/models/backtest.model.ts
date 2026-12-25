export type BacktestStatus = 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'CANCELLED' | 'FAILED';
export type BacktestSourceType = 'UPLOAD_CSV' | 'UPLOAD_JSON' | 'AUDIT_SAMPLE';

export interface TransitionMatrixEntry {
  readonly fromValue: string;
  readonly toValue: string;
  readonly count: number;
}

export interface BacktestImpactSummary {
  readonly totalRows: number;
  readonly unchangedRows: number;
  readonly changedRows: number;
  readonly changedPercentage: number;
  readonly errorRows: number;
  readonly baselineDistribution: Readonly<Record<string, number>>;
  readonly candidateDistribution: Readonly<Record<string, number>>;
  readonly transitionMatrix: readonly TransitionMatrixEntry[];
  readonly avgBaselineMs: number;
  readonly p95BaselineMs: number;
  readonly avgCandidateMs: number;
  readonly p95CandidateMs: number;
}

export interface BacktestJobDto {
  readonly id: string;
  readonly engineType: 'NATIVE' | 'APACHE_KIE_DMN';
  readonly engineKey: string;
  readonly name: string;
  readonly status: BacktestStatus;
  readonly sourceType: BacktestSourceType;
  readonly baselineVersion: number;
  readonly candidateTarget: 'DRAFT' | 'PUBLISHED';
  readonly candidateVersion: number | null;
  readonly primaryOutputField: string;
  readonly totalRows: number;
  readonly processedRows: number;
  readonly changedRows: number;
  readonly errorRows: number;
  readonly impactSummary: BacktestImpactSummary | null;
  readonly errorMessage: string | null;
  readonly createdAt: string;
  readonly completedAt: string | null;
}

export interface BacktestDivergenceDto {
  readonly id: string;
  readonly jobId: string;
  readonly rowIndex: number;
  readonly inputMasked: Readonly<Record<string, unknown>>;
  readonly baselineOutput: Readonly<Record<string, unknown>>;
  readonly candidateOutput: Readonly<Record<string, unknown>>;
  readonly changed: boolean;
  readonly errorMessage: string | null;
  readonly fromValue: string;
  readonly toValue: string;
}

export interface SubmitBacktestMetadata {
  readonly name: string;
  readonly baselineVersion: number;
  readonly candidateTarget: 'DRAFT' | 'PUBLISHED';
  readonly candidateVersion?: number | null;
  readonly primaryOutputField: string;
  readonly sourceType: BacktestSourceType;
  readonly sampleLimit?: number | null;
}

export function progressPercent(job: BacktestJobDto): number {
  if (!job.totalRows || job.totalRows <= 0) {
    return 0;
  }
  return Math.min(100, Math.round((job.processedRows * 100) / job.totalRows));
}
