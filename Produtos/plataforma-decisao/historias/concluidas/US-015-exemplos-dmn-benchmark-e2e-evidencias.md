---
id: US-015
epico: EP-003
titulo: "Criar coleção de exemplos DMN (DRD + Scorecard COLLECT SUM), Insomnia e suíte E2E comparativa com evidências"
status: concluida
prioridade: media
regras_negocio: [RN-006, RN-007, RN-008, RN-010, RN-013, RN-014, RN-015, RN-016]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-12-21
tags: [historia, apache-kie, dmn, exemplos, e2e, benchmark, evidencias, ep-003]
---

# US-015 — Criar coleção de exemplos DMN (DRD + Scorecard `COLLECT SUM`), Insomnia e suíte E2E comparativa com evidências

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Para demonstrar na prática o diferencial real do **Apache KIE DMN** frente às tabelas simples (`US-007`) — como **DRD** com múltiplas decisões encadeadas, **Scorecard** usando política `COLLECT SUM` e expressões **FEEL** (`[a..b]`, manipulação de listas) — e comprovar que a mitigação de pré-compilação garante desempenho adequado, a plataforma precisa de uma **coleção de exemplos `.dmn`**, uma **collection Insomnia atualizada** e uma **suíte E2E integrada com evidências comparativas**.

