import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormArray, FormControl, FormGroup, Validators } from '@angular/forms';
import { FIELD_NAME_PATTERN, FieldType, findDuplicateFieldNames } from '../../models/engine.model';
import {
  ContractFieldsEditorComponent,
  InputFieldFormGroup,
} from './contract-fields-editor.component';

describe('ContractFieldsEditorComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ContractFieldsEditorComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  function createInputRow(name: string): InputFieldFormGroup {
    return new FormGroup({
      name: new FormControl(name, {
        nonNullable: true,
        validators: [Validators.required, Validators.pattern(FIELD_NAME_PATTERN)],
      }),
      type: new FormControl<FieldType>('NUMBER', { nonNullable: true }),
      required: new FormControl(true, { nonNullable: true }),
      description: new FormControl('', { nonNullable: true }),
    });
  }

  it('CT-12: deve associar rótulos aos campos e emitir eventos de adicionar/remover', async () => {
    const fields = new FormArray<InputFieldFormGroup>([createInputRow('idade'), createInputRow('renda')]);
    const fixture = TestBed.createComponent(ContractFieldsEditorComponent);
    fixture.componentRef.setInput('title', 'Campos de Entrada');
    fixture.componentRef.setInput('mode', 'input');
    fixture.componentRef.setInput('fields', fields);

    let addCount = 0;
    const removedIndexes: number[] = [];
    fixture.componentInstance.addField.subscribe(() => {
      addCount += 1;
    });
    fixture.componentInstance.removeField.subscribe((idx) => removedIndexes.push(idx));

    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const label = el.querySelector('label[for="input-field-0-name"]');
    expect(label?.textContent).toContain('Nome do campo');

    const addBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Adicionar campo')
    ) as HTMLButtonElement;
    addBtn.click();
    expect(addCount).toBe(1);

    const removeBtn = el.querySelector('button[aria-label="Remover campo 2 de Campos de Entrada"]') as HTMLButtonElement;
    expect(removeBtn.disabled).toBe(false);
    removeBtn.click();
    expect(removedIndexes).toEqual([1]);
  });

  it('CT-07 / CT-08: deve bloquear remoção no mínimo (1) e alertar duplicidade case-insensitive', async () => {
    const fields = new FormArray<InputFieldFormGroup>([createInputRow('idade')]);
    const fixture = TestBed.createComponent(ContractFieldsEditorComponent);
    fixture.componentRef.setInput('title', 'Campos de Entrada');
    fixture.componentRef.setInput('mode', 'input');
    fixture.componentRef.setInput('fields', fields);
    fixture.componentRef.setInput('duplicateNames', findDuplicateFieldNames(['idade', 'Idade']));
    fixture.componentRef.setInput('submitted', true);
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const removeBtn = el.querySelector('button[aria-label="Remover campo 1 de Campos de Entrada"]') as HTMLButtonElement;
    expect(removeBtn.disabled).toBe(true);
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('duplicados');
    expect(el.querySelector('#input-field-0-name')?.getAttribute('aria-invalid')).toBe('true');
  });
});
