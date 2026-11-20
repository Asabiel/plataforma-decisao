---
name: desenvolver-frontend-angular
description: >-
  Desenvolve aplicações e funcionalidades frontend em Angular 22+ com Standalone Components,
  Signals, Zoneless Change Detection, ChangeDetectionStrategy.OnPush, formulários tipados e
  integração com APIs REST. Use quando o usuário pedir para criar o app Angular, construir telas,
  componentes, stores com Signals, rotas ou integrar com o backend.
---

# Desenvolver Frontend Angular (Angular 22+ Moderno)

Esta habilidade orienta o desenvolvimento de interfaces web modernas, acessíveis e fáceis de testar exclusivamente dentro da pasta do projeto alvo em `Produtos/<slug-do-projeto>/apps/frontend/`, seguindo a história refinada.

---

## Contexto Obrigatório a Carregar (Progressive Disclosure)

1. A história alvo em `Produtos/<slug>/historias/refinadas/` (ou `em-desenvolvimento/`).
2. [tech-stack.md](../../../vault/02-arquitetura/tech-stack.md) e [padroes-arquitetura.md](../../../vault/02-arquitetura/padroes-arquitetura.md).
3. [convencoes-codigo.md](../../../vault/02-arquitetura/convencoes-codigo.md).
4. Leia sempre [angular22-padroes.md](./references/angular22-padroes.md).

---

## Passo a Passo Operacional

1. **Verificar DoR e Status:**
   - Confirme o projeto alvo (`Produtos/<slug>/`). Nunca gere código na raiz ou em outro projeto.
   - Confirme que os contratos REST e impactos de UI da Camada 2 e cenários BDD da Camada 3 estão definidos na história.
   - Atualize a história em `Produtos/<slug>/historias/` para `em-desenvolvimento` caso ainda não esteja nessa pasta.

2. **Scaffold Inicial (se `Produtos/<slug>/apps/frontend/` ainda não tiver `package.json`):**
   - Crie o workspace Angular dentro de `Produtos/<slug>/apps/frontend/` com Standalone Components, Zoneless, routing, SCSS/CSS, TypeScript `strict: true` e **Vitest** como test runner padrão (conforme Angular 21+/22+ CLI).
   - Configure `proxy.conf.json` encaminhando `/api` para `http://localhost:8080` e adicione `stryker.config.json` / scripts de qualidade quando aplicável.

3. **Implementar Seguindo Arquitetura por Features:**
   - **Models (`models/`):** interfaces/types readonly alinhados ao OpenAPI e tipo `ProblemDetail`.
   - **Data / Store (`data/`):** serviços HTTP usando `inject(HttpClient)` + stores reativas com `signal()` e `computed()` expondo sinais somente-leitura (`asReadonly()`).
   - **Presentational Components (`ui/`):** componentes puros com `input()`, `output()` e `ChangeDetectionStrategy.OnPush`, sem dependência de HTTP ou Router.
   - **Smart Pages (`pages/`) & Rotas (`*.routes.ts`):** conectam a store aos componentes UI com lazy loading e gerenciamento explícito dos estados `loading`, `empty`, `success` e `error`.

4. **Garantir Acessibilidade e Qualidade Visual:**
   - Use HTML semântico (`<main>`, `<nav>`, `<button>`, `<label for="...">`), atributos ARIA quando necessário e mensagens de erro claras ligadas aos campos.
   - Escreva specs Vitest testando estado, renderização condicional, eventos e tratamento de erro `ProblemDetail`.

5. **Validar Build e Testes:**
   - Execute `npm run build` e `npm test` em `Produtos/<slug>/apps/frontend/`.
   - Recomende acionar `garantir-qualidade` para auditoria dos testes unitários, execução de mutação no StrykerJS e testes E2E com Playwright.

---

## Referências Especializadas

- [Padrões Modernos Angular 22+ (Signals, Zoneless, HTTP e Vitest)](./references/angular22-padroes.md)

---

## Critérios de Validação

- Zero `NgModule`, zero `BehaviorSubject` desnecessário para estado de UI e `ChangeDetectionStrategy.OnPush` em todos os componentes.
- `npm run build` e `npm test` executam sem erros nem warnings críticos de TypeScript/Template.
- Todos os estados (`loading`, `empty`, `error`, `success`) tratados com acessibilidade.
