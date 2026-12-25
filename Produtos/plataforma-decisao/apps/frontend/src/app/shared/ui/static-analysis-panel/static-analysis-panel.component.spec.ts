import { TestBed } from '@angular/core/testing';
import { StaticAnalysisPanelComponent } from './static-analysis-panel.component';

describe('StaticAnalysisPanelComponent', () => {
  it('shows clean message when no findings exist', () => {
    const fixture = TestBed.createComponent(StaticAnalysisPanelComponent);
    fixture.componentRef.setInput('report', {
      engineType: 'NATIVE',
      draftVersion: 2,
      analyzedAt: '2026-12-24T12:00:00Z',
      errorCount: 0,
      warningCount: 0,
      findings: [],
      limitedFields: [],
    });
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Nenhum gap, overlap ou regra inalcançável encontrado');
  });

  it('renders errors, warnings, suggestions and limited fields', () => {
    const fixture = TestBed.createComponent(StaticAnalysisPanelComponent);
    fixture.componentRef.setInput('report', {
      engineType: 'NATIVE',
      draftVersion: 3,
      analyzedAt: '2026-12-24T12:00:00Z',
      errorCount: 1,
      warningCount: 1,
      findings: [
        { findingType: 'OVERLAP', severity: 'ERROR', targetId: 'r2', fieldName: 'score', message: 'Conflito', suggestion: 'Ajuste faixa' },
        { findingType: 'GAP', severity: 'WARNING', targetId: null, fieldName: 'score', message: 'Lacuna', suggestion: 'Adicione fallback' },
      ],
      limitedFields: ['tags'],
    });
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('1 erro(s)');
    expect(text).toContain('1 aviso(s)');
    expect(text).toContain('OVERLAP');
    expect(text).toContain('Ajuste faixa');
    expect(text).toContain('tags');
  });
});
