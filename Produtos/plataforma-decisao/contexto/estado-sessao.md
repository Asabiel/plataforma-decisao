---
tipo: estado-sessao
camada: contexto-projeto
status: ativo
atualizado_em: 2026-12-25
---

# Estado da Sessão — Plataforma Interna de Decisão

## 1. Situação Geral

- **Branch / HEAD:** `master` — commit da Onda 2 (`EP-007: US-022 a US-024`, sobre `f2fa81b`), **não publicado (`git push` não executado)**.
- **Caminho físico do repositório:** `C:\Users\parai\Documents\Projetos\Desenvolvimento` (migrado do driver virtual OneDrive).
- **Épicos concluídos:** `EP-001`, `EP-002`, `EP-003`, `EP-004`, `EP-005`, `EP-006` (Onda 1: `US-018` a `US-021`) e **`EP-007` (Onda 2: `US-022` a `US-024`)**.
- **Histórias concluídas:** `US-001` a `US-024` em `historias/concluidas/`.
- **Regras de negócio ativas:** `RN-001` a `RN-025`.
- **Regras propostas (próximas ondas):** `RN-026` a `RN-031`.
- **ADRs aceitas:** `ADR-0001` a `ADR-0007`.
- **Ambiente local:** parado e portas liberadas (`ALL_PORTS_FREE`: `4200, 8080, 27017, 9092, 8085, 8086`) após smoke live e `docker compose down` (sem `-v`).

---

## 2. Baseline de Qualidade Verificado (`EP-007` — Onda 2)

- **Pureza hexagonal:** `HEXAGONAL_PURITY_OK` (`0` imports proibidos em `decision-core` e `control-plane/.../{domain,application}`).
- **Maven `verify` (todos os 4 módulos + Testcontainers `mongo:8` e `apache/kafka:4.2.2`):** **`456/456`** (`0` falhas, `0` erros, `0` skips)
  - `decision-core`: `84` testes
  - `control-plane`: `249` unitários/`@WebMvcTest` + `22` ITs (incluindo `Onda2ExperimentationExplainabilityIT` e `TopologyControlPlaneIT`)
  - `engine-runtime`: `50` unitários/`@WebMvcTest` + `1` IT
  - `kie-engine-runtime`: `49` unitários/`@WebMvcTest` + `1` IT
- **PITest (threshold `>= 80%`, sem exclusões):**
  - `decision-core`: **`81%`** (`666/825`, linha `95%`)
  - `control-plane`: **`80%`** (`1124/1405`, linha `97%`, força `83%`)
  - `engine-runtime`: **`86%`** (`111/129`, linha `100%`, `0` sem cobertura)
  - `kie-engine-runtime`: **`85%`** (`135/159`, linha `100%`, `0` sem cobertura)
- **Frontend Angular 22.3.0:**
  - Vitest: **`70/70` arquivos, `180/180` testes**
  - `ng build`: Initial total **`301.15 kB` (`82.58 kB` gzip)** (`< 500 kB`)
  - StrykerJS focado Onda 2 (`experiments`, `backtesting`, `audit` stores/models): **`83.80%`** (`119` mortos, `23` sobreviventes, `0` sem cobertura; todos `>= 75%`)
  - Playwright E2E: **`17/17`** (incluindo `e2e/onda2-experimentation-explainability.spec.ts`)
- **Smoke live `control-plane`:** `/actuator/health` `UP` (`kieDmn 10.2.0`, `mongo`, `livenessState`, `readinessState`), `/api/v1/engines` `HTTP 200`, `/api/v1/audit/decisions` `HTTP 200`, `/api/v1/topology` `HTTP 200`.

---

## 3. Próximo Passo para Retomar

Iniciar a **Onda 3 (`EP-008` — Escala Orientada a Eventos, Analytics e Conectividade)**:

1. **DoR / BDD (Camada 3)** e mover de `historias/backlog/` para `historias/em-desenvolvimento/`:
   - `US-025` — Avaliação assíncrona via Kafka e Gateway central stateless (`RN-026`)
   - `US-026` — *Decision Analytics* (*hit-rate* por regra, regras mortas e alertas de *drift*) (`RN-027`)
   - `US-027` — Conectores gerenciados de enriquecimento pré-avaliação com cache e fallback (`RN-028`)
2. Seguir o ciclo completo: `decision-core` → `control-plane` / runtimes → Frontend Angular 22+ → quality gates → docs / `RN-026..028` → `EP-008` concluído.

### Backlog Posterior (Camadas 1 e 2 já refinadas)
- **Onda 4 (`EP-009`):** `US-028` (`RN-029`), `US-029` (`RN-030`), `US-030` (`RN-031`)

---

## 4. Notas Operacionais para Retomada

- **Java / Maven (PowerShell 5.1):** exportar sempre `$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'; $env:Path = "$env:JAVA_HOME\bin;$env:Path"` antes de `.\mvnw.cmd`; usar `;` (não `&&`/`||`) e `npm.cmd`/`npx.cmd`.
- **Mockito `-javaagent`:** já configurado no `pom.xml` pai (`byte-buddy-agent` + `maven-dependency-plugin:properties`) e nos `<jvmArgs>` do PITest.
- **Docker Desktop:** no PowerShell não-interativo, execute `docker desktop start` → `.\mvnw.cmd verify` → `docker compose -f infra/local/docker-compose.yml up -d` → smoke live → `docker compose down` (sem `-v`) dentro de **uma única execução de shell**.
- **StrykerJS `--mutate`:** não usar chaves `{data,models}` (o CLI quebra na vírgula); passar globs planos separados por vírgula.
- **Contrato de políticas de motor:** `staticAnalysisPolicy`, `regressionGatePolicy`, `governancePolicy` e `auditPolicy` ficam no **topo** do JSON em `PUT /api/v1/engines/{key}` e `PUT /api/v1/kie-engines/{key}` (e nas respectivas respostas), não aninhados em `policies`.
- **Draft otimista:** `PUT /api/v1/engines/{key}/draft` usa o campo `"version"` (não `"expectedVersion"`).
- **Testes de integração com Kafka (`TopologyControlPlaneIT`):** sempre verificar `if (container.isRunning())` antes de `ContainerTestUtils.waitForAssignment(container, 1)`, pois listeners de outros contextos têm `autoStartup=false`.
