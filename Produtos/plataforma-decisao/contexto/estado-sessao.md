---
tipo: estado-sessao
camada: contexto-projeto
status: ativo
atualizado_em: 2026-12-26
---

# Estado da Sessão — Plataforma Interna de Decisão

## 1. Situação Geral

- **Última atividade em 26/12/2026** — Revisão final de código concluída e validada (`continuidade-kind.mjs`, `DemoTracker.java`/`rodada.mjs`, `app.async-evaluation.concurrency` nos `application.yml`, centralização de `LOCALE_ID: 'pt-BR'` em `app.config.ts`, limpeza de `.log` residuais em `apps/frontend/` e movimentação de `US-031`..`US-035` para `historias/concluidas/`).

- **Git:** `master` sincronizado com `origin/master` após `c5b5854` (`EP-010`/`EP-011`) + commit atual dos ajustes da revisão final e fechamento de `US-031`..`US-035`. Histórico anterior: `97e8764` (demo de quatro motores), `ea6c2bd` (auditoria pós-Onda 4 e revalidação 12 fases) e `7e6942d` (Onda 4).
- **Caminho físico do repositório:** `C:\Users\parai\Documents\Projetos\Desenvolvimento` (nunca usar caminho virtual OneDrive).
- **Épicos concluídos:** **`EP-001` a `EP-011`** (`0` em backlog / refinadas / em-desenvolvimento).
- **Histórias concluídas:** **`US-001` a `US-035`** em `historias/concluidas/` (`backlog: 0`, `refinadas: 0`, `em-desenvolvimento: 0`).
- **Regras de negócio ativas:** **`RN-001` a `RN-031`** (`0` propostas pendentes).
- **ADRs aceitas:** **`ADR-0001` a `ADR-0012`**.
- **Repositórios satélites oficiais (revisão obrigatória em mudanças de runtime/gateway/Kafka/K8s):** [Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) (`NATIVE`, `9523897`) e [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm) (`APACHE_KIE_DMN`, `d4228ff`) — catálogo e matriz anti-drift em `docs/repositorios-exemplo-producao.md`.
- **Ambiente local** — A demo foi encerrada após resposta explícita do usuário. O script confirmou `ALL_PORTS_FREE`. A rede compartilhada permaneceu em uso pelo cluster Kind.

---

## 2. Baseline de Qualidade Registrado (`EP-009` — Onda 4)

- **Pureza hexagonal:** `HEX_VIOLATIONS=0` (`0` imports proibidos nos 5 módulos).
- **Maven `verify` (todos os 5 módulos + Testcontainers `mongo:8` e `apache/kafka:4.2.2`):** **`511/511`** (`0` falhas, `0` erros, `0` skips)
  - `decision-core`: `108` unitários
  - `control-plane`: `264` unitários/`@WebMvcTest` + `24` ITs (incluindo `Onda4DecisionIntelligenceMultiTenantIT` e todos os ITs de Ondas 1–3 com índices compostos `idx_*_tenant_*`)
  - `engine-runtime`: `53` unitários/`@WebMvcTest` + `1` IT (`EngineRuntimeIT`)
  - `kie-engine-runtime`: `52` unitários/`@WebMvcTest` + `1` IT (`KieEngineRuntimeIT`)
  - `decision-gateway`: `7` unitários/`@WebMvcTest` + `1` IT (`DecisionGatewayIT`)
- **PITest (threshold `>= 80%`, sem exclusões):**
  - `decision-core`: **`80%`** (`1306/1623`, linha `95%`, força `81%`)
  - `control-plane`: **`81%`** (`1444/1781`, linha `97%`, força `83%`)
  - `engine-runtime`: **`80%`** (`192/241`, linha `99%`, força `80%`)
  - `kie-engine-runtime`: **`80%`** (`217/272`, linha `99%`, força `80%`)
  - `decision-gateway`: **`93%`** (`62/67`, linha `100%`, força `93%`)
- **Frontend Angular 22.3.0:**
  - Vitest: **`86/86` arquivos, `202/202` testes**
  - `ng build`: Initial total **`308.04 kB` (`83.86 kB` gzip)** (`< 500 kB`)
  - StrykerJS focado Onda 4 (`core/tenant`, `ml-models`, `promotions`, `tenants`, `gitops`, `ai-assistant`): **`80.69%`** (`163` mortos, `36` sobreviventes, `3` sem cobertura; cobertos **`81.91%`**)
  - Playwright E2E: **`19/19`** (incluindo `e2e/onda4-decision-intelligence-multitenancy.spec.ts`), `PORT_4200_FREE`
- **Smoke live sobre volume MongoDB real (pré-Onda 4 migrado):**
  - `control-plane` (`:8080`, perfil `local`): `/actuator/health` `200 UP`, `/api/v1/tenants` `200` (contendo `default`), `/api/v1/ml-models` `200 []`, `/api/v1/promotions/history` `200 []`, `/api/v1/engines` `200` (motores legados preservados, ex.: `analise-fraude-transacao`).
  - `decision-gateway` (`:8088`, perfil `local`): `/actuator/health` `200 UP`, `/api/v1/gateway/routes` `200 []`.

---

## 3. Últimas Evidências Locais

- **Revalidação integrada (25/12/2026):** 12 de 12 fases aprovadas, incluindo 15 rotas do Portal sem HTTP 5xx. Relatório local `evidencias-revalidacao/20261225-205635/relatorio-revalidacao.md`. Consulte o [guia de revalidação](../docs/revalidacao-completa-sistema.md).
- **Demo de quatro motores (25/12/2026):** 2.907 amostras JMeter sem erros em 15 s, com alvo de 50 TPS por motor e taxas observadas entre 47,06 e 49,69 TPS. Os contadores dos runtimes coincidiram com as amostras por motor. Nos fluxos assíncronos, o JMeter mede até a confirmação de publicação no Kafka. Relatório local `evidencias-demo/20261225-225808/resumo-demo.md`. Consulte o [guia da demo](../demo-4-motores/README.md).

