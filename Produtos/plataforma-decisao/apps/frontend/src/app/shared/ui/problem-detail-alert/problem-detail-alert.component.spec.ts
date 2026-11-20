import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ProblemDetail } from '../../../core/models/problem-detail.model';
import { ProblemDetailAlertComponent } from './problem-detail-alert.component';

describe('ProblemDetailAlertComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ProblemDetailAlertComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('CT-11: não deve renderizar alerta quando problem for nulo', async () => {
    const fixture = TestBed.createComponent(ProblemDetailAlertComponent);
    fixture.componentRef.setInput('problem', null);
    await fixture.whenStable();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('[role="alert"]')).toBeNull();
  });

  it('CT-11: não deve exibir botão de fechar quando dismissible usar padrão false', async () => {
    const fixture = TestBed.createComponent(ProblemDetailAlertComponent);
    fixture.componentRef.setInput('problem', {
      title: 'Erro',
      status: 400,
      detail: 'Dados inválidos.',
    });
    await fixture.whenStable();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('[role="alert"]')).not.toBeNull();
    expect(element.querySelector('button')).toBeNull();
  });

  it('CT-11: deve exibir título, código, detalhe, violações e emitir dismiss', async () => {
    const problem: ProblemDetail = {
      title: 'Conflito de cadastro de motor',
      status: 409,
      detail: 'Já existe um motor cadastrado com o engineKey elegibilidade-credito.',
      code: 'RN-001',
      correlationId: 'corr-999',
      errors: [{ field: 'engineKey', message: 'engineKey já cadastrado.' }],
    };

    const fixture = TestBed.createComponent(ProblemDetailAlertComponent);
    fixture.componentRef.setInput('problem', problem);
    fixture.componentRef.setInput('dismissible', true);
    let dismissedCount = 0;
    fixture.componentInstance.dismissed.subscribe(() => {
      dismissedCount += 1;
    });
    await fixture.whenStable();

    const element = fixture.nativeElement as HTMLElement;
    const alert = element.querySelector('[role="alert"]');
    expect(alert).not.toBeNull();
    expect(alert?.textContent).toContain('Conflito de cadastro de motor');
    expect(alert?.textContent).toContain('RN-001');
    expect(alert?.textContent).toContain('engineKey:');
    expect(alert?.textContent).toContain('corr-999');

    const closeBtn = element.querySelector('button') as HTMLButtonElement;
    closeBtn.click();
    expect(dismissedCount).toBe(1);
  });
});
