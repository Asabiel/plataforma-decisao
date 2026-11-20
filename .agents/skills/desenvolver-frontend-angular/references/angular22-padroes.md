# Padrões Modernos Angular 22+

Guia prático para manter consistência arquitetural, reatividade previsível e alta testabilidade no frontend Angular.

---

## 1. Fundamentos Obrigatórios

- **Standalone + Zoneless:** configure `provideZonelessChangeDetection()` no `app.config.ts` (ou padrão nativo zoneless do Angular 22+). Nunca use `NgModule`.
- **`ChangeDetectionStrategy.OnPush`:** obrigatório em todo componente. Com Signals + Zoneless, o template reage de forma granular sem `zone.js`.
- **Injeção com `inject()`:** prefira `private readonly service = inject(OrderService);` em vez de injeção via construtor.
- **Control Flow nativo:** use exclusivamente `@if`, `@else`, `@for (...; track item.id)`, `@switch` e `@defer` (nunca `*ngIf` ou `*ngFor`).

---

## 2. Reatividade com Signals e Stores

- Use `signal()` para estado local/store, `computed()` para derivações puras e `input()` / `input.required()` / `output()` / `model()` para API dos componentes.
- Evite `effect()` para sincronizar estado derivado que deveria ser um `computed()`; reserve `effect()` apenas para efeitos colaterais reais (ex.: persistência em `localStorage`, foco imperativo, analytics).
- Em chamadas de leitura baseadas em parâmetros reativos, avalie `httpResource` / `rxResource` ou serviços `HttpClient` encapsulados em stores tipadas.

Exemplo de Store enxuta baseada em Signals:
```typescript
@Injectable({ providedIn: 'root' })
export class OrdersStore {
  private readonly api = inject(OrdersApiService);

  private readonly _orders = signal<readonly Order[]>([]);
  private readonly _loading = signal(false);
  private readonly _error = signal<string | null>(null);

  readonly orders = this._orders.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly error = this._error.asReadonly();
  readonly isEmpty = computed(() => !this._loading() && this._orders().length === 0 && !this._error());
}
```

---

## 3. HTTP, Proxy Local e Tratamento de `ProblemDetail`

- **Proxy local (`proxy.conf.json`):**
  ```json
  {
    "/api": {
      "target": "http://localhost:8080",
      "secure": false,
      "changeOrigin": true
    }
  }
  ```
- Crie um `HttpInterceptorFn` em `core/interceptors/` para propagar `X-Correlation-Id` e normalizar respostas `application/problem+json` (RFC 9457), exibindo `detail` e erros de campo ao usuário sem expor detalhes técnicos crus.

---

## 4. Formulários e Acessibilidade

- Utilize **Reactive Forms tipados (`NonNullableFormBuilder`)** ou Signal Forms estáveis conforme disponibilidade da versão, sempre exibindo erros por campo somente após `touched` ou tentativa de submit, associados com `aria-describedby` e `aria-invalid`.
- Utilize seletores semânticos (`role`, `aria-label`, `<label>`) que também facilitem testes resilientes no Vitest e no Playwright (`getByRole`, `getByLabel`).
