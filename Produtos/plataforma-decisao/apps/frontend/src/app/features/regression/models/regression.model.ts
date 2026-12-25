export type RegressionEngineType = 'NATIVE' | 'APACHE_KIE_DMN';

export interface TestScenarioDto {
  readonly id: string;
  readonly engineType: RegressionEngineType;
  readonly engineKey: string;
  readonly name: string;
  readonly description: string | null;
  readonly input: Readonly<Record<string, unknown>>;
  readonly expectedOutput: Readonly<Record<string, unknown>>;
  readonly expectedMatched: boolean | null;
  readonly enabled: boolean;
  readonly sourceFormat: string;
  readonly version: number;
  readonly createdBy: string | null;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface SaveTestScenarioRequest {
  readonly name: string;
  readonly description: string | null;
  readonly input: Readonly<Record<string, unknown>>;
  readonly expectedOutput: Readonly<Record<string, unknown>>;
  readonly expectedMatched: boolean | null;
  readonly enabled: boolean;
  readonly version?: number | null;
}

export interface TestScenarioRunResultDto {
  readonly scenarioId: string;
  readonly scenarioName: string;
  readonly passed: boolean;
  readonly actualMatched: boolean | null;
  readonly expectedOutput: Readonly<Record<string, unknown>>;
  readonly actualOutput: Readonly<Record<string, unknown>>;
  readonly fieldDiffs: Readonly<Record<string, string>>;
  readonly errorMessage: string | null;
}

export interface TestSuiteRunDto {
  readonly id: string;
  readonly engineType: RegressionEngineType;
  readonly engineKey: string;
  readonly target: 'DRAFT' | 'PUBLISHED';
  readonly targetVersion: number | null;
  readonly targetChecksumSha256: string;
  readonly status: 'PASSED' | 'FAILED';
  readonly totalScenarios: number;
  readonly passedCount: number;
  readonly failedCount: number;
  readonly durationMs: number;
  readonly results: readonly TestScenarioRunResultDto[];
  readonly executedBy: string | null;
  readonly executedAt: string;
}

export interface ImportScenariosResultDto {
  readonly importedCount: number;
  readonly skippedCount: number;
  readonly errors: readonly string[];
}
