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
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import {
  StaticAnalysisPanelComponent,
  StaticAnalysisReportResponse,
} from '../../../../shared/ui/static-analysis-panel/static-analysis-panel.component';
import { RulesDraftApiService } from '../../data/rules-draft-api.service';
import {
  EngineResponse,
  FieldType,
  InputFieldDto,
  OutputFieldDto,
} from '../../../engines/models/engine.model';
import { RuleDraftStore } from '../../data/rule-draft.store';
import {
  ConditionOperator,
  DecisionRuleDto,
  HitPolicy,
  RuleConditionDto,
  RuleDraftResponse,
  SaveRuleDraftRequest,
  allowedOperatorsForType,
  formatTypedValue,
  parseTypedValue,
  resolveInputFieldType,
} from '../../models/rule-draft.model';
import { HitPolicySelectorComponent } from '../../ui/hit-policy-selector/hit-policy-selector.component';
import { AiDraftSuggestion } from '../../../ai-assistant/ai-assistant-api.service';
import { AiDraftDrawerComponent } from '../../../ai-assistant/ai-draft-drawer.component';

export interface EditableConditionRow {
  readonly uid: string;
  readonly field: string;
  readonly operator: ConditionOperator;
  readonly rawValue: string;
}

export interface EditableRuleRow {
  readonly uid: string;
  readonly id: string;
  readonly priority: number;
  readonly description: string;
  readonly enabled: boolean;
  readonly conditions: readonly EditableConditionRow[];
  readonly outputs: Readonly<Record<string, string>>;
}