Seguindo o mesmo padrão bem-sucedido da `US-007` e `US-008`, cada execução contra o ambiente integrado deve validar precisão funcional, navegação completa pela nova área DMN do Portal e gerar automaticamente **Quadro de desempenho comparativo**, **Resultado da execução** e **Vídeo com a navegação do portal**.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma (`PER-02`) e Analista de Regras (`PER-01`)
- **Quero** dispor de exemplos `.dmn` prontos (incluindo DRD e Scorecard `COLLECT SUM`), requisições no Insomnia e uma suíte E2E dedicada que valide navegação, precisão e desempenho comparado ao runtime nativo
- **Para que** eu comprove de forma auditável e reproduzível o funcionamento de ponta a ponta da linha Apache KIE DMN e seus tempos reais de convergência e avaliação.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`, `RN-007`, `RN-008`, `RN-010`: Publicação imutável, isolamento, autonomia offline e topologia.
- `RN-013`, `RN-014`: Segregação na área DMN e limites de segurança (`<= 512 KB`, anti-XXE, XML DMN estruturalmente válido).
- `RN-015`: Pré-compilação em *hot-reload* e autonomia em memória (`ativa` desde a `US-013`).
- `RN-016`: Identificação de `engineType` e visibilidade de instâncias na área DMN e Topologia (`ativa` após `US-014`).

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Coleção `.dmn` demonstrativa (`LGPD-compliant`):** Contém ao menos `2` modelos `.dmn` completos com dados 100% sintéticos — sendo ao menos `1` com **DRD encadeado + Scorecard `COLLECT SUM` + faixas FEEL** (ex.: concessão de crédito ou score de risco composto) — respeitando tamanho `<= 512 KB`, sem XML inseguro, acompanhados de casos positivos e negativos com saídas esperadas.
- `CA-02` **Collection Insomnia DMN:** Export v4 atualizado/complementar permitindo disparar requisições de Sandbox e `POST /api/v1/evaluate` diretamente para os containers `kie-engine-runtime` com casos pré-preenchidos.
- `CA-03` **Suíte E2E ponta a ponta na área exclusiva DMN:** Em comando único local, cadastra/sincroniza os exemplos `.dmn`, navega pelo Portal (`/kie-engines` -> detalhes -> editor DMN *lazy-loaded* -> Sandbox DMN -> publicação -> Topologia DMN), aguarda compilação/*hot-reload* no `kie-engine-runtime` e valida 100% dos cenários no Sandbox e no runtime isolado.
- `CA-04` **Evidências geradas por execução:** Produz automaticamente em diretório isolado do controle de versão:
  1. **Quadro de desempenho** (tempo de carga do editor *lazy*, Sandbox, publicação, **tempo de compilação + convergência Kafka no reload**, e `min`/`avg`/`p50`/`p95`/`max` da avaliação síncrona já aquecida + quadro comparativo quando o runtime nativo estiver ativo);
  2. **Resultado da execução** (status geral, versões, verificação de nós do DRD e tabela cenário a cenário);
  3. **Vídeo com a navegação do portal** percorrendo toda a área exclusiva DMN e Topologia.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Modelos `.dmn` de exemplo, casos de teste positivos/negativos e gabaritos.
  - Collection Insomnia pronta para os motores KIE/DMN.
  - Suíte E2E + orquestrador + geração de Quadro de desempenho, Resultado da execução e Vídeo.
- **Não inclui (fora de escopo desta fatia):**
  - Testes de carga massiva distribuídos ou execução contínua em pipelines externos.
- **Dependências:** `US-008` (modelo de evidências) e `US-014` (`Heartbeat e Topologia KIE/DMN`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Contexto / Módulos afetados:**
  - **Exemplos e Fixtures Sintéticas (`Produtos/plataforma-decisao/exemplos/dmn/`):**
    - `credito-scorecard-dmn/` (pareado com `:8091` e `:8092` do Compose DMN `US-014`):
      - `engine.json` (`engineKey: "credito-scorecard-dmn"`, `modelNamespace: "https://plataforma-decisao.local/dmn/credito-scorecard-dmn"`, `modelName: "CreditoScorecardDRD"`).
      - `model.dmn` (DMN 1.5 com namespace padrão `xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"`, **DRD de 3 decisões encadeadas**: `PontuacaoPerfil` [Decision Table `hitPolicy="COLLECT" aggregation="SUM"`], `BonusRelacionamento` [faixas FEEL `[a..b]` + `list contains`], e `DecisaoCreditoFinal` [combinando ambas via `<dmn:requiredDecision>`], `< 512 KB`, sem `<!DOCTYPE>`/`<!ENTITY>`).
      - `simulacoes.json` (`>= 6` cenários sintéticos: aprovações, pontuações intermediárias, negação, seleção parcial por `decisionNames`, diagnóstico FEEL com `decisionNames: ["DecisaoInexistente"]` retornando `200 OK` + `hasErrors: true` e caso negativo `400 VALIDATION_ERROR` com `input: null`).
    - `elegibilidade-seguro-dmn/` (pareado com `:8093` do Compose DMN `US-014`):
      - `engine.json` (`engineKey: "elegibilidade-seguro-dmn"`, `modelNamespace: "https://plataforma-decisao.local/dmn/elegibilidade-seguro-dmn"`, `modelName: "ElegibilidadeSeguroDRD"`).
      - `model.dmn` (DMN 1.5 **DRD de 2 decisões encadeadas**: `PerfilRiscoSeguro` -> `ElegibilidadeCobertura` [`hitPolicy="FIRST"` + expressões FEEL]).
      - `simulacoes.json` (`>= 4` cenários positivos e negativos).
    - Atualizar [exemplos/README.md](../../exemplos/README.md) e adicionar `exemplos/scripts/validar-exemplos-dmn-local.ps1` para carga e validação rápida via API REST (sem navegador).
  - **Collection Insomnia DMN (`Produtos/plataforma-decisao/exemplos/insomnia/`):**
    - Novo arquivo `plataforma-decisao-dmn-insomnia-collection.json` (Export v4 mantendo intacta a collection nativa da `US-007`), com pastas para `Control Plane — Motores DMN (KIE)` (`/kie-engines`, `/draft`, `/simulate`, `/publish`, `/versions*`, `/topology?engineType=APACHE_KIE_DMN`) e `KIE Engine Runtime — Avaliacao (:8091 / :8092 / :8093)` (`/api/v1/evaluate`, `/api/v1/runtime/info`, `/actuator/health`).
  - **Suíte E2E Integrada & Consolidador de Evidências:**
    - `apps/frontend/playwright.e2e-suite-dmn.config.ts` (`testMatch: /us015-dmn-integrado\.spec\.ts/`, `video: 'on'`, `workers: 1`) e adição de `testMatch: /us007-integrado\.spec\.ts/` em `playwright.e2e-suite.config.ts` para isolamento entre as suítes que compartilham `testDir: './e2e-suite'`.
    - `apps/frontend/e2e-suite/dmn-evidence-writer.ts` + `apps/frontend/e2e-suite/us015-dmn-integrado.spec.ts`.
    - Script `"test:e2e:us015"` em `apps/frontend/package.json`.
    - Orquestrador PowerShell `Produtos/plataforma-decisao/e2e-suite/executar-e2e-us015.ps1`.
    - Diretório de saída `Produtos/plataforma-decisao/evidencias-e2e-dmn/` com `README.md` e `.gitkeep` versionados e `.gitignore` ignorando subpastas geradas (`Produtos/plataforma-decisao/evidencias-e2e-dmn/*`, `!Produtos/plataforma-decisao/evidencias-e2e-dmn/.gitkeep` e `!Produtos/plataforma-decisao/evidencias-e2e-dmn/README.md`, seguindo exatamente o padrão da `US-008`).
