import { TestBed } from '@angular/core/testing';
import { VersionDiffViewerComponent } from './version-diff-viewer.component';

describe('VersionDiffViewerComponent', () => {
  it('renders native contract and rule differences', () => {
    const fixture = TestBed.createComponent(VersionDiffViewerComponent);
    fixture.componentRef.setInput('nativeDiff', {
      engineKey: 'credito-pf',
      fromRef: '1',
      toRef: '2',
      diff: {
        hasDifferences: true,
        hitPolicyChanged: true,
        beforeHitPolicy: 'FIRST',
        afterHitPolicy: 'PRIORITY',
        contractChanges: [
          { section: 'INPUT', fieldName: 'renda', changeType: 'ADDED', beforeType: null, afterType: 'NUMBER', beforeRequired: null, afterRequired: true },
        ],
        ruleChanges: [
          { ruleId: 'r1', changeType: 'MODIFIED', changedFields: ['outputs'], beforeSummary: 'APROVADO', afterSummary: 'ANALISE' },
        ],
        defaultOutputChanged: false,
      },
    });
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Comparação: 1');
    expect(text).toContain('FIRST');
    expect(text).toContain('PRIORITY');
    expect(text).toContain('INPUT.renda');
    expect(text).toContain('r1');
  });

  it('renders KIE DMN unified diff and decision changes', () => {
    const fixture = TestBed.createComponent(VersionDiffViewerComponent);
    fixture.componentRef.setInput('kieDiff', {
      engineKey: 'dmn-credito',
      fromRef: '1',
      toRef: 'DRAFT',
      hasDifferences: true,
      addedDecisions: ['DecisaoExtra'],
      removedDecisions: ['Antiga'],
      addedInputs: ['renda'],
      removedInputs: [],
      unifiedDiff: '--- 1\n+++ DRAFT\n-old\n+new\n',
    });
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('DecisaoExtra');
    expect(text).toContain('Antiga');
    expect(text).toContain('--- 1');
  });
});
