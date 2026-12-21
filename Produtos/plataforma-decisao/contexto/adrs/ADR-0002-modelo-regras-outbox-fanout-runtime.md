---
id: ADR-0002
tipo: adr
camada: contexto-projeto
status: aceita
data: 2026-11-20
atualizado_em: 2026-11-20
decisores: [Equipe / Agente Arquiteto]
tags: [adr, arquitetura, decision-core, outbox, kafka, fanout, runtime, topologia]
---

# ADR-0002 — Modelo Polimórfico de Regras, Embedded Outbox, Fan-Out Kafka e Topologia Reativa

## Contexto e Declaração do Problema
Com a conclusão do backend da `US-001` (`decision-core` e `control-plane` CRUD de motores), o refinamento técnico das histórias `US-002` a `US-006` revelou quatro desafios arquiteturais transversais entre **Control Plane**, **`decision-core`** e **Execution Plane (`engine-runtime`)**:

1. **Paridade e Extensibilidade de Regras (`US-002`, `US-003`, `US-005`):** o avaliador do Sandbox e o avaliador do `engine-runtime` precisam compartilhar semântica exata para tipos numéricos, operadores por `FieldType`, empate de prioridades, fallback e campos opcionais ausentes, preservando uma abstração aberta a novos formatos futuros (ex.: CEL, Python sandboxed).
2. **Atomicidade MongoDB + Kafka em Ambiente Standalone (`US-004`):** a infraestrutura local compartilhada ([docker-compose.yml](../../../../infra/local/docker-compose.yml)) executa o MongoDB 8 em modo *standalone* (sem Replica Set), no qual transações multi-documento (`@Transactional` / `ClientSession`) não são suportadas, mantendo ainda o risco de *dual-write* ou perda de sequência numérica na publicação de versões (`RN-006`).
3. **Distribuição Broadcast (Fan-Out) e Autonomia sem Banco no Runtime (`US-004`, `US-005`):** múltiplas réplicas (`1..N` containers) podem executar o mesmo `ENGINE_KEY`. Se compartilharem o mesmo `group.id` no Kafka, apenas uma réplica receberia o evento de nova versão publicada. Além disso, o `engine-runtime` não possui MongoDB próprio (`ADR-0001`, `RN-008`), exigindo bootstrap inicial desacoplado, idempotência e tratamento de DLT em memória.
4. **Topologia Reativa e Convergência Rápida (`US-006`):** instâncias efêmeras enviam heartbeats frequentes (`10s`), exigindo atualização idempotente sem explosão de coleção `processed_events`, limpeza automática de instâncias antigas e cálculo ortogonal de conectividade (`ONLINE`/`OFFLINE`) vs sincronia de versão (`DEFASADA` / `OUT_OF_SYNC`).

---

## Fatores de Decisão
- **Compatibilidade real com MongoDB 8 standalone local e produção em Replica Set.**
- **Zero perda de eventos de publicação e entrega a 100% das réplicas vivas do `ENGINE_KEY`.**
- **Imutabilidade de snapshots publicados (`RN-006`) mesmo se o contrato do motor evoluir posteriormente.**
- **Domínio puro no `decision-core` e zero dependência de banco de dados no `engine-runtime` (`RN-008`).**
- **Simplicidade operacional no Apache Kafka 4.2.2 (KRaft) sem explosão de tópicos de retry por instância.**

---

## Opções Consideradas

### A. Consistência MongoDB + Kafka na Publicação (`US-004`)
1. **Publicação direta após `save` sem registro de pendência:** simples, porém perde eventos se o Kafka oscilar após gravar `rule_snapshots`.
2. **Transação multi-documento MongoDB + Outbox separado:** exige Replica Set obrigatório no MongoDB (quebraria no `docker-compose.yml` standalone local).
3. **Embedded Outbox no documento `rule_snapshots` + incremento atômico `$inc` em `engines`:** atomicidade no próprio documento imutável de snapshot, compatível com standalone e Replica Set.

### B. Entrega de Eventos de Publicação para Múltiplas Réplicas (`US-005`)
1. **Consumer group compartilhado por `ENGINE_KEY` (`engine-runtime.<key>`):** incorreto para cache em memória — apenas 1 réplica por partição receberia o snapshot.
2. **Consumer group exclusivo por instância (`plataforma-decisao.engine-runtime.${ENGINE_KEY}.${INSTANCE_ID}`) + bootstrap HTTP `GET /versions/latest`:** todas as réplicas recebem todos os eventos publicados e filtram por `ENGINE_KEY` em memória.

