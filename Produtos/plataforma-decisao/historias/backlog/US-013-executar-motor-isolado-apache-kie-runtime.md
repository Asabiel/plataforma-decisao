---
id: US-013
epico: EP-003
titulo: "Criar microsserviço isolado kie-engine-runtime (Apache KIE) com pré-compilação em hot-reload e avaliação REST"
status: backlog
prioridade: alta
regras_negocio: [RN-006, RN-007, RN-008, RN-014, RN-015]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
tags: [historia, apache-kie, dmn, kie-engine-runtime, kafka, hot-reload, rest, ep-003]
---

# US-013 — Criar microsserviço isolado `kie-engine-runtime` (Apache KIE) com pré-compilação em hot-reload e avaliação REST

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Para executar decisões DMN em produção com **isolamento físico por motor** e **baixa latência síncrona**, a plataforma precisa de um novo microsserviço de Execution Plane dedicado ao Apache KIE (`kie-engine-runtime`), parametrizável por container via `ENGINE_KEY` e totalmente independente de banco de dados (`Zero MongoDB`, mantendo autonomia quando o Portal estiver offline).

Como a compilação de XML `.dmn` e expressões FEEL possui custo relevante de CPU (*cold start*), a arquitetura deve mitigar qualquer impacto na latência das aplicações consumidoras (`PER-03`) garantindo que **toda compilação DMN ocorra apenas na inicialização e no *hot-reload*** — nunca durante uma requisição síncrona de avaliação.

### 1.2 Narrativa da História
- **Como** Sistema Consumidor (`PER-03`) e Engenheiro de Plataforma (`PER-02`)
- **Quero** provisionar containers isolados baseados em Apache KIE DMN configurados apenas por `ENGINE_KEY`, recebendo versões publicadas em *hot-reload* com pré-compilação em memória e atendendo avaliações REST síncronas sem dependência de MongoDB
- **Para que** minhas aplicações consumam decisões DMN complexas (DRD, Scorecard, FEEL) com alta disponibilidade, autonomia offline e latência previsível de execução aquecida.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`, `RN-007`: Execução exclusiva de snapshots `.dmn` publicados do próprio `ENGINE_KEY`, ignorando eventos de outros motores.
- `RN-008`: Autonomia total de avaliação síncrona em memória caso o Control Plane fique indisponível após a carga inicial.
- `RN-014`, `RN-015` *(propostas)*: Verificação anti-XXE, checagem SHA-256 e **pré-compilação do `DMNRuntime` fora do caminho de avaliação síncrona**, trocando a referência ativa de forma atômica e monotônica.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Template configurável e zero MongoDB:** O novo módulo de runtime exige `ENGINE_KEY` válido (`kebab-case`) no startup, suporta `INSTANCE_ID` configurável, não possui dependências nem conexão com MongoDB e inicia saudável (`/actuator/health` `UP`) mesmo antes da primeira publicação, respondendo `503 ENGINE_NOT_READY` na avaliação até carregar um snapshot válido.
- `CA-02` **Bootstrap HTTP + Fan-out Kafka com pré-compilação:** No startup, busca a versão `latest` publicada do seu `ENGINE_KEY` no Control Plane (com retentativa em background se offline) e escuta em *fan-out* (`group.id` por instância) o tópico de publicações DMN. Ao receber um snapshot válido, valida `ENGINE_KEY` (`RN-007`), verifica integridade SHA-256, protege contra XXE, **pré-compila o modelo DMN em memória** e realiza troca atômica e estritamente monotônica (`incoming.version > activeVersion`) com cache idempotente de eventos.
- `CA-03` **Resiliência a mensagens inválidas (DLT):** Payloads malformados, XML com XXE, checksum SHA-256 divergente ou DMN não compilável são encaminhados ao Dead Letter Topic dedicado após política controlada, preservando intacta a versão ativa em memória sem degradar avaliações em curso.
- `CA-04` **Avaliação síncrona REST de alta previsibilidade:** `POST /api/v1/evaluate` avalia o mapa de entrada usando exclusivamente o modelo já pré-compilado em memória (permitindo opcionalmente selecionar `decisionNames` ou retornar todas as decisões finais do DRD), retornando `engineKey`, `engineType`, `ruleVersion`, `instanceId`, resultados por decisão, alertas/mensagens DMN e `evaluationTimeMs`; `GET /api/v1/runtime/info` expõe o snapshot ativo.
- `CA-05` **Autonomia offline (`RN-008`), LGPD e empacotamento:** Avaliações continuam retornando `200 OK` mesmo com Control Plane indisponível após carga inicial; payloads de entrada e saída nunca são gravados em logs; entrega inclui `Dockerfile` não-root com healthcheck e métricas Prometheus de versão ativa, avaliações, latência e tempo de compilação no reload.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Novo módulo backend isolado `apps/backend/kie-engine-runtime/` construído em Arquitetura Hexagonal com `kie-dmn-core` embarcado (sem starters Spring Boot legados).
  - Endpoints `/api/v1/evaluate` e `/api/v1/runtime/info`, consumer Kafka *fan-out* + DLT, bootstrap HTTP, autonomia offline, métricas e `Dockerfile`.
- **Não inclui (fora de escopo desta fatia):**
  - Emissão de heartbeats KIE e integração com painel de topologia (`US-014`).
  - Avaliação assíncrona via tópicos Kafka (`input.v1` -> `evaluated.v1`).
- **Diretriz de Mitigação:** utilizar `kie-dmn-core` puro em Java 25 / Spring Boot 4.2 compilando o `DMNRuntime` apenas na borda de carga/*hot-reload*, mantendo o caminho síncrono `/evaluate` livre de parsing XML e livre de I/O externo.
- **Dependências:** `US-012` (`Publicação Imutável DMN e Kafka`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
> *(A preencher na etapa de refinamento técnico via skill `refinar-historia-tecnica`)*

### 2.1 Análise de Impacto Arquitetural
*(Pendente)*

### 2.2 Contratos REST (OpenAPI)
*(Pendente)*

### 2.3 Mensageria Kafka (KRaft)
*(Pendente)*

### 2.4 Modelagem MongoDB
*(Pendente)*

### 2.5 Impacto Frontend Angular 22+
*(Pendente)*

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
*(Pendente)*

### 2.7 Decomposição em Tarefas Técnicas
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
> *(A preencher na etapa BDD / DoR via skill `garantir-qualidade`)*

### 3.1 Cenários BDD (Gherkin)
*(Pendente)*

### 3.2 Matriz de Rastreabilidade
*(Pendente)*

### 3.3 Alvos de Qualidade e Mutação
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [ ] Novo módulo `kie-engine-runtime` implementado sem MongoDB e validado em Java 25 / Spring Boot 4.2
- [ ] Testes unitários verdes, mutação PITest (`>= 80%`) e integração Testcontainers (`Kafka 4.2.2`) verdes
- [ ] Referência REST/Kafka e `Dockerfile` documentados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:** `<registrar resultados reais após execução>`
- **Arquivos atualizados no Projeto / Cofre:** `<links>`
