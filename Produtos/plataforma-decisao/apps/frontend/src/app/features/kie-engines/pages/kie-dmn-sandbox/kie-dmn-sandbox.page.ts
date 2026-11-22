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
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { KieDmnSandboxStore } from '../../data/kie-dmn-sandbox.store';
import {
  KieSandboxInputMode,
  KieSimulationTarget,
  buildDefaultInputMap,
  formatPayloadToInputMap,
  parseJsonObjectPayload,
  serializeFormInputsToPayload,
} from '../../models/kie-dmn-sandbox.model';
import { KieDmnSimulationResultPanelComponent } from '../../ui/kie-dmn-simulation-result-panel/kie-dmn-simulation-result-panel.component';

@Component({
  selector: 'app-kie-dmn-sandbox-page',
  standalone: true,
  imports: [RouterLink, ProblemDetailAlertComponent, KieDmnSimulationResultPanelComponent],
  templateUrl: './kie-dmn-sandbox.page.html',
  styleUrl: './kie-dmn-sandbox.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieDmnSandboxPageComponent {
  readonly engineKey = input.required<string>();

  protected readonly store = inject(KieDmnSandboxStore);
  private readonly route = inject(ActivatedRoute);

  protected readonly formValues = signal<Readonly<Record<string, string>>>({});
  protected readonly jsonText = signal<string>('{}');
  protected readonly jsonSyntaxError = signal<string | null>(null);
  protected readonly selectedDecisions = signal<readonly string[]>([]);

  protected readonly inputDataNames = computed<readonly string[]>(
    () => this.store.draft()?.modelSummary.inputDataNames ?? []
  );
  protected readonly availableDecisions = computed<readonly string[]>(
    () => this.store.draft()?.modelSummary.decisionNames ?? []
  );

  protected readonly liveAnnouncement = computed(() => {
    if (this.store.simulating()) {
      return 'Executando simulação DMN no Sandbox...';
    }
    const res = this.store.result();
    if (!res) {
      return '';
    }
    return `Simulação DMN concluída: ${res.decisions.length} decisão(ões) avaliada(s)${
      res.hasErrors ? ' com alertas FEEL.' : ' sem erros.'
    }`;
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
    const next: KieSimulationTarget = rawTarget === 'PUBLISHED' ? 'PUBLISHED' : 'DRAFT';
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

  protected switchMode(nextMode: KieSandboxInputMode): void {
    if (nextMode === this.store.inputMode()) {
      return;
    }

    const inputs = this.inputDataNames();
    if (nextMode === 'JSON') {
      const payload = serializeFormInputsToPayload(this.formValues(), inputs);
      this.jsonText.set(JSON.stringify(payload, null, 2));
      this.jsonSyntaxError.set(null);
      this.store.setInputMode('JSON');
      return;
    }

    const parsed = parseJsonObjectPayload(this.jsonText());
    if (!parsed.ok) {
      this.jsonSyntaxError.set(parsed.error);
      return;
    }
    this.jsonSyntaxError.set(null);
    this.formValues.set(formatPayloadToInputMap(parsed.value, inputs));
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
    const parsed = parseJsonObjectPayload(rawJson);
    this.jsonSyntaxError.set(parsed.ok ? null : parsed.error);
  }

  protected isDecisionSelected(decisionName: string): boolean {
    return this.selectedDecisions().includes(decisionName);
  }

  protected toggleDecision(decisionName: string, checked: boolean): void {
    this.selectedDecisions.update((current) => {
      if (checked) {
        return current.includes(decisionName) ? current : [...current, decisionName];
      }
      return current.filter((item) => item !== decisionName);
    });
  }

  protected async onSimulate(): Promise<void> {
    if (!this.store.canSimulate()) {
      return;
    }

    const key = this.engineKey();
    let payload: Record<string, unknown>;

    if (this.store.inputMode() === 'JSON') {
      const parsed = parseJsonObjectPayload(this.jsonText());
      if (!parsed.ok) {
        this.jsonSyntaxError.set(parsed.error);
        return;
      }
      this.jsonSyntaxError.set(null);
      payload = parsed.value;
    } else {
      this.jsonSyntaxError.set(null);
      payload = serializeFormInputsToPayload(this.formValues(), this.inputDataNames());
      this.jsonText.set(JSON.stringify(payload, null, 2));
    }

    const target = this.store.target();
    await this.store.simulate(key, {
      target,
      versionNumber: target === 'PUBLISHED' ? this.store.versionNumber() : null,
      input: payload,
      decisionNames: this.selectedDecisions(),
    });
  }

  private async initializePage(engineKey: string): Promise<void> {
    const queryMap = this.route.snapshot.queryParamMap;
    const rawTarget = queryMap.get('target');
    const initialTarget: KieSimulationTarget = rawTarget === 'PUBLISHED' ? 'PUBLISHED' : 'DRAFT';
    const rawVersion = queryMap.get('version');
    const parsedVer = rawVersion ? Number.parseInt(rawVersion, 10) : Number.NaN;
    const initialVersion =
      initialTarget === 'PUBLISHED' && Number.isInteger(parsedVer) && parsedVer > 0 ? parsedVer : null;

    await this.store.loadContext(engineKey, initialTarget, initialVersion);
    const defaults = buildDefaultInputMap(this.inputDataNames());
    this.formValues.set(defaults);
    this.jsonText.set(JSON.stringify({}, null, 2));
    this.jsonSyntaxError.set(null);
    this.selectedDecisions.set([]);
  }
}
