import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { VersionHistoryTableComponent } from './version-history-table.component';

describe('VersionHistoryTableComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [VersionHistoryTableComponent],
      providers: [provideZonelessChangeDetection(), provideRouter([])],
    });
  });

  it('deve formatar UTC, destacar Versão ativa, exibir status SENT/PENDING/FAILED e controlar loading', () => {
    const fixture = TestBed.createComponent(VersionHistoryTableComponent);
    fixture.componentRef.setInput('engineKey', 'credito-pf');
    fixture.componentRef.setInput('activeVersionNumber', 3);
    fixture.componentRef.setInput('versions', [
      {
        id: 's3',
        engineKey: 'credito-pf',
        versionNumber: 3,
        checksumSha256: 'a'.repeat(64),
        releaseNotes: 'Corte 800',
        publicationStatus: 'SENT',
        publishedBy: 'ana',
        publishedAt: '2026-11-20T19:10:00.123Z',
        ruleCount: 3,
        activeRuleCount: 2,
      },
      {
        id: 's2',
        engineKey: 'credito-pf',
        versionNumber: 2,
        checksumSha256: 'b'.repeat(64),
        releaseNotes: null,
        publicationStatus: 'PENDING',
        publishedBy: null,
        publishedAt: '2026-11-20T19:05:00Z',
        ruleCount: 1,
        activeRuleCount: 1,
      },
      {
        id: 's1',
        engineKey: 'credito-pf',
        versionNumber: 1,
        checksumSha256: 'c'.repeat(64),
        releaseNotes: 'Inicial',
        publicationStatus: 'FAILED',
        publishedBy: 'bot',
        publishedAt: '2026-11-20T19:00:00Z',
        ruleCount: 2,
        activeRuleCount: 1,
      },
    ]);
    fixture.detectChanges();

    const inspected: number[] = [];
    fixture.componentInstance.inspectRequested.subscribe((ver) => inspected.push(ver));

    const el = fixture.nativeElement as HTMLElement;
    const rows = el.querySelectorAll('tbody tr');
    expect(rows).toHaveLength(3);

    expect(rows[0].getAttribute('data-version')).toBe('3');
    expect(rows[0].textContent).toContain('Versão ativa');
    expect(rows[0].textContent).toContain('2 ativa(s) de 3');
    expect(rows[0].textContent).toContain('2026-11-20 19:10:00Z');
    expect(rows[0].querySelector('.status-pill--sent')?.textContent?.trim()).toBe('SENT · Enviada');

    expect(rows[1].textContent).not.toContain('Versão ativa');
    expect(rows[1].textContent).toContain('—');
    expect(rows[1].textContent).toContain('portal-user');
    expect(rows[1].querySelector('.status-pill--pending')?.textContent?.trim()).toBe('PENDING · Outbox');

    expect(rows[2].querySelector('.status-pill--failed')?.textContent?.trim()).toBe('FAILED · Erro envio');

    const inspectBtn = rows[0].querySelector('button') as HTMLButtonElement;
    expect(inspectBtn.disabled).toBe(false);
    inspectBtn.click();
    expect(inspected).toEqual([3]);

    const diffLink = rows[0].querySelector('a[href*="/versions/diff"]') as HTMLAnchorElement;
    expect(diffLink.getAttribute('href')).toContain('from=3');

    const sandboxLink = rows[0].querySelector('a[href*="/sandbox"]') as HTMLAnchorElement;
    expect(sandboxLink.getAttribute('href')).toContain('/engines/credito-pf/sandbox');
    expect(sandboxLink.getAttribute('href')).toContain('target=PUBLISHED');
    expect(sandboxLink.getAttribute('href')).toContain('version=3');

    fixture.componentRef.setInput('loading', true);
    fixture.detectChanges();
    expect(inspectBtn.disabled).toBe(true);
  });
});
