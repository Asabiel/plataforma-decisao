export type ConnectorHttpMethod = 'GET' | 'POST';
export type ConnectorAuthType = 'NONE' | 'BEARER_ENV' | 'API_KEY_HEADER_ENV';
export type FallbackPolicy = 'FAIL_OPEN_DEFAULT' | 'FAIL_CLOSED';

export interface ConnectorDto {
  readonly id: string;
  readonly connectorKey: string;
  readonly name: string;
  readonly baseUrl: string;
  readonly pathTemplate: string;
  readonly httpMethod: ConnectorHttpMethod;
  readonly authType: ConnectorAuthType;
  readonly secretEnvVarName: string | null;
  readonly timeoutMs: number;
  readonly cacheTtlSeconds: number;
  readonly fallbackPolicy: FallbackPolicy;
  readonly defaultValues: Record<string, unknown>;
  readonly requestMapping: Record<string, string>;
  readonly responseMapping: Record<string, string>;
  readonly configVersion: number;
  readonly dispatchStatus: string;
  readonly version: number;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface UpsertConnectorRequest {
  readonly connectorKey: string;
  readonly name: string;
  readonly baseUrl: string;
  readonly pathTemplate: string;
  readonly httpMethod: ConnectorHttpMethod;
  readonly authType: ConnectorAuthType;
  readonly secretEnvVarName: string | null;
  readonly timeoutMs: number;
  readonly cacheTtlSeconds: number;
  readonly fallbackPolicy: FallbackPolicy;
  readonly defaultValues: Record<string, unknown>;
  readonly requestMapping: Record<string, string>;
  readonly responseMapping: Record<string, string>;
  readonly version?: number;
}

export interface ConnectorTestResultDto {
  readonly status: string;
  readonly latencyMs: number;
  readonly httpStatus: number;
  readonly mappedOutput: Record<string, unknown>;
  readonly warning: string | null;
}
