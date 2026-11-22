import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { KieEnginesStore } from '../../data/kie-engines.store';
import { KieEngineListPageComponent } from './kie-engine-list.page';

describe('KieEngineListPageComponent', () => {
  let controller: HttpTestingController;
  let router: Router;
  let store: KieEnginesStore;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [KieEngineListPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    store = TestBed.inject(KieEnginesStore);
  });

  afterEach(() => {
    controller.verify();
  });

  it('CT-04 / CT-08: deve exibir área exclusiva vazia e CTA para /kie-engines/new', async () => {
    const fixture = TestBed.createComponent(KieEngineListPageComponent);
    fixture.detectChanges();

    controller
      .expectOne((r) => r.url === '/api/v1/kie-engines')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Motores DMN (Apache KIE)');
    expect(el.textContent).toContain('Nenhum motor DMN cadastrado');
    expect(el.querySelector('.state-box a[href="/kie-engines/new"]')?.textContent).toContain(
      'Cadastrar primeiro motor DMN'
    );
  });

  it('CT-05: deve listar motores DMN, buscar, ordenar, paginar e navegar no domínio /kie-engines', async () => {
    const preLoad = store.loadEngines({ search: 'credito', sort: 'name,asc' });
    controller
      .expectOne((r) => r.url === '/api/v1/kie-engines')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await preLoad;

    const fixture = TestBed.createComponent(KieEngineListPageComponent);
    fixture.detectChanges();

    const pagePayload = {
      items: [
        {
          id: 'kie-1',
          engineKey: 'credito-dmn',
          engineType: 'APACHE_KIE_DMN',
          name: 'Avaliação de Crédito DMN',
          description: 'Score DMN',
          modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
          modelName: 'CreditoPF',
          latestPublishedVersion: null,
          version: 0,
          createdAt: '2026-11-21T19:00:00Z',
          updatedAt: '2026-11-21T19:00:00Z',
        },
      ],
      page: 1,
      size: 20,
      totalElements: 30,
      totalPages: 2,
    };

    controller
      .expectOne(
        (r) =>
          r.url === '/api/v1/kie-engines' &&
          r.params.get('search') === 'credito' &&
          r.params.get('sort') === 'name,asc'
      )
      .flush(pagePayload);
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const searchInput = el.querySelector('#kie-engine-search') as HTMLInputElement;
    const sortSelect = el.querySelector('#kie-engine-sort') as HTMLSelectElement;
    expect(searchInput.value).toBe('credito');
    expect(sortSelect.value).toBe('name,asc');
    expect(el.textContent).toContain('credito-dmn');
    expect(el.textContent).toContain('APACHE_KIE_DMN');

    searchInput.value = 'fraude';
    searchInput.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    (el.querySelector('form[role="search"]') as HTMLFormElement).dispatchEvent(new Event('submit'));

    controller
      .expectOne(
        (r) =>
          r.url === '/api/v1/kie-engines' &&
          r.params.get('page') === '0' &&
          r.params.get('search') === 'fraude' &&
          r.params.get('sort') === 'name,asc'
      )
      .flush({ ...pagePayload, page: 0 });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    sortSelect.value = 'engineKey,asc';
    sortSelect.dispatchEvent(new Event('change'));
    controller
      .expectOne(
        (r) =>
          r.url === '/api/v1/kie-engines' &&
          r.params.get('page') === '0' &&
          r.params.get('sort') === 'engineKey,asc'
      )
      .flush({ ...pagePayload, page: 0 });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const nextBtn = Array.from(el.querySelectorAll('.pagination__controls button')).find((b) =>
      b.textContent?.includes('Próxima')
    ) as HTMLButtonElement;
    nextBtn.click();
    controller
      .expectOne((r) => r.url === '/api/v1/kie-engines' && r.params.get('page') === '1')
      .flush(pagePayload);
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    (el.querySelector('button[aria-label="Visualizar motor DMN credito-dmn"]') as HTMLButtonElement).click();
    (el.querySelector('button[aria-label="Editar motor DMN credito-dmn"]') as HTMLButtonElement).click();

    expect(navigateSpy).toHaveBeenNthCalledWith(1, ['/kie-engines', 'credito-dmn']);
    expect(navigateSpy).toHaveBeenNthCalledWith(2, ['/kie-engines', 'credito-dmn', 'edit']);
  });
});
