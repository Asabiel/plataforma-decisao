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
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { KieEnginesStore } from '../../data/kie-engines.store';
import {
  ENGINE_KEY_PATTERN,
  KIE_ENGINE_LIMITS,
  KieEngineResponse,
  MODEL_NAMESPACE_PATTERN,
} from '../../models/kie-engine.model';
import { MaskingStrategy } from '../../../engines/models/engine.model';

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
  selector: 'app-kie-engine-form-page',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, ProblemDetailAlertComponent],
  templateUrl: './kie-engine-form.page.html',
  styleUrl: './kie-engine-form.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieEngineFormPageComponent {
  readonly engineKey = input<string>();

  protected readonly store = inject(KieEnginesStore);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly router = inject(Router);

  protected readonly isEditMode = computed(() => Boolean(this.engineKey()));
  protected readonly submitted = signal(false);
  protected readonly editingVersion = signal<number | null>(null);

  protected readonly form = this.fb.group({
    engineKey: [
      '',
      [
        trimmedRequiredLengthValidator(KIE_ENGINE_LIMITS.minKeyLength, KIE_ENGINE_LIMITS.maxKeyLength),
        trimmedPatternValidator(ENGINE_KEY_PATTERN),
      ],
    ],
    name: ['', [trimmedRequiredLengthValidator(KIE_ENGINE_LIMITS.minNameLength, KIE_ENGINE_LIMITS.maxNameLength)]],
    description: ['', [trimmedMaxLengthValidator(KIE_ENGINE_LIMITS.maxDescriptionLength)]],
    modelNamespace: [
      '',
      [
        trimmedRequiredLengthValidator(1, KIE_ENGINE_LIMITS.maxNamespaceLength),
        trimmedPatternValidator(MODEL_NAMESPACE_PATTERN),
      ],
    ],
    modelName: [
      '',
      [trimmedRequiredLengthValidator(KIE_ENGINE_LIMITS.minModelNameLength, KIE_ENGINE_LIMITS.maxModelNameLength)],
    ],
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
      return 'Use formato kebab-case: letras minúsculas, números e hífens simples (ex.: credito-dmn).';
    }
    return null;
  }

  protected nameErrorMessage(): string | null {
    const control = this.form.controls.name;
    if (control.hasError('required')) {
      return 'Nome do motor DMN é obrigatório.';
    }
    if (control.hasError('trimmedLength')) {
      return 'Nome do motor DMN deve possuir entre 3 e 100 caracteres.';
    }
    return null;
  }

  protected modelNamespaceErrorMessage(): string | null {
    const control = this.form.controls.modelNamespace;
    if (control.hasError('required')) {
      return 'Namespace do modelo DMN é obrigatório.';
    }
    if (control.hasError('trimmedLength')) {
      return 'Namespace do modelo DMN não pode exceder 255 caracteres.';
    }
    if (control.hasError('pattern')) {
      return 'Informe uma URI válida com esquema http://, https:// ou urn: sem espaços.';
    }
    return null;
  }

  protected modelNameErrorMessage(): string | null {
    const control = this.form.controls.modelName;
    if (control.hasError('required')) {
      return 'Nome do modelo DMN é obrigatório.';
    }
    if (control.hasError('trimmedLength')) {
      return 'Nome do modelo DMN deve possuir entre 1 e 120 caracteres.';
    }
    return null;
  }

  protected async onSubmit(): Promise<void> {
    this.submitted.set(true);
    this.form.markAllAsTouched();

    if (this.form.invalid) {
      return;
    }

    const raw = this.form.getRawValue();
    const trimmedDesc = raw.description.trim();
    const description = trimmedDesc.length > 0 ? trimmedDesc : null;

    const editKey = this.engineKey();
    let saved: KieEngineResponse | null;

    if (editKey) {
      const version = this.editingVersion();
      if (version === null) {
        return;
      }
      saved = await this.store.updateEngine(editKey, {
        name: raw.name.trim(),
        description,
        modelNamespace: raw.modelNamespace.trim(),
        modelName: raw.modelName.trim(),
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
        modelNamespace: raw.modelNamespace.trim(),
        modelName: raw.modelName.trim(),
      });
    }

    if (saved) {
      void this.router.navigate(['/kie-engines', saved.engineKey]);
    }
  }

  private initCreateForm(): void {
    this.editingVersion.set(null);
    this.form.reset({
      engineKey: '',
      name: '',
      description: '',
      modelNamespace: '',
      modelName: '',
    });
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
      modelNamespace: engine.modelNamespace,
      modelName: engine.modelName,
      blockOnErrors: engine.staticAnalysisPolicy?.blockOnErrors ?? false,
      regressionGateEnabled: engine.regressionGatePolicy?.enabled ?? false,
      fourEyesRequired: engine.governancePolicy?.fourEyesRequired ?? false,
      auditEnabled: engine.auditPolicy?.enabled ?? true,
      auditSampleRate: engine.auditPolicy?.sampleRate ?? 1.0,
      auditRetentionDays: engine.auditPolicy?.retentionDays ?? 90,
      auditMaskingMode: engine.auditPolicy?.maskingMode ?? 'REDACT',
      auditMaskedFields: (engine.auditPolicy?.maskedFields ?? []).join(', '),
    });
  }
}