### C. Modelo de Avaliação e Precisão Numérica (`US-002`, `US-003`, `US-005`)
1. **Avaliação sobre `double` / `Object` genérico:** sujeito a imprecisão de ponto flutuante (ex.: `0.1 + 0.2`) e comparações inconsistentes (`100` `Integer` vs `100.00` `Double`).
2. **Modelo `sealed interface RuleDefinition` no `decision-core` com `BigDecimal` canônico (`compareTo`), matriz estrita `FieldType x ConditionOperator` e trace estruturado.**

---

## Decisão Tomada

1. **Modelo Polimórfico e Avaliação Determinística no `decision-core`:**
   - Adotar `sealed interface RuleDefinition permits DecisionTableDefinition` com despacho exaustivo via *pattern matching* em Java 25.
   - Adotar matriz estrita de compatibilidade `FieldType x ConditionOperator` na validação (`RN-012`, `US-002`) e normalização numérica para `BigDecimal` finito (comparação por `compareTo(...) == 0`) no avaliador (`US-003`, `US-005`).
   - Padronizar a avaliação (`RN-004`, `RN-005`, `RN-009`): condições `AND` intralinha; campo opcional ausente/nulo avalia toda condição (inclusive `NOT_EQUALS`) como `false`; empate em `HitPolicy.PRIORITY` resolve pela menor posição `order`; linhas com `enabled = false` são ignoradas; no máximo 1 linha fallback (`conditions` vazia) por tabela avaliada apenas se nenhuma linha condicional casar; cada linha declara ao menos 1 campo de saída válido; sem match e sem fallback retorna `matched = false` com `defaultOutput`.
   - Proteger a evolução de contratos quando houver rascunho ativo (`RN-011`) por meio de `EngineContractCompatibilityPort` na `US-001`, implementada na `US-002` para bloquear com `409 RN-011` remoções ou alterações de tipo de campos em uso no `DRAFT`, enquanto versões já publicadas permanecem protegidas via `contractSnapshot` imutável.

2. **Embedded Outbox e Sequenciamento Atômico (`US-004`):**
   - Na coleção `engines`, manter `publishedVersionSequence` incrementado atomicamente via `findAndModify` (`$inc: { publishedVersionSequence: 1 }`) e atualizar `latestPublishedVersion` via `$max`.
   - Persistir o snapshot imutável em `rule_snapshots` (índice único `{ engineKey: 1, versionNumber: 1 }`) já embutindo `publicationDispatch` (`status: PENDING | SENT | FAILED`, `eventId` UUID fixo, `attempts`, `lastAttemptAt`, `publishedToKafkaAt`, `lastError`).
   - Executar relay imediato em aplicação + varredura agendada (`@Scheduled`) sobre `{ "publicationDispatch.status": "PENDING" }` usando exatamente o mesmo `eventId` até confirmação de envio com `acks=all` e `enable.idempotence=true`.

3. **Snapshot Autocontido + Bootstrap HTTP + Fan-Out Kafka por Instância (`US-004`, `US-005`):**
   - Tanto `rule_snapshots` quanto o evento `plataforma-decisao.rules.published.v1` carregam o `contractSnapshot` completo daquela versão junto com `ruleDefinition` e `checksumSha256`. Assim, edições futuras do contrato na `US-001` não corrompem versões já publicadas e o runtime aplica o hot-reload sem consultar o Control Plane (`RN-008`).
   - No startup, o `engine-runtime` se inscreve no tópico com `group.id = "plataforma-decisao.engine-runtime." + engineKey + "." + instanceId` (`auto-offset-reset=latest`) e, ao receber `ConsumerStartedEvent` / `ApplicationReadyEvent` (e com retry em background caso o Portal esteja indisponível), busca `GET {CONTROL_PLANE_URL}/api/v1/engines/{ENGINE_KEY}/versions/latest`.
   - O `engine-runtime` descarta qualquer evento cujo `engineKey != ENGINE_KEY` (`RN-007`), garante idempotência sem banco via guarda monotônica (`incoming.versionNumber <= activeVersion`) + cache LRU em memória de `1.000` `eventId`s, e usa `DefaultErrorHandler` com backoff exponencial + `DeadLetterPublishingRecoverer` para `plataforma-decisao.rules.published.v1-dlt` (evitando criação dinâmica de tópicos `-retry-*` por `instanceId`).