- **Decisões Arquiteturais / ADRs:** Nenhuma nova ADR necessária; segue integralmente [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) e [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) (incluindo `xmlns="..."` obrigatório nos `.dmn` para evitar warnings do `DefinitionsConverter`).

### 2.2 Contratos REST (OpenAPI)
*(Sem novos endpoints no backend — a `US-015` consome integralmente os contratos definidos em `US-009`..`US-014`)*

| Origem | Endpoints Consumidos | Objetivo na `US-015` |
| :--- | :--- | :--- |
| **Control Plane (`:8080`)** | `POST/GET /api/v1/kie-engines`, `PUT /draft`, `POST /simulate`, `POST /publish`, `GET /versions*`, `GET /api/v1/topology?engineType=APACHE_KIE_DMN`, `GET /api/v1/kie-engines/{engineKey}/instances` | Cadastro/sincronização dos exemplos, execução de cenários no Sandbox DMN (`DRAFT` e `PUBLISHED`), publicação versionada e verificação de convergência/topologia. |
| **`kie-engine-runtime` (`:8091`, `:8092`, `:8093`)** | `GET /actuator/health`, `GET /api/v1/runtime/info`, `POST /api/v1/evaluate` | Pre-flight healthcheck, leitura de `activeVersion` + `compilationTimeMs` após *hot-reload*, validação funcional dos nós DRD e benchmark síncrono aquecido (`10` iterações/motor). |
| **`engine-runtime` (`:8081`, opcional)** | `POST /api/v1/evaluate` (quando ativo no host) | Coleta comparativa ao vivo da latência `p50`/`p95` nativa (`engine-runtime`) vs Apache KIE aquecido (`kie-engine-runtime`) para compor o quadro comparativo. |

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos / consumidos diretamente:** `N/A` (observação indireta via REST e Kafka rodando no ambiente local).
- **Verificação ponta a ponta na suíte `US-015`:**
  - Publicação no tópico `plataforma-decisao.kie.rules.published.v1` dispara *fan-out* simultâneo para as duas réplicas de `credito-scorecard-dmn` (`:8091` e `:8092`), medindo o **tempo real de convergência Kafka + pré-compilação DMN** até `/api/v1/runtime/info` refletir `activeVersion == publishedVersion` sem impactar `:8093` (`elegibilidade-seguro-dmn` — `RN-007`).
  - Heartbeats em `plataforma-decisao.runtime.heartbeat.v1` (`engineType = APACHE_KIE_DMN`) convergem no Portal exibindo `ONLINE` e `SYNCHRONIZED` em `/kie-engines/topology` e `/topology`.

