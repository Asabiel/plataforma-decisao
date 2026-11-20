# Checklist de Engenharia Fullstack (Refinamento Técnico)

Antes de considerar a Camada 2 concluída, valide todos os tópicos aplicáveis à história:

## 1. Domínio e Arquitetura Hexagonal (Backend)
- [ ] Regras de negócio (`RN-XXX`) alocadas no `domain/` (entidades, value objects, serviços de domínio) sem acoplamento a Spring, Mongo ou Kafka?
- [ ] Portas de entrada (`in`) e saída (`out`) explicitadas com contratos claros?
- [ ] Mapeamento explícito entre Domain Model, DTOs Web/Kafka e `@Document` MongoDB?

## 2. Contratos REST (OpenAPI)
- [ ] Endpoints seguem `/api/v1/<recurso-no-plural>` e verbos/status HTTP semânticos?
- [ ] Erros de validação e negócio mapeados para `ProblemDetail` (RFC 9457) com código de erro rastreável?
- [ ] Paginação/ordenação e limites máximos definidos para endpoints de listagem?
- [ ] Cabeçalhos `X-Correlation-Id` e `Idempotency-Key` considerados onde necessário?

## 3. Mensageria Apache Kafka 4 (KRaft)
- [ ] Tópicos seguem `<contexto>.<entidade>.<evento>.v1` e usam envelope padrão?
- [ ] Partition key definida (geralmente `aggregateId`) para ordenação por entidade?
- [ ] Estratégia de `@RetryableTopic` e DLT definida (distinguindo erros transientes de permanentes)?
- [ ] Idempotência do consumidor desenhada (controle por `eventId` no MongoDB)?
- [ ] Risco de dual-write MongoDB + Kafka mitigado (ex.: Outbox Pattern quando aplicável)?

## 4. Persistência MongoDB 8
- [ ] Estrutura do documento adequada aos padrões de consulta (embedding vs referência)?
- [ ] Tipos monetários (`Decimal128`/`BigDecimal`) e datas (`Instant` UTC) especificados corretamente?
- [ ] Todos os índices de busca, unicidade e TTL explicitados?
- [ ] Controle de concorrência otimista (`@Version`) avaliado para fluxos de atualização concorrente?

## 5. Frontend Angular 22+
- [ ] Rota(s) definida(s) com lazy loading em `features/<domínio>/`?
- [ ] Separação clara entre Smart Components (`pages/`), Presentational Components (`ui/`) e Store/Service (`data/`) com Signals?
- [ ] Estados `loading`, `empty`, `error` (`ProblemDetail`) e acessibilidade (labels, foco, teclado, contraste) especificados?

## 6. Requisitos Não Funcionais e Operação
- [ ] Validações de entrada na borda e autorização/permissões da persona verificadas?
- [ ] Logs estruturados sem dados sensíveis (LGPD) e com `correlationId`?
- [ ] Necessidade de nova ADR avaliada?
