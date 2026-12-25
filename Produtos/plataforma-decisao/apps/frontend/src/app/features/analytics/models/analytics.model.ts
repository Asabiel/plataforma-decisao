export type AnalyticsWindow = '1h' | '24h' | '7d' | '30d';

export interface AnalyticsSummaryDto {
  readonly engineType: string;
  readonly engineKey: string;
  readonly window: string;
  readonly ruleVersion: number | null;
  readonly totalEvaluations: number;
  readonly shadowEvaluations: number;
  readonly matchedCount: number;
  readonly unmatchedCount: number;
  readonly errorCount: number;
  readonly matchRatePercent: number;
  readonly errorRatePercent: number;
  readonly avgLatencyMs: number;
  readonly sampled: boolean;
  readonly primaryOutputField: string | null;
  readonly outputDistribution: Record<string, number>;
}

export interface RuleHitRateDto {
  readonly ruleId: string;
  readonly hitCount: number;
  readonly hitRatePercent: number;
  readonly dead: boolean;
}

export interface DeadRuleDto {
  readonly ruleId: string;
  readonly ruleName: string;
  readonly enabled: boolean;
  readonly windowDays: number;
  readonly lastMatchedAt: string | null;
}

export type DriftAlertStatus = 'OPEN' | 'ACKNOWLEDGED' | 'RESOLVED';

export interface DriftAlertDto {
  readonly id: string;
  readonly engineType: string;
  readonly engineKey: string;
  readonly metricName: string;
  readonly fieldValue: string;
  readonly baselinePercent: number;
  readonly currentPercent: number;
  readonly deltaPercent: number;
  readonly sampleCount: number;
  readonly status: DriftAlertStatus;
  readonly detectedAt: string;
  readonly acknowledgedBy: string | null;
  readonly acknowledgedAt: string | null;
  readonly note: string | null;
}