## 4. EP-010 — Operação e continuidade

As histórias [US-031 a US-034](./epicos/EP-010-operacao.md) tratam de correlação Kafka, totais da rodada, continuidade no Kind e Topologia. A demo padrão dura 300 s e aguarda uma decisão explícita ao final. Na execução pelo Codex, seguir o [guia](../demo-4-motores/README.md) e perguntar no chat antes de encerrar.

- A rodada de integração de 30 s `20261225-234021` conciliou 5.924 envios e decisões, incluindo 3.031 via Kafka, sem falhas, duplicatas ou ausências. O p95 até a decisão ficou em 3.501,202 ms no Nativo e 4.449,972 ms no DMN. Houve testes do Portal simultâneos na máquina. A rodada valida a coleta e não estabelece capacidade de produção.
- O [ensaio de continuidade](../docs/continuidade-kind.md) `pd-ha-1fc2caa7` observou quatro réplicas entre 481 e 523 ms e 379 avaliações sem erro. O relatório está em `evidencias-revalidacao/pd-ha-1fc2caa7/continuidade.json`.

- A demo foi encerrada por solicitação do usuário. A Topologia implementada passou em 204 testes unitários e 19 testes Playwright com mocks. O relatório local do Stryker para Topologia e layout registrou 70,39% (162 mutantes eliminados, 2 timeouts, 54 sobreviventes, 15 sem cobertura e 69 erros de compilação excluídos). A meta de 75% segue pendente. Priorizar os testes da página de Topologia e da store, que concentram 49 dos 69 casos sobreviventes ou sem cobertura.

## 5. EP-011 — Portal por tarefa

O [plano](./epicos/EP-011-portal.md) e a [US-035](../historias/concluidas/US-035-portal.md) registram a implementação concluída. O Portal abre em `/overview` e usa o contexto do tenant. As 13 entradas compartilham navegação, tipografia, controles e estados responsivos. Os editores nativo e DMN continuam isolados. A demo mantém o acesso direto à Topologia.

- A visão geral ordena por incidentes e volume. A janela de 60 s e os totais da rodada têm recortes distintos. A tela de Continuidade usa a leitura atual. Evidências abre o JSON de um ensaio local sem transmiti-lo.
- Após os ajustes da revisão final (26/12/2026):
  - `apps/frontend/src/app/app.config.ts`, `features/operations/overview.ts` (`implements OnInit`) e `features/operations/run.ts`: registro de locale `pt-BR` e `LOCALE_ID` centralizados em `app.config.ts`.
  - Build de produção aprovado com **`336.82 kB`** iniciais e **`91.50 kB`** de transferência estimada.
  - Vitest aprovou **`215/215`** testes em **`88/88`** arquivos.
  - Backend runtimes (`.\mvnw.cmd -pl engine-runtime,kie-engine-runtime test`): **`53/53`** e **`52/52`** (`0` falhas), após inclusão de `app.async-evaluation.concurrency: ${APP_ASYNC_EVALUATION_CONCURRENCY:1}` nos dois `application.yml`.
  - `demo-4-motores/jmeter/DemoTracker.java` (+ `DemoTrackerTest.java`) e `demo-4-motores/rodada.mjs`: guarda contra `motor == null`, retry (3 tentativas + fallback `REPLACE_EXISTING`) e validação de argumentos/retry de leitura validados (`DemoTrackerTest` + `node --check`).
  - `e2e-suite/continuidade-kind.mjs`: regex `replace(/<\/(?:dmn:)?definitions>/, '<!-- v2 -->$&')` validada (`DMN_V2_REGEX_OK` + `node --check`).
  - Limpeza de 7 arquivos `.log` residuais em `apps/frontend/` e atualização de [README.md](../README.md) (`EP-001`..`EP-011` / `US-001`..`US-035`).
- Playwright (antes da centralização de `LOCALE_ID`, com APIs simuladas na porta `4276`) aprovou 24 cenários com Chromium. Foram verificados 13 destinos em 320, 390, 768 e 1440 px, além da troca de tenant, navegação por teclado e consulta de evidências. O servidor temporário de validação encerrou ao fim da suíte.
- O Stryker focado em Operação, Topologia, layout e contexto de tenant atingiu **78,13%** em 14 arquivos, acima da meta global de 75% para o recorte. Foram 493 mutações eliminadas, 118 sobreviventes, 20 sem cobertura e 155 com erro. Operação atingiu 90,21%, Topologia 75,17%, layout 67,92% e tenant 65,52%.
- O resultado de 70,39% na seção anterior é histórico e usa outro conjunto de arquivos. A demo continua desligada.

## 6. Pontos Opcionais para Retomada Futura

Não há histórias pendentes em `backlog/`, `refinadas/` ou `em-desenvolvimento/`. Os itens abaixo são apenas oportunidades opcionais de endurecimento e evolução futura:

1. **Validação live E2E do novo `/overview` (`US-035`):** executar o fluxo contra o backend real (os 24 cenários Playwright atuais rodaram com APIs mockadas na porta `4276`).
2. **Hardening opcional de mutação (StrykerJS):** elevar os recortes abaixo de 75% — `layout` (`67.92%`), `tenant` (`65.52%`) e página de `topology` (`65%`). O gate combinado da fatia `EP-011` já passou em `78.13%`.
3. **Evoluções futuras de produto:** S3/MinIO para GridFS, exportação GitOps via API GitHub/GitLab, SPI nativo ONNX Runtime e testes de carga e resiliência em Kubernetes com vários nós.