### 2.4 Modelagem MongoDB
- `N/A` — Sem novas coleções ou índices; os fluxos executam persistência em `kie_engines`, `kie_drafts`, `kie_snapshots`, `kie_idempotency_keys` e `runtime_instances` pelos endpoints existentes do `control-plane`.

### 2.5 Impacto Frontend Angular 22+
- **Rotas / Componentes de produção:** Zero alterações estruturais obrigatórias na aplicação Angular (`apps/frontend/src/`); caso algum seletor/landmark acessível falte para automação Playwright robusta em `/kie-engines*`, ajustes pontuais devem preservar `OnPush`, `0` diretivas legadas, bundle inicial `< 310 kB` e `>= 75%` StrykerJS.
- **Jornada Playwright (`us015-dmn-integrado.spec.ts`):**
  1. Navega para `/kie-engines` -> cadastra ou abre `credito-scorecard-dmn` e `elegibilidade-seguro-dmn`.
  2. Abre `/kie-engines/:engineKey/editor`, mede o tempo de carregamento *lazy* do editor visual `@kie-tools/dmn-editor-standalone` (`iframe`) e salva/valida o `.dmn`.
  3. Navega para `/kie-engines/:engineKey/sandbox`, valida os nós intermediários do DRD (`PontuacaoPerfil`, `BonusRelacionamento`, `DecisaoCreditoFinal`) no modo `DRAFT`.
  4. Abre `/kie-engines/:engineKey/versions`, publica versão imutável, inspeciona a gaveta *read-only* e dispara re-simulação em `PUBLISHED`.
  5. Navega para `/kie-engines/topology` e `/topology` (filtrando por `APACHE_KIE_DMN`), comprovando badges `KIE DMN`, `ONLINE` e `SYNCHRONIZED` para `:8091`, `:8092` e `:8093`, gravando vídeo `navegacao-portal-dmn.webm`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & LGPD:** 100% dos perfis, documentos, identificadores e valores de entrada nos arquivos `simulacoes.json` e `.dmn` são estritamente sintéticos; ambos os `.dmn` ficam muito abaixo do teto de `524.288` bytes (`512 KB`, tipicamente `< 15 KB`) e livres de `<!DOCTYPE`/`<!ENTITY` (`RN-014`).
- **Performance & Benchmark (`CA-04`):**
  - Registrar explicitamente no `quadro-desempenho-dmn.md`:
    1. Tempo de carregamento *lazy* do Editor Visual DMN no navegador (ms);
    2. Tempo de resposta do Sandbox DMN e da publicação REST;
    3. Tempo de **compilação prévia no container (`compilationTimeMs` via `/api/v1/runtime/info`) + tempo total de convergência Kafka/hot-reload**;
    4. Estatísticas da **avaliação síncrona aquecida** (`10` iterações por motor após convergência: `min`, `avg`, `p50`, `p95`, `max`, sem parsing XML);
    5. **Quadro comparativo KIE DMN vs Nativo (`engine-runtime`):** medição ao vivo contra `:8081` quando o runtime nativo estiver ativo (ou comparação declarada contra o baseline registrado pela `US-008` caso `:8081` não esteja em execução).
