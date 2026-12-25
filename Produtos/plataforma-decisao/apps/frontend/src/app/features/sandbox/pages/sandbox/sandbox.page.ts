import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { InputFieldDto } from '../../../engines/models/engine.model';
import { RegressionApiService } from '../../../regression/data/regression-api.service';
import { SandboxStore } from '../../data/sandbox.store';
import {
  SandboxInputMode,
  SimulationTarget,
  buildInitialFormValues,
  formatPayloadToFormValues,
  serializeFormToPayload,
  tryParseJsonInput,
} from '../../models/sandbox.model';
import { SimulationResultPanelComponent } from '../../ui/simulation-result-panel/simulation-result-panel.component';
import { CounterfactualPanelComponent } from '../../../ai-assistant/counterfactual-panel.component';

@Component({
  selector: 'app-sandbox-page',
  standalone: true,
  imports: [RouterLink, ProblemDetailAlertComponent, SimulationResultPanelComponent, CounterfactualPanelComponent],
  templateUrl: './sandbox.page.html',
  styleUrl: './sandbox.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SandboxPageComponent {
  readonly engineKey = input.required<string>();

  protected readonly store = inject(SandboxStore);
  private readonly route = inject(ActivatedRoute);
  private readonly regressionApi = inject(RegressionApiService);

  protected readonly savingScenario = signal(false);
  protected readonly savedScenarioFeedback = signal<string | null>(null);
  protected readonly showCounterfactual = signal(false);

  protected readonly currentInputPayload = computed<Record<string, unknown>>(() => {
    const parsedJson = tryParseJsonInput(this.jsonText());
    return this.store.inputMode() === 'JSON'
      ? (parsedJson.ok ? parsedJson.value : {})
      : serializeFormToPayload(this.formValues(), this.inputFields());
  });

  protected async onSaveAsScenario(): Promise<void> {
    const res = this.store.result();
    if (!res) {
      return;
    }
    this.savingScenario.set(true);
    this.savedScenarioFeedback.set(null);
    try {
      const parsedJson = tryParseJsonInput(this.jsonText());
      const inputPayload = this.store.inputMode() === 'JSON'
        ? (parsedJson.ok ? parsedJson.value : {})
        : serializeFormToPayload(this.formValues(), this.inputFields());
      const name = `Sandbox ${new Date().toISOString().slice(0, 19).replace('T', ' ')}`;
      await firstValueFrom(this.regressionApi.create('NATIVE', this.engineKey(), {
        name,
        description: 'Salvo a partir do Sandbox',
        input: inputPayload,
        expectedOutput: res.output,
        expectedMatched: res.matched,
        enabled: true,
      }));
      this.savedScenarioFeedback.set(`Cenário "${name}" salvo na suíte de regressão.`);
    } catch (err) {
      const detail = (err as { error?: { detail?: string } })?.error?.detail;
      this.savedScenarioFeedback.set(detail ?? 'Erro ao salvar cenário na suíte de regressão.');
    } finally {
      this.savingScenario.set(false);
    }
  }

  protected readonly formValues = signal<Readonly<Record<string, string>>>({});
  protected readonly jsonText = signal<string>('{}');
  protected readonly jsonSyntaxError = signal<string | null>(null);

  protected readonly inputFields = computed<readonly InputFieldDto[]>(
    () => this.store.engine()?.inputFields ?? []
  );

  protected readonly liveAnnouncement = computed(() => {
    if (this.store.running()) {
      return 'Executando simulação no Sandbox...';
    }
    const res = this.store.result();
    if (!res) {
      return '';
    }
    if (res.fallbackApplied) {
      return `Simulação concluída: fallback aplicado (${res.appliedRuleId ?? 'fallback'}).`;
    }
    if (res.matched) {
      return `Simulação concluída: regra ${res.appliedRuleId ?? ''} aplicada.`;
    }
    return 'Simulação concluída: nenhuma regra casou; saída padrão retornada.';
  });

  constructor() {
    effect(() => {
      const key = this.engineKey();
      untracked(() => {
        if (key) {
          void this.initializePage(key);
        }
      });
    });
  }

  protected onTargetChange(rawTarget: string): void {
    const next: SimulationTarget = rawTarget === 'PUBLISHED' ? 'PUBLISHED' : 'DRAFT';
    this.store.setTarget(next);
  }

  protected onVersionNumberInput(rawVersion: string): void {
    const trimmed = rawVersion.trim();
    if (trimmed.length === 0) {
      this.store.setVersionNumber(null);
      return;
    }
    const parsed = Number.parseInt(trimmed, 10);
    this.store.setVersionNumber(Number.isFinite(parsed) && parsed > 0 ? parsed : null);
  }

  protected switchMode(nextMode: SandboxInputMode): void {
    if (nextMode === this.store.inputMode()) {
      return;
    }
    const fields = this.inputFields();

    if (nextMode === 'JSON') {
      const payload = serializeFormToPayload(this.formValues(), fields);
      this.jsonText.set(JSON.stringify(payload, null, 2));
      this.jsonSyntaxError.set(null);
      this.store.setInputMode('JSON');
      return;
    }

    const parsed = tryParseJsonInput(this.jsonText());
    if (!parsed.ok) {
      this.jsonSyntaxError.set(parsed.error);
      return;
    }
    this.jsonSyntaxError.set(null);
    this.formValues.set(formatPayloadToFormValues(parsed.value, fields));
    this.store.setInputMode('FORM');
  }

  protected updateFormField(fieldName: string, rawValue: string): void {
    this.formValues.update((current) => ({
      ...current,
      [fieldName]: rawValue,
    }));
  }

  protected onJsonTextInput(rawJson: string): void {
    this.jsonText.set(rawJson);
    const parsed = tryParseJsonInput(rawJson);
    this.jsonSyntaxError.set(parsed.ok ? null : parsed.error);
  }

  protected async onSimulate(): Promise<void> {
    if (!this.store.canSimulate()) {
      return;
    }

    const key = this.engineKey();
    let payload: Record<string, unknown>;

    if (this.store.inputMode() === 'JSON') {
      const parsed = tryParseJsonInput(this.jsonText());
      if (!parsed.ok) {
        this.jsonSyntaxError.set(parsed.error);
        return;
      }
      this.jsonSyntaxError.set(null);
      payload = parsed.value;
    } else {
      this.jsonSyntaxError.set(null);
      payload = serializeFormToPayload(this.formValues(), this.inputFields());
      this.jsonText.set(JSON.stringify(payload, null, 2));
    }

    await this.store.simulate(key, payload);
  }

  private async initializePage(engineKey: string): Promise<void> {
    const queryMap = this.route.snapshot.queryParamMap;
    const rawTarget = queryMap.get('target');
    const initialTarget: SimulationTarget = rawTarget === 'PUBLISHED' ? 'PUBLISHED' : 'DRAFT';
    const rawVersion = queryMap.get('version');
    const parsedVer = rawVersion ? Number.parseInt(rawVersion, 10) : Number.NaN;
    const initialVersion =
      initialTarget === 'PUBLISHED' && Number.isInteger(parsedVer) && parsedVer > 0
        ? parsedVer
        : null;

    await this.store.loadEngine(engineKey, initialTarget, initialVersion);
    const engine = this.store.engine();
    if (engine) {
      const initialForm = buildInitialFormValues(engine.inputFields);
      this.formValues.set(initialForm);
      const initialPayload = serializeFormToPayload(initialForm, engine.inputFields);
      this.jsonText.set(JSON.stringify(initialPayload, null, 2));
    } else {
      this.formValues.set({});
      this.jsonText.set('{}');
    }
    this.jsonSyntaxError.set(null);
  }
}
