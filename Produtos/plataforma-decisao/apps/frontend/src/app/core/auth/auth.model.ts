export const PLATFORM_ROLES = ['VIEWER', 'AUTHOR', 'APPROVER', 'OPERATOR', 'ADMIN'] as const;

export type PlatformRole = (typeof PLATFORM_ROLES)[number];

export interface AuthConfigResponse {
  readonly securityEnabled: boolean;
  readonly issuerUri: string | null;
  readonly clientId: string | null;
}

export interface ActorPrincipal {
  readonly actorId: string;
  readonly displayName: string;
  readonly roles: readonly PlatformRole[];
}
