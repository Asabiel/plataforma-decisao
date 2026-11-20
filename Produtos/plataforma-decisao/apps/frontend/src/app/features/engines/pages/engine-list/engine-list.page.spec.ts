import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EngineListPageComponent } from './engine-list.page';

describe('EngineListPageComponent', () => {
  let controller: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [EngineListPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('CT-11: deve exibir estado vazio com ação para cadastrar o primeiro motor', async () => {
    const fixture = TestBed.createComponent(EngineListPageComponent);
    fixture.detectChanges();

    const req = controller.expectOne((r) => r.url === '/api/v1/engines');
    req.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Nenhum motor cadastrado');
    expect(el.querySelector('.state-box a[href="/engines/new"]')?.textContent).toContain(
      'Cadastrar primeiro motor'
    );
  });

  it('CT-02: deve exibir tabela com contagem de campos e status de publicação', async () => {
    const fixture = TestBed.createComponent(EngineListPageComponent);
    fixture.detectChanges();

    const req = controller.expectOne((r) => r.url === '/api/v1/engines');
    req.flush({
      items: [
        {
          id: 'id-1',
          engineKey: 'elegibilidade-credito',
          name: 'Elegibilidade de Crédito',
          description: 'Crédito PF',
          inputFieldCount: 3,
          outputFieldCount: 2,
          latestPublishedVersion: null,
          version: 0,
          createdAt: '2026-11-20T17:15:00Z',
          updatedAt: '2026-11-20T17:15:00Z',
        },
        {
          id: 'id-2',
          engineKey: 'alerta-fraude',
          name: 'Alerta de Fraude',
          description: null,
          inputFieldCount: 4,
          outputFieldCount: 1,
          latestPublishedVersion: 2,
          version: 3,
          createdAt: '2026-11-20T17:15:00Z',
          updatedAt: '2026-11-20T17:15:00Z',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 2,
      totalPages: 1,
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('elegibilidade-credito');
    expect(el.textContent).toContain('3 entrada(s) / 2 saída(s)');
    expect(el.textContent).toContain('Sem versão publicada');
    expect(el.textContent).toContain('alerta-fraude');
    expect(el.textContent).toContain('v2');
  });
});
