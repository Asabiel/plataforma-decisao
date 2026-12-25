---
tipo: estado-sessao
camada: contexto-projeto
status: ativo
atualizado_em: 2026-12-25
---

# Estado da Sessão — Plataforma Interna de Decisão

## 1. Situação Geral

- **Branch / HEAD:** `master` — commit da Onda 3 (`EP-008: US-025 a US-027`, sobre `5615422`), **não publicado (`git push` não executado)**.
- **Caminho físico do repositório:** `C:\Users\parai\Documents\Projetos\Desenvolvimento` (migrado do driver virtual OneDrive).
- **Épicos concluídos:** `EP-001` a `EP-007` e **`EP-008` (Onda 3: `US-025` a `US-027`)**.
- **Histórias concluídas:** `US-001` a `US-027` em `historias/concluidas/`.
- **Regras de negócio ativas:** `RN-001` a `RN-028`.
- **Regras propostas (próxima onda):** `RN-029` a `RN-031`.
- **ADRs aceitas:** `ADR-0001` a `ADR-0009`.
- **Ambiente local:** parado e portas liberadas (`ALL_PORTS_FREE`: `4200, 8080, 8088, 27017, 9092, 8085, 8086`) após smoke live e `docker compose down` (sem `-v`).

---

## 2. Baseline de Qualidade Verificado (`EP-008` — Onda 3)

- **Pureza hexagonal:** `HEXAGONAL_PURITY_OK` (`0` imports proibidos nos 5 módulos).
- **Maven `verify` (todos os 5 módulos + Testcontainers `mongo:8` e `apache/kafka:4.2.2`):** **`489/489`** (`0` falhas, `0` erros, `0` skips)
  - `decision-core`: `97` testes
  - `control-plane`: `256` unitários/`@WebMvcTest` + `23` ITs (incluindo `Onda3ScaleAnalyticsConnectorsIT` e `TopologyControlPlaneIT`)
  - `engine-runtime`: `52` unitários/`@WebMvcTest` + `1` IT (`EngineRuntimeIT`)
  - `kie-engine-runtime`: `51` unitários/`@WebMvcTest` + `1` IT (`KieEngineRuntimeIT`)
  - `decision-gateway`: `7` unitários/`@WebMvcTest` + `1` IT (`DecisionGatewayIT`)
- **PITest (threshold `>= 80%`, sem exclusões):**
  - `decision-core`: **`80%`** (`871/1094`, linha `95%`, força `81%`)
  - `decision-gateway`: **`93%`** (`62/67`, linha `100%`, força `93%`)
  - `control-plane`: **`80%`** (`1259/1566`, linha `97%`, força `83%`)
  - `engine-runtime`: **`80%`** (`167/208`, linha `99%`, força `81%`)
  - `kie-engine-runtime`: **`83%`** (`198/239`, linha `99%`, força `83%`)
- **Frontend Angular 22.3.0:**
  - Vitest: **`74/74` arquivos, `187/187` testes**
  - `ng build`: Initial total **`305.74 kB` (`83.14 kB` gzip)** (`< 500 kB`)
  - StrykerJS focado Onda 3 (`analytics`, `connectors` stores/APIs): **`90.55%`** (`115` mortos, `12` sobreviventes, `0` sem cobertura)
  - Playwright E2E: **`18/18`** (incluindo `e2e/onda3-scale-analytics-connectors.spec.ts`)
- **Smoke live:** `decision-gateway` (`:8088`) `/actuator/health` `200 UP`, `/api/v1/gateway/routes` `200 []`; `control-plane` (`:8080`, perfil `local`) `/actuator/health` `200 UP` (`kieDmn 10.2.0`, `mongo`, `livenessState`, `readinessState`), `/api/v1/connectors` `200`, `/api/v1/engines` `200`.

---

## 3. Próximo Passo para Retomar

Iniciar a **Onda 4 (`EP-009` — Decision Intelligence Híbrida e Ciclo de Vida Multi-Ambiente)**:

1. **DoR / BDD (Camada 3)** e mover de `historias/backlog/` para `historias/em-desenvolvimento/`:
   - `US-028` — Modelos preditivos ML (`PMML` e `ONNX`) versionados (`RN-029`)
   - `US-029` — Assistente de autoria por IA (somente `DRAFT`) e análise contrafactual (`RN-030`)
   - `US-030` — Multi-tenancy lógico, pacotes de promoção assinados (`DEV→HML→PRD`) e GitOps (`RN-031`)
2. Seguir o ciclo completo: `decision-core` → `control-plane` / runtimes → Frontend Angular 22+ → quality gates → docs / `RN-029..031` → `EP-009` concluído.

---

## 4. Notas Operacionais para Retomada

- **Java / Maven (PowerShell 5.1):** exportar sempre `$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'; $env:Path = "$env:JAVA_HOME\bin;$env:Path"` antes de `.\mvnw.cmd`; usar `;` (não `&&`/`||`) e `npm.cmd`/`npx.cmd`.
- **Mockito `-javaagent`:** já configurado no `pom.xml` pai (`byte-buddy-agent` + `maven-dependency-plugin:properties`) e nos `<jvmArgs>` do PITest.
- **Docker Desktop:** no PowerShell não-interativo, execute `docker desktop start` → `.\mvnw.cmd verify` → `docker compose -f infra/local/docker-compose.yml up -d` → smoke live → `docker compose down` (sem `-v`) dentro de **uma única execução de shell**.
- **StrykerJS `--mutate`:** não usar chaves `{data,models}` (o CLI quebra na vírgula); passar globs planos separados por vírgula.
- **Contrato de políticas de motor:** `staticAnalysisPolicy`, `regressionGatePolicy`, `governancePolicy` e `auditPolicy` ficam no **topo** do JSON em `PUT /api/v1/engines/{key}` e `PUT /api/v1/kie-engines/{key}` (e nas respectivas respostas), não aninhados em `policies`.
- **Draft otimista:** `PUT /api/v1/engines/{key}/draft` usa o campo `"version"` (não `"expectedVersion"`).
- **Testes de integração com Kafka (`TopologyControlPlaneIT`):** sempre verificar `if (container.isRunning())` antes de `ContainerTestUtils.waitForAssignment(container, 1)`, pois listeners de outros contextos têm `autoStartup=false`.
