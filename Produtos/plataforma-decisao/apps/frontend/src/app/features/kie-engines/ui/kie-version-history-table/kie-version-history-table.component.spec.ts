import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { KieDmnVersionSummaryResponse } from '../../models/kie-dmn-version.model';
import { KieVersionHistoryTableComponent } from './kie-version-history-table.component';

describe('KieVersionHistoryTableComponent', () => {
  let fixture: ComponentFixture<KieVersionHistoryTableComponent>;

  const sampleVersions: readonly KieDmnVersionSummaryResponse[] = [
    {
      snapshotId: 'snap-2',
      engineKey: 'credito-dmn',
      versionNumber: 2,
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      decisionCount: 2,
      xmlSizeBytes: 2048,
      checksumSha256: 'bbbbccccddddeeee0000111122223333444455556666777788889999aaaaffff',
      releaseNotes: 'Ajuste corte',
      publishedBy: 'ana.dmn',
      publishedAt: '2026-11-22T15:00:00.123Z',
      dispatchStatus: 'SENT',
      publishedToKafkaAt: '2026-11-22T15:00:01Z',
    },
    {
      snapshotId: 'snap-1',
      engineKey: 'credito-dmn',
      versionNumber: 1,
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      decisionCount: 1,
      xmlSizeBytes: 900,
      checksumSha256: '111122223333444455556666777788889999aaaabbbbccccddddeeeeffff0000',
      releaseNotes: null,
      publishedBy: null,
      publishedAt: '2026-11-22T14:00:00Z',
      dispatchStatus: 'PENDING',
      publishedToKafkaAt: null,
    },
    {
      snapshotId: 'snap-0',
      engineKey: 'credito-dmn',
      versionNumber: 0,
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      decisionCount: 1,
      xmlSizeBytes: 500,
      checksumSha256: 'deadbeef',
      releaseNotes: 'Erro broker',
      publishedBy: 'bob',
      publishedAt: '2026-11-22T13:00:00Z',
      dispatchStatus: 'FAILED',
      publishedToKafkaAt: null,
    },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [KieVersionHistoryTableComponent],
      providers: [provideZonelessChangeDetection(), provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(KieVersionHistoryTableComponent);
    fixture.componentRef.setInput('engineKey', 'credito-dmn');
    fixture.componentRef.setInput('versions', sampleVersions);
    fixture.componentRef.setInput('activeVersionNumber', 2);
    fixture.detectChanges();
  });

  it('deve renderizar versões, badge ativa, checksum, status Kafka e link para Sandbox PUBLISHED', () => {
    const el = fixture.nativeElement as HTMLElement;
    const rows = el.querySelectorAll('tbody tr');
    expect(rows).toHaveLength(3);

    expect(rows[0].textContent).toContain('v2');
    expect(rows[0].textContent).toContain('Versão ativa');
    expect(rows[0].textContent).toContain('SENT · Enviada');
    expect(rows[0].textContent).toContain('bbbbccccdddd…ffff');
    expect(rows[0].textContent).toContain('2026-11-22 15:00:00Z');
    expect(rows[0].querySelector('.status-pill--sent')).not.toBeNull();

    expect(rows[1].textContent).toContain('PENDING · Outbox');
    expect(rows[1].textContent).toContain('portal-user');
    expect(rows[1].querySelector('.status-pill--pending')).not.toBeNull();

    expect(rows[2].textContent).toContain('FAILED · Erro envio');
    expect(rows[2].querySelector('.status-pill--failed')).not.toBeNull();

    const sandboxLink = rows[0].querySelector<HTMLAnchorElement>('a[href*="/kie-engines/credito-dmn/sandbox"]');
    expect(sandboxLink?.getAttribute('href')).toContain('target=PUBLISHED');
    expect(sandboxLink?.getAttribute('href')).toContain('version=2');

    const requested: number[] = [];
    fixture.componentInstance.inspectRequested.subscribe((v) => requested.push(v));
    rows[1].querySelector('button')!.click();
    expect(requested).toEqual([1]);
  });
});
