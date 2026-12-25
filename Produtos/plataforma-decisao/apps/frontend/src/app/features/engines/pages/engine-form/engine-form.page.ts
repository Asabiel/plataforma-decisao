import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { EnginesStore } from '../../data/engines.store';
import {
  ENGINE_KEY_PATTERN,
  ENGINE_LIMITS,
  EngineResponse,
  FIELD_NAME_PATTERN,
  FieldType,
  InputFieldDto,
  MaskingStrategy,
  OutputFieldDto,
  findDuplicateFieldNames,
} from '../../models/engine.model';
import {
  ContractFieldsEditorComponent,
  InputFieldFormGroup,
  OutputFieldFormGroup,
} from '../../ui/contract-fields-editor/contract-fields-editor.component';

function trimmedRequiredLengthValidator(min: number, max: number): ValidatorFn {
  return (control: AbstractControl<string>): ValidationErrors | null => {
    const trimmed = control.value.trim();
    if (trimmed.length === 0) {
      return { required: true };
    }
    if (trimmed.length < min || trimmed.length > max) {
      return { trimmedLength: { min, max, actual: trimmed.length } };
    }
    return null;
  };
}

function trimmedPatternValidator(pattern: RegExp): ValidatorFn {
  return (control: AbstractControl<string>): ValidationErrors | null => {
    const trimmed = control.value.trim();
    if (trimmed.length === 0) {
      return null;
    }
    return pattern.test(trimmed) ? null : { pattern: true };
  };
}

function trimmedMaxLengthValidator(max: number): ValidatorFn {
  return (control: AbstractControl<string>): ValidationErrors | null => {
    const trimmed = control.value.trim();
    return trimmed.length > max ? { maxlength: { requiredLength: max, actualLength: trimmed.length } } : null;
  };
}