- **Confiabilidade dos Artefatos:** `executar-e2e-us015.ps1` verifica pré-requisitos (`/actuator/health` em `:8080`, `:4200`, `:8091`, `:8092`, `:8093`), executa `npx.cmd playwright test --config=playwright.e2e-suite-dmn.config.ts` e falha (`exit 1`) caso qualquer um dos 3 artefatos obrigatórios (`quadro-desempenho-dmn.md`, `resultado-execucao-dmn.md`, `navegacao-portal-dmn.webm`) esteja ausente ou vazio (`0` bytes).

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — Exemplos DMN Sintéticos (`DRD` + `Scorecard COLLECT SUM`):** Criar `exemplos/dmn/credito-scorecard-dmn/*` e `exemplos/dmn/elegibilidade-seguro-dmn/*` (`engine.json`, `model.dmn` DMN 1.5 com `xmlns="..."` padrão, `simulacoes.json`), validar compilação real em `kie-dmn-core:10.2.0` e atualizar `exemplos/README.md`.
- [x] **T2 — Collection Insomnia & Script REST DMN:** Criar `exemplos/insomnia/plataforma-decisao-dmn-insomnia-collection.json` (Export v4) e `exemplos/scripts/validar-exemplos-dmn-local.ps1` (com testes sintáticos/PowerShell ou execução local contra o ambiente).
- [x] **T3 — Suíte Playwright DMN & Gerador de Evidências:** Criar `playwright.e2e-suite-dmn.config.ts`, `e2e-suite/dmn-evidence-writer.ts`, `e2e-suite/us015-dmn-integrado.spec.ts` e adicionar script `"test:e2e:us015"` no `package.json`.
- [x] **T4 — Orquestrador PowerShell, `.gitignore` & Diretório de Evidências:** Criar `e2e-suite/executar-e2e-us015.ps1`, `evidencias-e2e-dmn/README.md` e configurar `.gitignore` para ignorar subpastas timestampadas de `evidencias-e2e-dmn/*/`.
- [x] **T5 — Execução Real Ponta a Ponta & Captura de Evidências:** Subir infra Docker (`mongo:8` + `kafka:4.2.2`), `control-plane` (`:8080`), Portal (`:4200`) e `docker-compose.kie-runtimes.yml` (`:8091/:8092/:8093`), rodar `.\Produtos\plataforma-decisao\e2e-suite\executar-e2e-us015.ps1` (e `:8081` para quadro comparativo ao vivo) e validar zero falhas nos cenários, DRD, vídeo e relatórios gerados, além de garantir zero regressão nas suítes Maven/Vitest/Playwright mock.
- [x] **T6 — Documentação, `CHANGELOG.md` & Encerramento de `EP-003`:** Atualizar `README.md`, `apps/frontend/README.md`, `docs/boas-decisoes-e-padroes.md` (se aplicável), `CHANGELOG.md`, `EP-003` (marcando o épico como `concluido`), mover `US-015` para `concluidas/` e atualizar `estado-sessao.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Coleção de exemplos DMN, Insomnia e suíte E2E comparativa com evidências

  Cenário: CT-01 - Exemplos DMN sintéticos válidos e dentro dos limites de segurança (RN-014)
    Dado que os exemplos "credito-scorecard-dmn" e "elegibilidade-seguro-dmn" estão definidos em "exemplos/dmn/"
    Quando ambos os arquivos "model.dmn" são validados contra o compilador Apache KIE 10.2.0
    Então cada arquivo possui menos de 512 KB, declara namespace padrão DMN 1.5 e não contém DOCTYPE nem ENTITY
    E "credito-scorecard-dmn" contém DRD encadeado com Scorecard COLLECT SUM e faixas FEEL

  Cenário: CT-02 - Collection Insomnia DMN pronta para Sandbox e runtime isolado
    Dado o arquivo "exemplos/insomnia/plataforma-decisao-dmn-insomnia-collection.json"
    Quando a collection é inspecionada
    Então está em formato JSON Export v4 válido com requisições para "/api/v1/kie-engines/*" e ":8091/:8092/:8093"

  Cenário: CT-03 - Carga e validação REST dos exemplos DMN no Control Plane e Sandbox
    Dado que o Control Plane está ativo com MongoDB 8 e Kafka 4.2.2
    Quando o script "validar-exemplos-dmn-local.ps1" é executado duas vezes consecutivas
    Então todos os cenários positivos, filtro parcial por decisionNames, diagnóstico FEEL e erro 400 são aprovados
    E a execução é idempotente sem duplicar motores

  Cenário: CT-04 - Jornada completa na área exclusiva DMN com gravação de vídeo (RN-013, RN-016)
    Dado que Portal (:4200), Control Plane (:8080) e os 3 runtimes KIE (:8091..:8093) estão saudáveis
    Quando a suíte Playwright "us015-dmn-integrado.spec.ts" é executada
    Então percorre "/kie-engines", detalhes, editor visual DMN lazy-loaded, Sandbox DRAFT, publicação, gaveta read-only e "/kie-engines/topology"
    E confirma badges "KIE DMN", "ONLINE" e "SYNCHRONIZED" em "/kie-engines/topology" e "/topology?engineType=APACHE_KIE_DMN"

  Cenário: CT-05 - Fan-out multi-réplica, pré-compilação e isolamento entre motores DMN (RN-006, RN-007, RN-015)
    Dado que "credito-scorecard-dmn" é publicado pelo Portal
    Quando o evento Kafka é distribuído para as réplicas ":8091" e ":8092"
    Então ambas convergem para a mesma versão publicada com "compilationTimeMs > 0"
    E a instância ":8093" ("elegibilidade-seguro-dmn") permanece isolada com sua própria versão

  Cenário: CT-06 - Benchmark aquecido e geração obrigatória dos 3 artefatos de evidência
    Dado que os runtimes KIE convergiram para a versão publicada
    Quando a suíte executa 10 avaliações síncronas por motor e finaliza a gravação
    Então gera "quadro-desempenho-dmn.md", "resultado-execucao-dmn.md" e "navegacao-portal-dmn.webm" não vazios
    E o quadro contém carga do editor lazy, tempo de compilação/convergência e métricas min/avg/p50/p95/max

  Cenário: CT-07 - Isolamento entre suítes Playwright US-008 e US-015 e controle de versão das evidências
    Dado que ambas as suítes residem em "e2e-suite/"
    Quando as configs Playwright são inspecionadas
    Então "playwright.e2e-suite.config.ts" seleciona apenas "us007-integrado.spec.ts"
    E "playwright.e2e-suite-dmn.config.ts" seleciona apenas "us015-dmn-integrado.spec.ts"
    E o ".gitignore" ignora subpastas timestampadas de "evidencias-e2e-dmn/" preservando "README.md" e ".gitkeep"
```

