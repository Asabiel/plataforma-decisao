import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HitPolicy } from '../../models/rule-draft.model';
import { HitPolicySelectorComponent } from './hit-policy-selector.component';

describe('HitPolicySelectorComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HitPolicySelectorComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('CA-01: deve exibir descrição da Hit Policy e emitir valueChange ao alterar seleção', async () => {
    const fixture = TestBed.createComponent(HitPolicySelectorComponent);
    fixture.componentRef.setInput('value', 'PRIORITY');

    const emitted: HitPolicy[] = [];
    fixture.componentInstance.valueChange.subscribe((val) => emitted.push(val));
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('maior prioridade numérica');

    const select = el.querySelector('#hit-policy-select') as HTMLSelectElement;
    select.value = 'FIRST';
    select.dispatchEvent(new Event('change'));

    expect(emitted).toEqual(['FIRST']);

    fixture.componentRef.setInput('value', 'FIRST');
    await fixture.whenStable();
    expect(el.textContent).toContain('primeira regra satisfeita');
  });
});
