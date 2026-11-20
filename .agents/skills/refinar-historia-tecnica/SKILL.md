---
name: refinar-historia-tecnica
description: >-
  Evolui uma história de negócio com análise técnica de engenharia de software:
  arquitetura hexagonal, contratos REST OpenAPI, eventos Kafka KRaft, modelagem MongoDB,
  impacto Angular, requisitos não funcionais e decomposição em tarefas. Use quando o usuário
  pedir para refinar tecnicamente uma história, definir contratos, modelar dados ou quebrar tarefas técnicas.
---

# Refinar História Técnica (Engenharia de Software)

Esta habilidade atua como Engenheiro de Software Sênior / Arquiteto para evoluir a **Camada 2** de uma história já especificada no negócio, preparando-a para especificação BDD e implementação.

---

## Contexto Obrigatório a Carregar (Progressive Disclosure)

1. A história alvo em `Produtos/<slug>/historias/backlog/US-XXX-*.md` (Camada 1 já preenchida).
2. `Produtos/<slug>/contexto/regras-negocio.md` (apenas as `RN-XXX` citadas na história).
3. [tech-stack.md](../../../vault/02-arquitetura/tech-stack.md) — versões e ferramentas oficiais.
4. [padroes-arquitetura.md](../../../vault/02-arquitetura/padroes-arquitetura.md) — arquitetura hexagonal backend e feature-first frontend.
5. [guia-openapi-rest.md](../../../vault/02-arquitetura/contratos/guia-openapi-rest.md) e [guia-asyncapi-kafka.md](../../../vault/02-arquitetura/contratos/guia-asyncapi-kafka.md).
6. Liste e leia apenas as ADRs relevantes em `vault/02-arquitetura/adrs/` (globais) e em `Produtos/<slug>/contexto/adrs/` (específicas do produto).

---

## Passo a Passo Operacional

1. **Auditar Prontidão de Negócio:**
   - Verifique se a Camada 1 possui critérios de aceite e `RN-XXX` claros. Se houver lacuna de regra de negócio que afete contrato, persistência ou comportamento, **não invente a regra**: pergunte ou sugira atualizar primeiro com `criar-historia-negocio`.

2. **Analisar Impacto Arquitetural:**
   - Mapeie quais bounded contexts/módulos serão criados ou alterados no backend (`domain`, `application`, `adapter/in`, `adapter/out`) e no frontend (`features/<nome>`).
   - Avalie se a história introduz decisão arquitetural significativa; caso positivo, sinalize a criação de uma nova ADR a partir de [_template-adr.md](../../../vault/02-arquitetura/adrs/_template-adr.md).

3. **Especificar Contratos, Dados e UI:**
   - Consulte [padroes-contratos-rest-kafka-mongo.md](./references/padroes-contratos-rest-kafka-mongo.md) e [secao-tecnica-template.md](./resources/secao-tecnica-template.md).
   - **REST (OpenAPI):** defina método, URI `/api/v1/...`, DTOs request/response, status codes, mapeamento de `ProblemDetail` (`400`, `404`, `409`, `422`), paginação e `Idempotency-Key` se aplicável.
   - **Kafka 4 KRaft:** defina tópicos com prefixo do projeto (`<slug>.<entidade>.<evento>.v1`), partition key, schema do payload dentro do envelope padrão, política de retry + DLT e mecanismo de idempotência no consumidor (e Outbox se exigir consistência transacional com MongoDB).
   - **MongoDB 8:** defina banco isolado do projeto (`<slug>_db`), coleções, estrutura do documento, tipos de campos (ex.: `BigDecimal` / `Decimal128` para valores monetários, `Instant` UTC para datas), `@Version` se houver concorrência e **índices obrigatórios** (únicos, compostos, TTL).
   - **Angular 22+:** defina rotas, componentes Smart (`pages/`) vs Presentational (`ui/`), sinais/stores (`data/`), estados `loading`/`empty`/`error` e requisitos de acessibilidade.

4. **Definir RNFs e Decompor Tarefas Técnicas:**
   - Especifique validações de borda, segurança, logs com `correlationId`, métricas e paginação/limites.
   - Quebre o trabalho em tarefas técnicas objetivas cobrindo Backend, Frontend, Testes (Unitário/Mutação/Integração/E2E) e Documentação.

5. **Revisar Checklist e Orientar Próximo Passo:**
   - Valide tudo contra [checklist-engenharia-fullstack.md](./references/checklist-engenharia-fullstack.md).
   - Atualize a **Camada 2** da história alvo (mantendo em `backlog/` até que a Camada 3 BDD seja concluída para cumprir o DoR) e recomende acionar `garantir-qualidade` (Modo 1: BDD nas histórias).

---

## Referências e Recursos

- [Checklist de Engenharia Fullstack](./references/checklist-engenharia-fullstack.md)
- [Padrões de Contratos REST, Kafka e MongoDB](./references/padroes-contratos-rest-kafka-mongo.md)
- [Template da Seção Técnica](./resources/secao-tecnica-template.md)

---

## Critérios de Validação

- Camada 2 da história preenchida de ponta a ponta sem lacunas ("a definir") nas áreas impactadas.
- Contratos REST, Kafka e índices MongoDB aderentes aos guias do Cofre e sem uso de recursos legados (ex.: sem ZooKeeper, sem `NgModule`).
- Tarefas técnicas claras o suficiente para execução direta por `desenvolver-backend-java`, `desenvolver-frontend-angular` e `garantir-qualidade`.
