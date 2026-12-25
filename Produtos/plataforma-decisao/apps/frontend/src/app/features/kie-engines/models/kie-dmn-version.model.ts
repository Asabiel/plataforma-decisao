import {
  PendingApprovalResponse,
  RollbackRequest,
  StaticAnalysisSummaryDto,
} from '../../versions/models/version.model';
import { KieDmnDraftResponse, KieDmnModelSummaryResponse } from './kie-dmn-draft.model';

export type { PendingApprovalResponse, RollbackRequest };

export interface KieDmnDiffResponse {
  readonly engineKey: string;
  readonly fromRef: string;
  readonly toRef: string;
  readonly hasDifferences: boolean;
  readonly addedDecisions: readonly string[];
  readonly removedDecisions: readonly string[];
  readonly addedInputs: readonly string[];
  readonly removedInputs: readonly string[];
  readonly unifiedDiff: string;
}

export const KIE_PUBLICATION_DISPATCH_STATUSES = ['PENDING', 'SENT', 'FAILED'] as const;

export type KiePublicationDispatchStatus = (typeof KIE_PUBLICATION_DISPATCH_STATUSES)[number];

export const KIE_RELEASE_NOTES_MAX_LENGTH = 500;

export interface PublishKieDmnRequest {
  readonly expectedDraftVersion: number;
  readonly releaseNotes: string | null;
}

export interface KieDmnPublicationDispatchResponse {
  readonly eventId: string;
  readonly status: KiePublicationDispatchStatus;
  readonly attempts: number;
  readonly lastAttemptAt: string | null;
  readonly publishedToKafkaAt: string | null;
  readonly lastError: string | null;
}

export interface KieDmnVersionSummaryResponse {
  readonly snapshotId: string;
  readonly engineKey: string;
  readonly versionNumber: number;
  readonly modelNamespace: string;
  readonly modelName: string;
  readonly decisionCount: number;
  readonly xmlSizeBytes: number;
  readonly checksumSha256: string;
  readonly releaseNotes: string | null;
  readonly publishedBy: string | null;
  readonly publishedAt: string;
  readonly dispatchStatus: KiePublicationDispatchStatus;
  readonly publishedToKafkaAt: string | null;
  readonly rollbackOfVersion?: number | null;
  readonly rollbackReason?: string | null;
  readonly staticAnalysisSummary?: StaticAnalysisSummaryDto | null;
  readonly approvedBy?: string | null;
}

export interface KieDmnSnapshotResponse {
  readonly snapshotId: string;
  readonly engineKey: string;
  readonly versionNumber: number;
  readonly dmnXml: string;
  readonly modelSummary: KieDmnModelSummaryResponse;
  readonly xmlSizeBytes: number;
  readonly checksumSha256: string;
  readonly releaseNotes: string | null;
  readonly publishedBy: string | null;
  readonly publishedAt: string;
  readonly publicationDispatch: KieDmnPublicationDispatchResponse;
  readonly rollbackOfVersion?: number | null;
  readonly rollbackReason?: string | null;
  readonly staticAnalysisSummary?: StaticAnalysisSummaryDto | null;
  readonly approvedBy?: string | null;
}

export interface KieDraftSummary {
  readonly modelName: string;
  readonly modelNamespace: string;
  readonly decisionCount: number;
  readonly inputDataCount: number;
  readonly xmlSizeBytes: number;
  readonly draftVersion: number;
}

export function summarizeKieDraft(draft: KieDmnDraftResponse | null): KieDraftSummary | null {
  if (!draft) {
    return null;
  }
  return {
    modelName: draft.modelSummary.modelName,
    modelNamespace: draft.modelSummary.modelNamespace,
    decisionCount: draft.modelSummary.decisionNames.length,
    inputDataCount: draft.modelSummary.inputDataNames.length,
    xmlSizeBytes: draft.xmlSizeBytes,
    draftVersion: draft.version,
  };
}

export function formatChecksumShort(checksum: string): string {
  const trimmed = checksum.trim();
  if (trimmed.length <= 16) {
    return trimmed;
  }
  return `${trimmed.slice(0, 12)}…${trimmed.slice(-4)}`;
}

export function formatXmlSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes < 0) {
    return '0 B';
  }
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  return `${(bytes / 1024).toFixed(1)} KB (${bytes} bytes)`;
}

export function generateKieIdempotencyKey(): string {
  const randomUuid = globalThis.crypto?.randomUUID?.();
  if (randomUuid) {
    return randomUuid;
  }
  return `kie-pub-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}
