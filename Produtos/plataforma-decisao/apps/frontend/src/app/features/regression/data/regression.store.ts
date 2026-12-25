import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  ImportScenariosResultDto,
  RegressionEngineType,
  SaveTestScenarioRequest,
  TestScenarioDto,
  TestSuiteRunDto,
} from '../models/regression.model';
import { RegressionApiService } from './regression-api.service';

@Injectable()
export class RegressionStore {
  private readonly api = inject(RegressionApiService);

  readonly scenarios = signal<readonly TestScenarioDto[]>([]);
  readonly runs = signal<readonly TestSuiteRunDto[]>([]);
  readonly latestRun = signal<TestSuiteRunDto | null>(null);
  readonly loading = signal(false);
  readonly running = signal(false);
  readonly error = signal<string | null>(null);
  readonly importResult = signal<ImportScenariosResultDto | null>(null);

  async load(engineType: RegressionEngineType, engineKey: string): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const [scenariosPage, runsPage] = await Promise.all([
        firstValueFrom(this.api.list(engineType, engineKey)),
        firstValueFrom(this.api.listRuns(engineType, engineKey, 0, 10)),
      ]);
      this.scenarios.set(scenariosPage.items);
      this.runs.set(runsPage.items);
      this.latestRun.set(runsPage.items[0] ?? null);
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao carregar cenários de regressão.'));
    } finally {
      this.loading.set(false);
    }
  }

  async create(engineType: RegressionEngineType, engineKey: string, req: SaveTestScenarioRequest): Promise<boolean> {
    this.error.set(null);
    try {
      await firstValueFrom(this.api.create(engineType, engineKey, req));
      await this.load(engineType, engineKey);
      return true;
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao criar cenário de teste.'));
      return false;
    }
  }

  async remove(engineType: RegressionEngineType, engineKey: string, id: string): Promise<void> {
    this.error.set(null);
    try {
      await firstValueFrom(this.api.remove(engineType, engineKey, id));
      await this.load(engineType, engineKey);
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao excluir cenário.'));
    }
  }

  async importFile(engineType: RegressionEngineType, engineKey: string, file: File): Promise<void> {
    this.error.set(null);
    this.importResult.set(null);
    try {
      const res = await firstValueFrom(this.api.importFile(engineType, engineKey, file));
      this.importResult.set(res);
      await this.load(engineType, engineKey);
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao importar arquivo de cenários.'));
    }
  }

  async runSuite(engineType: RegressionEngineType, engineKey: string, target: 'DRAFT' | 'PUBLISHED'): Promise<void> {
    this.running.set(true);
    this.error.set(null);
    try {
      const result = await firstValueFrom(this.api.run(engineType, engineKey, target));
      this.latestRun.set(result);
      this.runs.update((prev) => [result, ...prev]);
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao executar suíte de regressão.'));
    } finally {
      this.running.set(false);
    }
  }

  exportUrl(engineType: RegressionEngineType, engineKey: string, format: 'json' | 'csv'): string {
    return this.api.exportUrl(engineType, engineKey, format);
  }
}

function extractMessage(err: unknown, fallback: string): string {
  if (err && typeof err === 'object') {
    const e = err as { error?: { detail?: string; title?: string }; message?: string };
    return e.error?.detail ?? e.error?.title ?? e.message ?? fallback;
  }
  return fallback;
}
