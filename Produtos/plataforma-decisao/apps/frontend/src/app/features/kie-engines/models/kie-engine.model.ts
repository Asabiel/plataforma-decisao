import {
  AuditPolicyDto,
  ConnectorBindingDto,
  DriftPolicyDto,
  ENGINE_KEY_PATTERN,
  EnginePoliciesDto,
  GovernancePolicyDto,
  PagedResponse,
  RegressionGatePolicyDto,
  StaticAnalysisPolicyDto,
} from '../../engines/models/engine.model';

export { ENGINE_KEY_PATTERN };
export type {
  AuditPolicyDto,
  ConnectorBindingDto,
  DriftPolicyDto,
  EnginePoliciesDto,
  GovernancePolicyDto,
  PagedResponse,
  RegressionGatePolicyDto,
  StaticAnalysisPolicyDto,
};

export type KieEngineType = 'APACHE_KIE_DMN';

export const MODEL_NAMESPACE_PATTERN = /^(https?:\/\/[^\s/$.?#].\S*|urn:\S+)$/i;

export const KIE_ENGINE_LIMITS = {
  minKeyLength: 3,
  maxKeyLength: 64,
  minNameLength: 3,
  maxNameLength: 100,
  maxDescriptionLength: 500,
  maxNamespaceLength: 255,
  minModelNameLength: 1,
  maxModelNameLength: 120,
  defaultPageSize: 20,
} as const;

export interface CreateKieEngineRequest {
  readonly engineKey: string;
  readonly name: string;
  readonly description: string | null;
  readonly modelNamespace: string;
  readonly modelName: string;
}

export interface UpdateKieEngineRequest {
  readonly name: string;
  readonly description: string | null;
  readonly modelNamespace: string;
  readonly modelName: string;
  readonly version: number;
  readonly staticAnalysisPolicy?: StaticAnalysisPolicyDto;
  readonly regressionGatePolicy?: RegressionGatePolicyDto;
  readonly governancePolicy?: GovernancePolicyDto;
  readonly auditPolicy?: AuditPolicyDto;
  readonly driftPolicy?: DriftPolicyDto;
}

export interface KieEngineResponse {
  readonly id: string;
  readonly engineKey: string;
  readonly engineType: KieEngineType;
  readonly name: string;
  readonly description: string | null;
  readonly modelNamespace: string;
  readonly modelName: string;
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

export interface KieEngineSummaryResponse {
  readonly id: string;
  readonly engineKey: string;
  readonly engineType: KieEngineType;
  readonly name: string;
  readonly description: string | null;
  readonly modelNamespace: string;
  readonly modelName: string;
  readonly latestPublishedVersion: number | null;
  readonly version: number;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface ListKieEnginesParams {
  readonly page?: number;
  readonly size?: number;
  readonly sort?: string;
  readonly search?: string;
}
