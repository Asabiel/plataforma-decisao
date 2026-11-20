import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormArray, FormControl, FormGroup, Validators } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { FIELD_NAME_PATTERN, FieldType, findDuplicateFieldNames } from '../../models/engine.model';
import {
  ContractFieldsEditorComponent,
  InputFieldFormGroup,
  OutputFieldFormGroup,
} from './contract-fields-editor.component';

describe('ContractFieldsEditorComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ContractFieldsEditorComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  function createInputRow(name: string, description = ''): InputFieldFormGroup {
    return new FormGroup({
      name: new FormControl(name, {
        nonNullable: true,
        validators: [Validators.required, Validators.pattern(FIELD_NAME_PATTERN)],
      }),
      type: new FormControl<FieldType>('NUMBER', { nonNullable: true }),
      required: new FormControl(true, { nonNullable: true }),
      description: new FormControl(description, {
        nonNullable: true,
        validators: [Validators.maxLength(255)],
      }),
    });
  }

  function createOutputRow(name: string, description = ''): OutputFieldFormGroup {
    return new FormGroup({
      name: new FormControl(name, {
        nonNullable: true,
        validators: [Validators.required, Validators.pattern(FIELD_NAME_PATTERN)],
      }),
      type: new FormControl<FieldType>('BOOLEAN', { nonNullable: true }),
      description: new FormControl(description, {
        nonNullable: true,
        validators: [Validators.maxLength(255)],
      }),
    });
  }

  it('CT-12: deve associar rótulos aos campos e emitir eventos de adicionar/remover respeitando maxFields e minFields', async () => {
    const fields = new FormArray<InputFieldFormGroup>([createInputRow('idade'), createInputRow('renda')]);
    const fixture = TestBed.createComponent(ContractFieldsEditorComponent);
    fixture.componentRef.setInput('title', 'Campos de Entrada');
    fixture.componentRef.setInput('mode', 'input');
    fixture.componentRef.setInput('fields', fields);
    fixture.componentRef.setInput('minFields', 1);
    fixture.componentRef.setInput('maxFields', 2);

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
    expect(el.querySelector('input[type="checkbox"]')).not.toBeNull();

    const addBtnDe = fixture.debugElement
      .queryAll(By.css('.fields-editor__toolbar button'))[0];
    expect((addBtnDe.nativeElement as HTMLButtonElement).disabled).toBe(true);
    addBtnDe.triggerEventHandler('click', null);
    expect(addCount).toBe(0);

    fixture.componentRef.setInput('maxFields', 3);
    await fixture.whenStable();
    expect((addBtnDe.nativeElement as HTMLButtonElement).disabled).toBe(false);
    (addBtnDe.nativeElement as HTMLButtonElement).click();
    expect(addCount).toBe(1);

    const removeBtn = el.querySelector('button[aria-label="Remover campo 2 de Campos de Entrada"]') as HTMLButtonElement;
    expect(removeBtn.disabled).toBe(false);
    removeBtn.click();
    expect(removedIndexes).toEqual([1]);

    // No mínimo (1), mesmo disparo direto não deve emitir removeField
    fields.removeAt(1);
    await fixture.whenStable();
    const minRemoveDe = fixture.debugElement.query(
      By.css('button[aria-label="Remover campo 1 de Campos de Entrada"]')
    );
    expect((minRemoveDe.nativeElement as HTMLButtonElement).disabled).toBe(true);
    minRemoveDe.triggerEventHandler('click', null);
    expect(removedIndexes).toEqual([1]);
  });

  it('CT-12: não deve renderizar checkbox obrigatório no modo output', async () => {
    const fields = new FormArray<OutputFieldFormGroup>([createOutputRow('aprovado')]);
    const fixture = TestBed.createComponent(ContractFieldsEditorComponent);
    fixture.componentRef.setInput('title', 'Campos de Saída');
    fixture.componentRef.setInput('mode', 'output');
    fixture.componentRef.setInput('fields', fields);
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('#output-field-0-name')).not.toBeNull();
    expect(el.querySelector('input[type="checkbox"]')).toBeNull();
  });

  it('CT-07 / CT-08: deve exibir erros de obrigatório, padrão, descrição e duplicidade conforme touched/submitted', async () => {
    const fields = new FormArray<InputFieldFormGroup>([
      createInputRow('', 'a'.repeat(256)),
    ]);
    const fixture = TestBed.createComponent(ContractFieldsEditorComponent);
    fixture.componentRef.setInput('title', 'Campos de Entrada');
    fixture.componentRef.setInput('mode', 'input');
    fixture.componentRef.setInput('fields', fields);
    fixture.componentRef.setInput('duplicateNames', new Set(['']));
    fixture.componentRef.setInput('submitted', false);
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const nameInput = el.querySelector('#input-field-0-name') as HTMLInputElement;
    const descInput = el.querySelector('#input-field-0-desc') as HTMLInputElement;

    // Inválido ainda não tocado e não submetido: sem alerta de erro
    expect(nameInput.getAttribute('aria-invalid')).toBe('false');
    expect(nameInput.getAttribute('aria-describedby')).toBeNull();
    expect(el.querySelector('#input-field-0-name-error')).toBeNull();
    expect(descInput.getAttribute('aria-invalid')).toBe('false');

    // Tocar campo vazio -> obrigatório e descrição longa
    nameInput.dispatchEvent(new Event('blur'));
    descInput.dispatchEvent(new Event('blur'));
    await fixture.whenStable();

    expect(nameInput.getAttribute('aria-invalid')).toBe('true');
    expect(nameInput.getAttribute('aria-describedby')).toBe('input-field-0-name-error');
    expect(el.querySelector('#input-field-0-name-error')?.textContent?.trim()).toBe('Nome do campo é obrigatório.');
    expect(descInput.getAttribute('aria-invalid')).toBe('true');
    expect(el.textContent).toContain('Descrição do campo não pode exceder 255 caracteres.');

    // Padrão inválido
    nameInput.value = '1invalido';
    nameInput.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(el.querySelector('#input-field-0-name-error')?.textContent?.trim()).toBe(
      'Use letra inicial seguida de letras, números ou "_" (1 a 64 caracteres).'
    );

    // Duplicidade case-insensitive exibida mesmo sem submitted=true e sem depender de touch quando válido
    const freshFields = new FormArray<InputFieldFormGroup>([
      createInputRow('  IDADE  ', 'a'.repeat(256)),
    ]);
    fixture.componentRef.setInput('fields', freshFields);
    fixture.componentRef.setInput('duplicateNames', findDuplicateFieldNames(['idade', 'Idade']));
    await fixture.whenStable();

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('duplicados');
    expect(el.querySelector('#input-field-0-name')?.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#input-field-0-name-error')?.textContent?.trim()).toBe(
      'Nome de campo duplicado nesta seção (comparação sem diferenciar maiúsculas/minúsculas).'
    );

    // submitted=true exibe erro de descrição mesmo sem blur
    fixture.componentRef.setInput('submitted', true);
    await fixture.whenStable();
    expect(el.querySelector('#input-field-0-desc')?.getAttribute('aria-invalid')).toBe('true');
  });
});
