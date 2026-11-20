import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { EngineSummaryResponse } from '../../models/engine.model';
import { EngineTableComponent } from './engine-table.component';

describe('EngineTableComponent', () => {
  const sampleEngines: readonly EngineSummaryResponse[] = [
    {
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: 'Regras PF',
      inputFieldCount: 2,
      outputFieldCount: 1,
      latestPublishedVersion: 1,
      version: 0,
      createdAt: '2026-11-20T17:15:00Z',
      updatedAt: '2026-11-20T17:15:00Z',
    },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [EngineTableComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('CT-02: deve emitir viewEngine e editEngine com engineKey correspondente', async () => {
    const fixture = TestBed.createComponent(EngineTableComponent);
    fixture.componentRef.setInput('engines', sampleEngines);
    fixture.componentRef.setInput('page', 0);
    fixture.componentRef.setInput('totalPages', 1);
    fixture.componentRef.setInput('totalElements', 1);

    const viewed: string[] = [];
    const edited: string[] = [];
    fixture.componentInstance.viewEngine.subscribe((key) => viewed.push(key));
    fixture.componentInstance.editEngine.subscribe((key) => edited.push(key));
    await fixture.whenStable();

    const root = fixture.nativeElement as HTMLElement;
    const viewBtn = root.querySelector('button[aria-label="Visualizar motor elegibilidade-credito"]') as HTMLButtonElement;
    const editBtn = root.querySelector('button[aria-label="Editar motor elegibilidade-credito"]') as HTMLButtonElement;

    viewBtn.click();
    editBtn.click();

    expect(viewed).toEqual(['elegibilidade-credito']);
    expect(edited).toEqual(['elegibilidade-credito']);
  });

  it('CT-02: deve respeitar limites de paginação ao avançar e retroceder páginas', async () => {
    const fixture = TestBed.createComponent(EngineTableComponent);
    fixture.componentRef.setInput('engines', sampleEngines);
    fixture.componentRef.setInput('page', 1);
    fixture.componentRef.setInput('totalPages', 3);
    fixture.componentRef.setInput('totalElements', 5);

    const emittedPages: number[] = [];
    fixture.componentInstance.pageChange.subscribe((p) => emittedPages.push(p));
    await fixture.whenStable();

    const buttons = fixture.debugElement.queryAll(By.css('.pagination__controls button'));
    const prevBtn = buttons[0];
    const nextBtn = buttons[1];

    (prevBtn.nativeElement as HTMLButtonElement).click();
    (nextBtn.nativeElement as HTMLButtonElement).click();
    expect(emittedPages).toEqual([0, 2]);

    // Limite inferior: page = 0 não deve emitir
    fixture.componentRef.setInput('page', 0);
    await fixture.whenStable();
    expect((prevBtn.nativeElement as HTMLButtonElement).disabled).toBe(true);
    prevBtn.triggerEventHandler('click', null);
    expect(emittedPages).toEqual([0, 2]);

    // Limite superior: page = 2 com totalPages = 3 não deve emitir
    fixture.componentRef.setInput('page', 2);
    await fixture.whenStable();
    expect((nextBtn.nativeElement as HTMLButtonElement).disabled).toBe(true);
    nextBtn.triggerEventHandler('click', null);
    expect(emittedPages).toEqual([0, 2]);
  });
});