### 3.2 Matriz de Rastreabilidade

| Regra (`RN-XXX`) | Critério (`CA-XX`) | Cenário (`CT-XX`) | Camada de Teste / Verificação |
| :--- | :--- | :--- | :--- |
| `RN-014` | `CA-01` | `CT-01` | Compilação real `kie-dmn-core:10.2.0` + `validar-exemplos-dmn-local.ps1` |
| `RN-013` | `CA-02` | `CT-02` | Validação estrutural JSON Insomnia v4 |
| `RN-013`, `RN-014` | `CA-01`, `CA-03` | `CT-03` | Execução local idempotente `validar-exemplos-dmn-local.ps1` |
| `RN-013`, `RN-016` | `CA-03`, `CA-04` | `CT-04` | Playwright integrado `us015-dmn-integrado.spec.ts` + vídeo |
| `RN-006`, `RN-007`, `RN-008`, `RN-015` | `CA-03`, `CA-04` | `CT-05` | Playwright integrado (`:8091/:8092/:8093`) |
| `RN-015` | `CA-04` | `CT-06` | `executar-e2e-us015.ps1` conferindo artefatos > 0 bytes |
| — | `CA-04` | `CT-07` | Auditoria `playwright.*.config.ts` e `.gitignore` |

### 3.3 Alvos de Qualidade e Mutação
- **Exemplos DMN:** `100%` dos cenários positivos, filtro `decisionNames`, erro FEEL e `400 VALIDATION_ERROR` aprovados no Sandbox e nos runtimes KIE.
- **Execução E2E Integrada:** `executar-e2e-us015.ps1` concluído com `exit 0` e os 3 artefatos obrigatórios (`quadro-desempenho-dmn.md`, `resultado-execucao-dmn.md`, `navegacao-portal-dmn.webm`) com tamanho `> 0`.
- **Zero Regressão:** `npm.cmd test`, `npm.cmd run build` e `npm.cmd run test:e2e` (mock) `100%` verdes.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Exemplos `.dmn`, collection Insomnia e suíte E2E DMN implementados e executados contra ambiente real
- [x] Quadro de desempenho, Resultado da execução e Vídeo gerados e validados
- [x] Documentação do projeto (`README.md`, `CHANGELOG.md`, `estado-sessao.md` e `EP-003`) sincronizada