@Component({
  selector: 'app-decision-table-editor-page',
  standalone: true,
  imports: [RouterLink, ProblemDetailAlertComponent, HitPolicySelectorComponent, StaticAnalysisPanelComponent, AiDraftDrawerComponent],
  templateUrl: './decision-table-editor.page.html',
  styleUrl: './decision-table-editor.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DecisionTableEditorPageComponent {
  readonly engineKey = input.required<string>();

  protected readonly store = inject(RuleDraftStore);
  private readonly draftApi = inject(RulesDraftApiService);

  protected readonly analyzing = signal(false);
  protected readonly analysisReport = signal<StaticAnalysisReportResponse | null>(null);
  protected readonly showAiDrawer = signal(false);

  protected onApplyAiDraft(suggestion: AiDraftSuggestion): void {
    const raw = suggestion.suggestedNativeRules;
    if (!raw) {
      return;
    }
    const candidate = raw as Partial<RuleDraftResponse>;
    this.applyDraftToEditor({
      id: this.store.draft()?.id ?? 'ai-draft',
      engineKey: this.engineKey(),
      ruleType: 'DECISION_TABLE',
      hitPolicy: candidate.hitPolicy ?? this.hitPolicy(),
      rules: candidate.rules ?? [],
      defaultOutput: candidate.defaultOutput ?? {},
      basedOnVersion: this.store.draft()?.basedOnVersion ?? null,
      version: this.editingVersion() ?? 0,
      updatedBy: 'ai-draft',
      createdAt: this.store.draft()?.createdAt ?? new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    });
    this.store.markDirty();
    this.showAiDrawer.set(false);
  }

  protected async onAnalyzeRules(): Promise<void> {
    this.analyzing.set(true);
    try {
      const report = await firstValueFrom(this.draftApi.analyzeDraft(this.engineKey(), null));
      this.analysisReport.set(report);
    } finally {
      this.analyzing.set(false);
    }
  }

  protected readonly hitPolicy = signal<HitPolicy>('PRIORITY');
  protected readonly editingVersion = signal<number | null>(null);
  protected readonly rules = signal<readonly EditableRuleRow[]>([]);
  protected readonly defaultOutputs = signal<Readonly<Record<string, string>>>({});

  private nextUid = 1;

  protected readonly inputFields = computed<readonly InputFieldDto[]>(
    () => this.store.engine()?.inputFields ?? []
  );

  protected readonly outputFields = computed<readonly OutputFieldDto[]>(
    () => this.store.engine()?.outputFields ?? []
  );

  protected readonly fallbackCount = computed(
    () => this.rules().filter((rule) => rule.conditions.length === 0).length
  );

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

  protected onStartNewTable(): void {
    const engine = this.store.engine();
    if (!engine) {
      return;
    }
    this.store.startNewDraft();
    this.editingVersion.set(null);
    this.hitPolicy.set('PRIORITY');
    this.defaultOutputs.set(this.createInitialOutputsMap(engine.outputFields));
    this.rules.set([this.createDefaultRule(engine, 1)]);
  }

  protected onHitPolicyChange(nextPolicy: HitPolicy): void {
    this.hitPolicy.set(nextPolicy);
    this.store.markDirty();
  }

  protected addRule(): void {
    const engine = this.store.engine();
    if (!engine) {
      return;
    }
    const nextNumber = this.rules().length + 1;
    this.rules.update((current) => [...current, this.createDefaultRule(engine, nextNumber)]);
    this.store.markDirty();
  }

  protected removeRule(index: number): void {
    this.rules.update((current) => current.filter((_, idx) => idx !== index));
    this.store.markDirty();
  }

  protected moveRuleUp(index: number): void {
    if (index <= 0) {
      return;
    }
    this.rules.update((current) => {
      const copy = [...current];
      const temp = copy[index - 1];
      copy[index - 1] = copy[index];
      copy[index] = temp;
      return copy;
    });
    this.store.markDirty();
  }

  protected moveRuleDown(index: number): void {
    const current = this.rules();
    if (index < 0 || index + 1 >= current.length) {
      return;
    }
    this.rules.update((rows) => {
      const copy = [...rows];
      const temp = copy[index + 1];
      copy[index + 1] = copy[index];
      copy[index] = temp;
      return copy;
    });
    this.store.markDirty();
  }

  protected updateRuleId(index: number, value: string): void {
    this.updateRuleAt(index, (rule) => ({ ...rule, id: value }));
  }

  protected updateRulePriority(index: number, rawValue: string): void {
    const parsed = Number.parseInt(rawValue, 10);
    const priority = Number.isNaN(parsed) ? 0 : parsed;
    this.updateRuleAt(index, (rule) => ({ ...rule, priority }));
  }

  protected updateRuleDescription(index: number, value: string): void {
    this.updateRuleAt(index, (rule) => ({ ...rule, description: value }));
  }

  protected updateRuleEnabled(index: number, enabled: boolean): void {
    this.updateRuleAt(index, (rule) => ({ ...rule, enabled }));
  }

  protected addCondition(ruleIndex: number): void {
    const firstInput = this.inputFields()[0];
    const fieldName = firstInput?.name ?? '';
    const fieldType = firstInput?.type ?? 'STRING';
    const defaultOperator = allowedOperatorsForType(fieldType)[0];
    const defaultVal = fieldType === 'BOOLEAN' ? 'true' : '';

    this.updateRuleAt(ruleIndex, (rule) => ({
      ...rule,
      conditions: [
        ...rule.conditions,
        {
          uid: this.allocateUid('cond'),
          field: fieldName,
          operator: defaultOperator,
          rawValue: defaultVal,
        },
      ],
    }));
  }

  protected removeCondition(ruleIndex: number, condIndex: number): void {
    this.updateRuleAt(ruleIndex, (rule) => ({
      ...rule,
      conditions: rule.conditions.filter((_, idx) => idx !== condIndex),
    }));
  }

  protected updateConditionField(ruleIndex: number, condIndex: number, fieldName: string): void {
    const fieldType = resolveInputFieldType(fieldName, this.inputFields());
    const allowed = allowedOperatorsForType(fieldType);

    this.updateRuleAt(ruleIndex, (rule) => ({
      ...rule,
      conditions: rule.conditions.map((cond, idx) => {
        if (idx !== condIndex) {
          return cond;
        }
        const nextOperator = allowed.includes(cond.operator) ? cond.operator : allowed[0];
        const nextRawValue =
          fieldType === 'BOOLEAN' && cond.rawValue !== 'true' && cond.rawValue !== 'false'
            ? 'true'
            : cond.rawValue;
        return {
          ...cond,
          field: fieldName,
          operator: nextOperator,
          rawValue: nextRawValue,
        };
      }),
    }));
  }

  protected updateConditionOperator(
    ruleIndex: number,
    condIndex: number,
    operator: string
  ): void {
    this.updateRuleAt(ruleIndex, (rule) => ({
      ...rule,
      conditions: rule.conditions.map((cond, idx) =>
        idx === condIndex ? { ...cond, operator: operator as ConditionOperator } : cond
      ),
    }));
  }

  protected updateConditionValue(ruleIndex: number, condIndex: number, rawValue: string): void {
    this.updateRuleAt(ruleIndex, (rule) => ({
      ...rule,
      conditions: rule.conditions.map((cond, idx) =>
        idx === condIndex ? { ...cond, rawValue } : cond
      ),
    }));
  }

  protected updateRuleOutput(ruleIndex: number, outputName: string, rawValue: string): void {
    this.updateRuleAt(ruleIndex, (rule) => ({
      ...rule,
      outputs: {
        ...rule.outputs,
        [outputName]: rawValue,
      },
    }));
  }

  protected updateDefaultOutput(outputName: string, rawValue: string): void {
    this.defaultOutputs.update((current) => ({
      ...current,
      [outputName]: rawValue,
    }));
    this.store.markDirty();
  }

  protected operatorsForField(fieldName: string): readonly ConditionOperator[] {
    const fieldType = resolveInputFieldType(fieldName, this.inputFields());
    return allowedOperatorsForType(fieldType);
  }

  protected isBooleanInputField(fieldName: string): boolean {
    return resolveInputFieldType(fieldName, this.inputFields()) === 'BOOLEAN';
  }

  protected async onSave(): Promise<void> {
    const key = this.engineKey();
    const payload = this.buildSavePayload();
    const saved = await this.store.saveDraft(key, payload);
    if (saved) {
      this.applyDraftToEditor(saved);
    }
  }

  private async initializePage(engineKey: string): Promise<void> {
    await this.store.loadEngineAndDraft(engineKey);
    const loadedDraft = this.store.draft();
    if (loadedDraft) {
      this.applyDraftToEditor(loadedDraft);
    } else {
      this.editingVersion.set(null);
      this.rules.set([]);
      this.defaultOutputs.set({});
    }
  }

  private applyDraftToEditor(draft: RuleDraftResponse): void {
    const engine = this.store.engine();
    const outDefs = engine?.outputFields ?? [];

    this.hitPolicy.set(draft.hitPolicy);
    this.editingVersion.set(draft.version);

    const defMap: Record<string, string> = {};
    for (const outDef of outDefs) {
      const val = draft.defaultOutput?.[outDef.name];
      defMap[outDef.name] = val !== undefined ? formatTypedValue(val) : '';
    }
    this.defaultOutputs.set(defMap);

    const mappedRules: EditableRuleRow[] = draft.rules.map((rule) => {
      const outMap: Record<string, string> = {};
      for (const outDef of outDefs) {
        const val = rule.outputs?.[outDef.name];
        outMap[outDef.name] = val !== undefined ? formatTypedValue(val) : '';
      }
      return {
        uid: this.allocateUid('rule'),
        id: rule.id,
        priority: rule.priority,
        description: rule.description ?? '',
        enabled: rule.enabled,
        conditions: rule.conditions.map((cond) => ({
          uid: this.allocateUid('cond'),
          field: cond.field,
          operator: cond.operator,
          rawValue: formatTypedValue(cond.value),
        })),
        outputs: outMap,
      };
    });

    this.rules.set(mappedRules);
  }

  private buildSavePayload(): SaveRuleDraftRequest {
    const inDefs = this.inputFields();
    const outDefs = this.outputFields();

    const rulesDto: DecisionRuleDto[] = this.rules().map((rule, index) => {
      const conditionsDto: RuleConditionDto[] = rule.conditions.map((cond) => {
        const fieldType = resolveInputFieldType(cond.field, inDefs);
        return {
          field: cond.field,
          operator: cond.operator,
          value: parseTypedValue(cond.rawValue, fieldType, cond.operator),
        };
      });

      return {
        id: rule.id.trim(),
        order: index,
        priority: rule.priority,
        description: rule.description.trim().length > 0 ? rule.description.trim() : null,
        enabled: rule.enabled,
        conditions: conditionsDto,
        outputs: this.serializeOutputsMap(rule.outputs, outDefs),
      };
    });

    return {
      ruleType: 'DECISION_TABLE',
      hitPolicy: this.hitPolicy(),
      rules: rulesDto,
      defaultOutput: this.serializeOutputsMap(this.defaultOutputs(), outDefs),
      version: this.editingVersion(),
    };
  }

  private serializeOutputsMap(
    rawMap: Readonly<Record<string, string>>,
    outDefs: readonly OutputFieldDto[]
  ): Readonly<Record<string, unknown>> {
    const serialized: Record<string, unknown> = {};
    for (const outDef of outDefs) {
      const rawVal = (rawMap[outDef.name] ?? '').trim();
      if (rawVal.length > 0) {
        serialized[outDef.name] = parseTypedValue(rawVal, outDef.type);
      }
    }
    return serialized;
  }

  private createDefaultRule(engine: EngineResponse, sequenceNumber: number): EditableRuleRow {
    const firstInput = engine.inputFields[0];
    const initialConditions: EditableConditionRow[] = firstInput
      ? [
          {
            uid: this.allocateUid('cond'),
            field: firstInput.name,
            operator: allowedOperatorsForType(firstInput.type)[0],
            rawValue: this.defaultStringForType(firstInput.type),
          },
        ]
      : [];

    return {
      uid: this.allocateUid('rule'),
      id: `regra-${sequenceNumber}`,
      priority: 100,
      description: '',
      enabled: true,
      conditions: initialConditions,
      outputs: this.createInitialOutputsMap(engine.outputFields),
    };
  }

  private createInitialOutputsMap(
    outputFields: readonly OutputFieldDto[]
  ): Readonly<Record<string, string>> {
    const map: Record<string, string> = {};
    for (const field of outputFields) {
      map[field.name] = this.defaultStringForType(field.type);
    }
    return map;
  }

  private defaultStringForType(fieldType: FieldType): string {
    switch (fieldType) {
      case 'BOOLEAN':
        return 'false';
      case 'NUMBER':
        return '0';
      case 'LIST':
        return '';
      case 'STRING':
        return 'PADRAO';
    }
  }

  private updateRuleAt(
    index: number,
    updater: (rule: EditableRuleRow) => EditableRuleRow
  ): void {
    this.rules.update((current) =>
      current.map((rule, idx) => (idx === index ? updater(rule) : rule))
    );
    this.store.markDirty();
  }

  private allocateUid(prefix: string): string {
    const id = `${prefix}-${this.nextUid}`;
    this.nextUid += 1;
    return id;
  }
}