4. **Topologia Reativa em Tempo de Leitura (`US-006`):**
   - O `engine-runtime` emite heartbeats periódicos (`HEARTBEAT_INTERVAL_MS`, padrão `10000 ms`) no tópico `plataforma-decisao.runtime.heartbeat.v1` com partition key `engineKey + ":" + instanceId`, além de disparo imediato via `SnapshotActivatedHookPort` após cada hot-reload.
   - O `control-plane` persiste em `runtime_instances` via upsert atômico em `(engineKey, instanceId)` com filtro monotônico `lastHeartbeatAt <= incoming.timestamp` e índice TTL de `24h` (`expireAfterSeconds: 86400`).
   - Os estados de conectividade (`ONLINE` / `OFFLINE`) e de sincronização (`SYNCHRONIZED` / `OUT_OF_SYNC` [`DEFASADA`] / `NO_PUBLISHED_VERSION`) são computados de forma ortogonal em tempo de leitura com `Clock` e `TOPOLOGY_HEARTBEAT_TIMEOUT_SECONDS` (padrão `30s`), permitindo que uma instância seja exibida como `ONLINE` e `DEFASADA` ou `OFFLINE` e `DEFASADA` simultaneamente (`RN-010`).

---

## Consequências

### Positivas
- **Consistência entre planos:** `decision-core` concentra contrato, validação, checksum e avaliação para Sandbox e Runtime sem duplicação.
- **Portabilidade local e produção:** funciona integralmente no MongoDB 8 standalone do `docker-compose.yml` sem perder garantias de entrega.
- **Escala horizontal real:** subir `1..N` containers para o mesmo `ENGINE_KEY` garante que todas as réplicas recebam novos snapshots em poucos segundos.
- **Topologia resiliente:** containers reciclados expiram automaticamente pelo índice TTL e heartbeats fora de ordem não regridem o estado.

### Negativas / Trade-offs e Mitigações
- **Consumer groups efêmeros por `instanceId` no Kafka:** se um container morrer, seu consumer group fica ocioso até expirar no broker (`offsets.retention.minutes`). *Mitigação:* utilizar `auto-offset-reset=latest`, semântica efêmera sem tópicos `-retry-*` dedicados e `INSTANCE_ID` previsível por container no Compose local.
- **Crescimento do payload do evento com `contractSnapshot` embutido:** *Mitigação:* limites explícitos da `US-001`/`US-002` (50 campos E/S, 500 regras, 20 condições/regra) mantêm o envelope bem abaixo do limite padrão de `1 MB` do Kafka (`< 512 KB`).
- **Eventual lacuna em falha extrema após `$inc` de sequência e antes do `insert` em `rule_snapshots`:** *Mitigação:* a publicação só incrementa `publishedVersionSequence` após todas as validações de negócio (`RN-002`, `RN-003`, `RN-006`) e verificação otimista de `rule_drafts` passarem, e o índice único `{ engineKey: 1, versionNumber: 1 }` impede colisão de versão.

---

## Links e Referências
- ADR fundacional: [ADR-0001](./ADR-0001-arquitetura-multimodulo-control-execution-plane.md)
- Histórias relacionadas: [US-001](../../historias/concluidas/US-001-cadastrar-motor-decisao.md), [US-002](../../historias/concluidas/US-002-editar-tabela-decisao-rascunho.md), [US-003](../../historias/concluidas/US-003-simular-regras-sandbox-portal.md), [US-004](../../historias/concluidas/US-004-publicar-versao-regras-e-distribuir.md), [US-005](../../historias/concluidas/US-005-executar-motor-isolado-avaliacao-rest.md), [US-006](../../historias/concluidas/US-006-heartbeat-topologia-instancias-portal.md), [US-007](../../historias/concluidas/US-007-colecao-exemplos-motores-simulacao.md)
- Infraestrutura local: [docker-compose.yml](../../../../infra/local/docker-compose.yml)
- Padrões globais: [guia-asyncapi-kafka.md](../../../../vault/02-arquitetura/contratos/guia-asyncapi-kafka.md), [padroes-arquitetura.md](../../../../vault/02-arquitetura/padroes-arquitetura.md)
