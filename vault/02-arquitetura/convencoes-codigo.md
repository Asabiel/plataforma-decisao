---
tipo: arquitetura
camada: 02-arquitetura
status: ativo
atualizado_em: 2026-11-20
tags: [convencoes, codigo, git, commits, seguranca, observabilidade]
---

# Convenções de Código, Git e Segurança

Padrões compartilhados entre Backend, Frontend e automação para manter legibilidade, consistência e rastreabilidade com as histórias do Cofre.

---

## 1. Idioma e Nomenclatura

| Elemento | Convenção | Exemplo |
| :--- | :--- | :--- |
| Documentação, histórias, `RN-XXX`, mensagens de erro para usuário final | Português do Brasil (PT-BR) | `"Pedido não pode ser cancelado após expedição."` |
| Identificadores técnicos em código (classes, métodos, rotas, tópicos, campos JSON) | Inglês técnico claro (ou alinhado ao domínio se definido na visão) — manter 100% consistente em todo o projeto | `CreateOrderUseCase`, `/api/v1/orders`, `orderId` |
| Classes Java | `PascalCase` | `OrderController`, `OrderDocument`, `Money` |
| Arquivos Angular | `kebab-case.<tipo>.ts` (ou padrão Angular CLI vigente) | `order-list.page.ts`, `order-card.component.ts`, `order.service.ts` |
| Constantes e variáveis de ambiente | `UPPER_SNAKE_CASE` | `KAFKA_BOOTSTRAP_SERVERS`, `MAX_RETRY_ATTEMPTS` |

---

## 2. Git Workflow e Conventional Commits

### Branches
- `feat/US-XXX-descricao-curta`
- `fix/US-XXX-descricao-curta`
- `docs/descricao-curta`
- `chore/descricao-curta`

### Commits (Conventional Commits)
Formato: `<tipo>(<escopo>): <descrição imperativa curta>` (opcional referência `US-XXX` no corpo).

Tipos permitidos: `feat`, `fix`, `docs`, `test`, `refactor`, `build`, `ci`, `chore`.

Exemplo:
```text
feat(orders): implement order creation endpoint and domain rules

Implements RN-001 and RN-002 from US-001.
```

---

## 3. Tratamento de Erros e Logging

- **Backend REST:** todas as falhas de validação, regra de negócio e erro interno retornam `ProblemDetail` (**RFC 9457** / `application/problem+json`), sem vazar stacktraces ao cliente.
- **Domínio:** exceções semânticas específicas (ex.: `OrderCannotBeCancelledException`) mapeadas no `@RestControllerAdvice` para status HTTP adequados (`400`, `404`, `409`, `422`).
- **Logs Estruturados:** use SLF4J com contexto (`correlationId`, identificador da entidade/operação). Proibido `System.out.println` ou `console.log` solto em código de produção.
- **Nunca logar dados sensíveis:** senhas, tokens, documentos completos ou dados pessoais sensíveis (LGPD).

---

## 4. Segurança Essencial por Padrão

1. Valide entradas na borda (Bean Validation no Java + validação tipada no Angular) e revalide invariantes no Domínio.
2. Nunca versione arquivos `.env`, credenciais, chaves privadas ou segredos reais.
3. Configure CORS explicitamente para desenvolvimento local (`http://localhost:4200`) apenas via perfil `local` ou propriedades externalizadas.
4. Prefira tipos imutáveis (`record`, `List.copyOf`, `readonly` no TypeScript) para evitar mutação acidental de estado.
