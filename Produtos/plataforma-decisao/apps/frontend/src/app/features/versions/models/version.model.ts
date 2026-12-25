import { InputFieldDto, OutputFieldDto } from '../../engines/models/engine.model';
import {
  DecisionRuleDto,
  HitPolicy,
  RuleDraftResponse,
} from '../../rules/models/rule-draft.model';

export const PUBLICATION_DISPATCH_STATUSES = ['PENDING', 'SENT', 'FAILED'] as const;

export type PublicationDispatchStatus = (typeof PUBLICATION_DISPATCH_STATUSES)[number];

export const RELEASE_NOTES_MAX_LENGTH = 500;

export interface PublishRuleRequest {
  readonly expectedDraftVersion: number;
  readonly releaseNotes: string | null;
}

export interface ContractSnapshotDto {
  readonly inputFields: readonly InputFieldDto[];
  readonly outputFields: readonly OutputFieldDto[];
}

export interface StaticAnalysisSummaryDto {
  readonly errorCount: number;
  readonly warningCount: number;
  readonly analyzedAt?: string;
}

export type DiffChangeType = 'ADDED' | 'REMOVED' | 'MODIFIED' | 'UNCHANGED';

export interface ContractFieldDiffDto {
  readonly section: 'INPUT' | 'OUTPUT';
  readonly fieldName: string;
  readonly changeType: DiffChangeType;
  readonly beforeType: string | null;
  readonly afterType: string | null;
  readonly beforeRequired: boolean | null;
  readonly afterRequired: boolean | null;
}

export interface RuleRowDiffDto {
  readonly ruleId: string;
  readonly changeType: DiffChangeType;
  readonly changedFields: readonly string[];
  readonly beforeSummary: string | null;
  readonly afterSummary: string | null;
}

export interface NativeVersionDiffResponse {
  readonly engineKey: string;
  readonly fromRef: string;
  readonly toRef: string;
  readonly diff: {
    readonly hasDifferences: boolean;
    readonly hitPolicyChanged: boolean;
    readonly beforeHitPolicy: string | null;
    readonly afterHitPolicy: string | null;
    readonly contractChanges: readonly ContractFieldDiffDto[];
    readonly ruleChanges: readonly RuleRowDiffDto[];
    readonly defaultOutputChanged: boolean;
  };
}

export interface RollbackRequest {
  readonly reason: string;
  readonly expectedLatestVersion?: number | null;
}

export interface PendingApprovalResponse {
  readonly changeRequestId: string;
  readonly status: 'PENDING_APPROVAL';
}

export interface RuleVersionSummaryResponse {
  readonly id: string;
  readonly engineKey: string;
  readonly versionNumber: number;
  readonly checksumSha256: string;
  readonly releaseNotes: string | null;
  readonly publicationStatus: PublicationDispatchStatus;
  readonly publishedBy: string | null;
  readonly publishedAt: string;
  readonly ruleCount: number;
  readonly activeRuleCount: number;
  readonly rollbackOfVersion?: number | null;
  readonly rollbackReason?: string | null;
  readonly staticAnalysisSummary?: StaticAnalysisSummaryDto | null;
  readonly approvedBy?: string | null;
}

export interface RuleSnapshotResponse {
  readonly id: string;
  readonly engineKey: string;
  readonly versionNumber: number;
  readonly contractSnapshot: ContractSnapshotDto;
  readonly ruleType: 'DECISION_TABLE';
  readonly hitPolicy: HitPolicy;
  readonly rules: readonly DecisionRuleDto[];
  readonly defaultOutput: Readonly<Record<string, unknown>>;
  readonly checksumSha256: string;
  readonly releaseNotes: string | null;
  readonly publicationStatus: PublicationDispatchStatus;
  readonly publishedBy: string | null;
  readonly publishedAt: string;
  readonly rollbackOfVersion?: number | null;
  readonly rollbackReason?: string | null;
  readonly staticAnalysisSummary?: StaticAnalysisSummaryDto | null;
  readonly approvedBy?: string | null;
}

export interface DraftRuleCounts {
  readonly total: number;
  readonly active: number;
  readonly disabled: number;
}

export function summarizeDraftRules(draft: RuleDraftResponse | null): DraftRuleCounts {
  if (!draft) {
    return { total: 0, active: 0, disabled: 0 };
  }
  let active = 0;
  for (const rule of draft.rules) {
    if (rule.enabled) {
      active++;
    }
  }
  return {
    total: draft.rules.length,
    active,
    disabled: draft.rules.length - active,
  };
}

export function generateIdempotencyKey(): string {
  const randomUuid = globalThis.crypto?.randomUUID?.();
  if (randomUuid) {
    return randomUuid;
  }
  return `pub-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}