@Component({
  selector: 'app-engine-form-page',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, ProblemDetailAlertComponent, ContractFieldsEditorComponent],
  templateUrl: './engine-form.page.html',
  styleUrl: './engine-form.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EngineFormPageComponent {
  readonly engineKey = input<string>();

  protected readonly store = inject(EnginesStore);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly isEditMode = computed(() => Boolean(this.engineKey()));
  protected readonly submitted = signal(false);
  protected readonly editingVersion = signal<number | null>(null);
  protected readonly duplicateInputNames = signal<ReadonlySet<string>>(new Set());
  protected readonly duplicateOutputNames = signal<ReadonlySet<string>>(new Set());

  protected readonly form = this.fb.group({
    engineKey: [
      '',
      [
        trimmedRequiredLengthValidator(ENGINE_LIMITS.minKeyLength, ENGINE_LIMITS.maxKeyLength),
        trimmedPatternValidator(ENGINE_KEY_PATTERN),
      ],
    ],
    name: ['', [trimmedRequiredLengthValidator(ENGINE_LIMITS.minNameLength, ENGINE_LIMITS.maxNameLength)]],
    description: ['', [trimmedMaxLengthValidator(ENGINE_LIMITS.maxDescriptionLength)]],
    inputFields: this.fb.array<InputFieldFormGroup>([]),
    outputFields: this.fb.array<OutputFieldFormGroup>([]),
    blockOnErrors: [false],
    regressionGateEnabled: [false],
    fourEyesRequired: [false],
    auditEnabled: [true],
    auditSampleRate: [1.0],
    auditRetentionDays: [90],
    auditMaskingMode: ['REDACT' as MaskingStrategy],
    auditMaskedFields: [''],
  });

  constructor() {
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.refreshDuplicateSignals();
    });

    effect(() => {
      const key = this.engineKey();
      untracked(() => {
        this.submitted.set(false);
        this.store.clearError();

        if (key) {
          void this.loadForEdit(key);
        } else {
          this.initCreateForm();
        }
      });
    });
  }

  protected get inputFieldsArray() {
    return this.form.controls.inputFields;
  }

  protected get outputFieldsArray() {
    return this.form.controls.outputFields;
  }

  protected addInputField(initial?: InputFieldDto): void {
    if (this.inputFieldsArray.length >= ENGINE_LIMITS.maxFields) {
      return;
    }
    this.inputFieldsArray.push(
      this.fb.group({
        name: [
          initial?.name ?? '',
          [Validators.required, trimmedPatternValidator(FIELD_NAME_PATTERN)],
        ],
        type: [initial?.type ?? ('STRING' as FieldType), [Validators.required]],
        required: [initial?.required ?? true],
        description: [initial?.description ?? '', [trimmedMaxLengthValidator(ENGINE_LIMITS.maxFieldDescriptionLength)]],
      })
    );
    this.refreshDuplicateSignals();
  }

  protected removeInputField(index: number): void {
    if (this.inputFieldsArray.length > ENGINE_LIMITS.minFields) {
      this.inputFieldsArray.removeAt(index);
      this.refreshDuplicateSignals();
    }
  }

  protected addOutputField(initial?: OutputFieldDto): void {
    if (this.outputFieldsArray.length >= ENGINE_LIMITS.maxFields) {
      return;
    }
    this.outputFieldsArray.push(
      this.fb.group({
        name: [
          initial?.name ?? '',
          [Validators.required, trimmedPatternValidator(FIELD_NAME_PATTERN)],
        ],
        type: [initial?.type ?? ('BOOLEAN' as FieldType), [Validators.required]],
        description: [initial?.description ?? '', [trimmedMaxLengthValidator(ENGINE_LIMITS.maxFieldDescriptionLength)]],
      })
    );
    this.refreshDuplicateSignals();
  }

  protected removeOutputField(index: number): void {
    if (this.outputFieldsArray.length > ENGINE_LIMITS.minFields) {
      this.outputFieldsArray.removeAt(index);
      this.refreshDuplicateSignals();
    }
  }

  protected showFieldError(control: AbstractControl): boolean {
    return control.invalid && (control.touched || this.submitted());
  }

  protected engineKeyErrorMessage(): string | null {
    const control = this.form.controls.engineKey;
    if (control.hasError('required')) {
      return 'engineKey é obrigatório (RN-001).';
    }
    if (control.hasError('trimmedLength')) {
      return 'engineKey deve possuir entre 3 e 64 caracteres (RN-001).';
    }
    if (control.hasError('pattern')) {
      return 'Use formato kebab-case: letras minúsculas, números e hífens simples (ex.: elegibilidade-credito).';
    }
    return null;
  }

  protected nameErrorMessage(): string | null {
    const control = this.form.controls.name;
    if (control.hasError('required')) {
      return 'Nome do motor é obrigatório.';
    }
    if (control.hasError('trimmedLength')) {
      return 'Nome do motor deve possuir entre 3 e 100 caracteres.';
    }
    return null;
  }

  protected async onSubmit(): Promise<void> {
    this.submitted.set(true);
    this.form.markAllAsTouched();
    this.refreshDuplicateSignals();

    if (
      this.form.invalid ||
      this.inputFieldsArray.length < ENGINE_LIMITS.minFields ||
      this.outputFieldsArray.length < ENGINE_LIMITS.minFields ||
      this.duplicateInputNames().size > 0 ||
      this.duplicateOutputNames().size > 0
    ) {
      return;
    }

    const raw = this.form.getRawValue();
    const trimmedDesc = raw.description.trim();
    const description = trimmedDesc.length > 0 ? trimmedDesc : null;

    const inputFields: InputFieldDto[] = raw.inputFields.map((item) => ({
      name: item.name.trim(),
      type: item.type,
      required: item.required,
      description: normalizeOptionalText(item.description),
    }));

    const outputFields: OutputFieldDto[] = raw.outputFields.map((item) => ({
      name: item.name.trim(),
      type: item.type,
      description: normalizeOptionalText(item.description),
    }));

    const editKey = this.engineKey();
    let saved: EngineResponse | null;

    if (editKey) {
      const version = this.editingVersion();
      if (version === null) {
        return;
      }
      saved = await this.store.updateEngine(editKey, {
        name: raw.name.trim(),
        description,
        inputFields,
        outputFields,
        version,
        staticAnalysisPolicy: { blockOnErrors: raw.blockOnErrors },
        regressionGatePolicy: { enabled: raw.regressionGateEnabled },
        governancePolicy: { fourEyesRequired: raw.fourEyesRequired },
        auditPolicy: {
          enabled: raw.auditEnabled,
          sampleRate: Math.min(1, Math.max(0, Number(raw.auditSampleRate ?? 1))),
          retentionDays: Math.min(3650, Math.max(1, Number(raw.auditRetentionDays ?? 90))),
          maskingMode: raw.auditMaskingMode,
          maskedFields: raw.auditMaskedFields
            .split(',')
            .map((s) => s.trim())
            .filter((s) => s.length > 0),
        },
      });
    } else {
      saved = await this.store.createEngine({
        engineKey: raw.engineKey.trim(),
        name: raw.name.trim(),
        description,
        inputFields,
        outputFields,
      });
    }

    if (saved) {
      void this.router.navigate(['/engines', saved.engineKey]);
    }
  }

  private initCreateForm(): void {
    this.editingVersion.set(null);
    this.form.reset({ engineKey: '', name: '', description: '' });
    this.inputFieldsArray.clear();
    this.outputFieldsArray.clear();
    this.addInputField();
    this.addOutputField();
  }

  private async loadForEdit(engineKey: string): Promise<void> {
    const engine = await this.store.loadEngineByKey(engineKey);
    if (!engine) {
      return;
    }

    this.editingVersion.set(engine.version);
    this.form.patchValue({
      engineKey: engine.engineKey,
      name: engine.name,
      description: engine.description ?? '',
      blockOnErrors: engine.staticAnalysisPolicy?.blockOnErrors ?? false,
      regressionGateEnabled: engine.regressionGatePolicy?.enabled ?? false,
      fourEyesRequired: engine.governancePolicy?.fourEyesRequired ?? false,
      auditEnabled: engine.auditPolicy?.enabled ?? true,
      auditSampleRate: engine.auditPolicy?.sampleRate ?? 1.0,
      auditRetentionDays: engine.auditPolicy?.retentionDays ?? 90,
      auditMaskingMode: engine.auditPolicy?.maskingMode ?? 'REDACT',
      auditMaskedFields: (engine.auditPolicy?.maskedFields ?? []).join(', '),
    });

    this.inputFieldsArray.clear();
    for (const field of engine.inputFields) {
      this.addInputField(field);
    }

    this.outputFieldsArray.clear();
    for (const field of engine.outputFields) {
      this.addOutputField(field);
    }
    this.refreshDuplicateSignals();
  }

  private refreshDuplicateSignals(): void {
    this.duplicateInputNames.set(
      findDuplicateFieldNames(this.inputFieldsArray.controls.map((group) => group.controls.name.value))
    );
    this.duplicateOutputNames.set(
      findDuplicateFieldNames(this.outputFieldsArray.controls.map((group) => group.controls.name.value))
    );
  }
}

function normalizeOptionalText(value: string): string | null {
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}
