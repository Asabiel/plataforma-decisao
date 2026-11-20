import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { EnginesStore } from '../../data/engines.store';
import { EngineListPageComponent } from './engine-list.page';

describe('EngineListPageComponent', () => {
  let controller: HttpTestingController;
  let router: Router;
  let store: EnginesStore;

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
    router = TestBed.inject(Router);
    store = TestBed.inject(EnginesStore);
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

  it('CT-02: deve exibir tabela, sincronizar busca/ordenação/paginação e navegar para detalhes e edição', async () => {
    const preLoad = store.loadEngines({ search: 'credito', sort: 'name,asc' });
    controller.expectOne((r) => r.url === '/api/v1/engines').flush({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });
    await preLoad;

    const fixture = TestBed.createComponent(EngineListPageComponent);
    fixture.detectChanges();

    const pagePayload = {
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
      page: 1,
      size: 20,
      totalElements: 42,
      totalPages: 3,
    };

    const initReq = controller.expectOne(
      (r) =>
        r.url === '/api/v1/engines' &&
        r.params.get('search') === 'credito' &&
        r.params.get('sort') === 'name,asc'
    );
    initReq.flush(pagePayload);
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const searchInput = el.querySelector('#engine-search') as HTMLInputElement;
    const sortSelect = el.querySelector('#engine-sort') as HTMLSelectElement;
    expect(searchInput.value).toBe('credito');
    expect(sortSelect.value).toBe('name,asc');

    expect(el.textContent).toContain('elegibilidade-credito');
    expect(el.textContent).toContain('3 entrada(s) / 2 saída(s)');
    expect(el.textContent).toContain('Sem versão publicada');
    expect(el.textContent).toContain('alerta-fraude');
    expect(el.textContent).toContain('v2');

    // Busca via submit reseta para página 0 mantendo sort atual
    searchInput.value = 'fraude';
    searchInput.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    (el.querySelector('form[role="search"]') as HTMLFormElement).dispatchEvent(new Event('submit'));

    const searchReq = controller.expectOne(
      (r) =>
        r.url === '/api/v1/engines' &&
        r.params.get('page') === '0' &&
        r.params.get('search') === 'fraude' &&
        r.params.get('sort') === 'name,asc'
    );
    searchReq.flush(pagePayload);
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    // Alteração de ordenação reseta para página 0 e aplica novo sort
    sortSelect.value = 'engineKey,asc';
    sortSelect.dispatchEvent(new Event('change'));
    const sortReq = controller.expectOne(
      (r) =>
        r.url === '/api/v1/engines' &&
        r.params.get('page') === '0' &&
        r.params.get('sort') === 'engineKey,asc'
    );
    sortReq.flush(pagePayload);
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    // Paginação dispara loadEngines com página selecionada
    const nextBtn = Array.from(el.querySelectorAll('.pagination__controls button')).find((b) =>
      b.textContent?.includes('Próxima')
    ) as HTMLButtonElement;
    nextBtn.click();
    const pageReq = controller.expectOne(
      (r) => r.url === '/api/v1/engines' && r.params.get('page') === '2'
    );
    pageReq.flush(pagePayload);
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    // Navegação para detalhes e edição
    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const viewBtn = el.querySelector(
      'button[aria-label="Visualizar motor elegibilidade-credito"]'
    ) as HTMLButtonElement;
    const editBtn = el.querySelector(
      'button[aria-label="Editar motor elegibilidade-credito"]'
    ) as HTMLButtonElement;
    viewBtn.click();
    editBtn.click();

    expect(navigateSpy).toHaveBeenNthCalledWith(1, ['/engines', 'elegibilidade-credito']);
    expect(navigateSpy).toHaveBeenNthCalledWith(2, ['/engines', 'elegibilidade-credito', 'edit']);
  });
});
