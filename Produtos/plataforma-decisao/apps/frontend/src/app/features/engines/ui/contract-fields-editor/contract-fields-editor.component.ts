import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { FormArray, FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ENGINE_LIMITS, FIELD_TYPES, FieldType } from '../../models/engine.model';

export type InputFieldFormGroup = FormGroup<{
  name: FormControl<string>;
  type: FormControl<FieldType>;
  required: FormControl<boolean>;
  description: FormControl<string>;
}>;

export type OutputFieldFormGroup = FormGroup<{
  name: FormControl<string>;
  type: FormControl<FieldType>;
  description: FormControl<string>;
}>;

export type ContractFieldFormGroup = InputFieldFormGroup | OutputFieldFormGroup;

@Component({
  selector: 'app-contract-fields-editor',
  standalone: true,
  imports: [ReactiveFormsModule],
  templateUrl: './contract-fields-editor.component.html',
  styleUrl: './contract-fields-editor.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContractFieldsEditorComponent {
  readonly title = input.required<string>();
  readonly mode = input<'input' | 'output'>('input');
  readonly fields = input.required<FormArray<InputFieldFormGroup> | FormArray<OutputFieldFormGroup>>();
  readonly duplicateNames = input<ReadonlySet<string>>(new Set());
  readonly submitted = input(false);
  readonly minFields = input<number>(ENGINE_LIMITS.minFields);
  readonly maxFields = input<number>(ENGINE_LIMITS.maxFields);

  readonly addField = output<void>();
  readonly removeField = output<number>();

  protected readonly fieldTypes = FIELD_TYPES;

  protected fieldControls(): readonly ContractFieldFormGroup[] {
    return this.fields().controls;
  }

  protected isInputGroup(group: ContractFieldFormGroup): group is InputFieldFormGroup {
    return 'required' in group.controls;
  }

  protected canAdd(): boolean {
    return this.fields().length < this.maxFields();
  }

  protected canRemove(): boolean {
    return this.fields().length > this.minFields();
  }

  protected onAdd(): void {
    if (this.canAdd()) {
      this.addField.emit();
    }
  }

  protected onRemove(index: number): void {
    if (this.canRemove()) {
      this.removeField.emit(index);
    }
  }

  protected controlId(index: number, suffix: string): string {
    return `${this.mode()}-field-${index}-${suffix}`;
  }

  protected nameErrorId(index: number): string {
    return `${this.mode()}-field-${index}-name-error`;
  }

  protected hasNameError(group: ContractFieldFormGroup): boolean {
    const control = group.controls.name;
    return (control.invalid && (control.touched || this.submitted())) || this.isDuplicate(group);
  }

  protected isDuplicate(group: ContractFieldFormGroup): boolean {
    const normalized = group.controls.name.value.trim().toLowerCase();
    return normalized.length > 0 && this.duplicateNames().has(normalized);
  }

  protected nameErrorMessage(group: ContractFieldFormGroup): string | null {
    const control = group.controls.name;
    if (this.isDuplicate(group)) {
      return 'Nome de campo duplicado nesta seção (comparação sem diferenciar maiúsculas/minúsculas).';
    }
    if (control.hasError('required')) {
      return 'Nome do campo é obrigatório.';
    }
    if (control.hasError('pattern')) {
      return 'Use letra inicial seguida de letras, números ou "_" (1 a 64 caracteres).';
    }
    return null;
  }

  protected hasDescriptionError(group: ContractFieldFormGroup): boolean {
    const control = group.controls.description;
    return control.invalid && (control.touched || this.submitted());
  }
}
