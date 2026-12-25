import { StaticAnalysisSummaryDto } from '../../versions/models/version.model';

export type ChangeRequestType =
  | 'PUBLISH_NATIVE'
  | 'PUBLISH_KIE_DMN'
  | 'ROLLBACK_NATIVE'
  | 'ROLLBACK_KIE_DMN';

export type ChangeRequestStatus =
  | 'PENDING_APPROVAL'
  | 'EXECUTED'
  | 'REJECTED'
  | 'CANCELLED'
  | 'FAILED';

export interface ChangeRequestDto {
  readonly id: string;
  readonly engineType: 'NATIVE' | 'APACHE_KIE_DMN';
  readonly engineKey: string;
  readonly type: ChangeRequestType;
  readonly status: ChangeRequestStatus;
  readonly requesterId: string;
  readonly requesterName: string;
  readonly approverId: string | null;
  readonly approverName: string | null;
  readonly targetDraftVersion: number | null;
  readonly targetChecksumSha256: string | null;
  readonly targetRollbackVersion: number | null;
  readonly payloadSnapshot: Readonly<Record<string, unknown>>;
  readonly staticAnalysisSummary: StaticAnalysisSummaryDto | null;
  readonly regressionRunId: string | null;
  readonly reason: string | null;
  readonly decisionComment: string | null;
  readonly resultVersionNumber: number | null;
  readonly failureReason: string | null;
  readonly version: number;
  readonly createdAt: string;
  readonly decidedAt: string | null;
}

export function isSelfApproval(request: ChangeRequestDto, currentActorId: string | null | undefined): boolean {
  if (!currentActorId) {
    return false;
  }
  return request.requesterId.trim().toLowerCase() === currentActorId.trim().toLowerCase();
}