### 4.2 Evidências e Documentos Atualizados
- **Validação REST Idempotente (`validar-exemplos-dmn-local.ps1`):** `2x` consecutivas aprovadas — **`12/12` cenários (`0` falhas)** na criação/atualização idempotente (`[EXISTE]`), após ajuste DMN 1.5 de regra base `0` nas tabelas `COLLECT SUM` de `credito-scorecard-dmn/model.dmn` e leitura UTF-8 via `[System.IO.File]::ReadAllText`.
- **Execução E2E Integrada (`executar-e2e-us015.ps1`):** **`11.5 s`** de jornada (`12.2 s` teste / `13.9 s` Playwright), **`24/24` asserções aprovadas (`0` falhas)** — `12` `SANDBOX_DRAFT` + `12` `RUNTIME_PUBLISHED v1`; `3/3` instâncias (`kie-credito-1` `:8091`, `kie-credito-2` `:8092`, `kie-seguro-1` `:8093`) `ONLINE` / `SYNCHRONIZED` em `APACHE_KIE_DMN`.
- **Benchmark Real & Comparativo (`evidencias-e2e-dmn/20261221-152219/`):**
  - `credito-scorecard-dmn` (v1): Editor lazy **`2170 ms`**, Sandbox médio **`61 ms`**, Publicação **`279 ms`**, Compilação KIE **`902.38 ms`** (`kie-credito-1`) / **`858.13 ms`** (`kie-credito-2`), Convergência Kafka fan-out **`996 ms`**, Runtime aquecido Client `10x` **`8.07 / 9.6 / 9.53 / 11.31 / 11.31 ms`** (`min/avg/p50/p95/max`), Server `evaluationTimeMs` **`0.95 / 1.42 / 1.39 / 2.02 / 2.02 ms`**.
  - `elegibilidade-seguro-dmn` (v1): Editor lazy **`1076 ms`**, Sandbox médio **`37.8 ms`**, Publicação **`134 ms`**, Compilação KIE **`729.43 ms`**, Convergência Kafka **`902 ms`**, Runtime aquecido Client `10x` **`8.79 / 9.73 / 9.71 / 10.34 / 10.34 ms`**, Server `evaluationTimeMs` **`0.48 / 0.7 / 0.61 / 1.19 / 1.19 ms`**.
  - Comparativo declarado vs baseline nativo `US-008` (`engine-runtime`): `avg 11.9 ms / p50 12.0 ms / p95 14.01 ms`.
- **Artefatos gerados (ignorados no Git via `.gitignore`):** `quadro-desempenho-dmn.md` (**`1.890` bytes**), `resultado-execucao-dmn.md` (**`5.253` bytes**) e `navegacao-portal-dmn.webm` (**`2.713.647` bytes**).
- **Zero Regressão Frontend:** `npm.cmd run build` OK (`5.028 s`, inicial **`295.05 kB`** / `81.14 kB` transfer) e `npm.cmd run test:e2e` **`15/15` passando (`32.2s`)**.
- **Arquivos atualizados:** [exemplos/README.md](../../exemplos/README.md), [README.md](../../README.md), [apps/frontend/README.md](../../apps/frontend/README.md), [CHANGELOG.md](../../CHANGELOG.md), [EP-003](../../contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md) (`status: concluido`), [estado-sessao.md](../../contexto/estado-sessao.md).
