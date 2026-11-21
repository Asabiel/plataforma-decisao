---
id: US-008
epico: EP-002
titulo: "Criar estrutura de testes E2E integrados com casos da US-007 gerando evidências de desempenho, execução e vídeo do portal"
status: concluida
prioridade: alta
regras_negocio: [RN-001, RN-002, RN-003, RN-004, RN-005, RN-006, RN-007, RN-008, RN-009, RN-010, RN-012]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
tags: [historia, e2e, qualidade, evidencias, desempenho, video, us-007]
---

# US-008 — Criar estrutura de testes E2E integrados com casos da US-007 gerando evidências de desempenho, execução e vídeo do portal

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Com o Portal Control Plane (`US-001`..`US-004`), o Execution Plane isolado com *hot-reload* e *heartbeat* (`US-005`..`US-006`) e a coleção completa de 3 domínios e 17 cenários (`US-007`) já entregues, o time e as partes interessadas precisam de uma **estrutura automatizada e repetível de validação ponta a ponta (E2E) da solução integrada**.

Hoje, a verificação combinada de **navegação no portal web**, **precisão das decisões nos motores** (tanto no Sandbox quanto em runtime isolado publicado) e **desempenho ponta a ponta** exige passos manuais ou validações fragmentadas, sem gerar um pacote consolidado e auditável de evidências por execução.

Esta história entrega uma estrutura única de execução E2E baseada nos casos da `US-007` (`elegibilidade-credito-pf`, `precificacao-desconto-comercial` e `analise-fraude-transacao`) que percorre toda a solução integrada e produz automaticamente **três artefatos de evidência** a cada rodada: **Quadro de desempenho**, **Resultado da execução** e **Vídeo com a navegação do portal**.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`) e Analista de Regras de Negócio (`PER-01`)
- **Quero** executar uma suíte E2E ponta a ponta que percorra o Portal e os motores isolados utilizando os 3 exemplos e 17 cenários da `US-007`, gerando automaticamente **Quadro de desempenho**, **Resultado da execução** e **Vídeo com a navegação do portal**
- **Para que** eu possa comprovar de forma objetiva, auditável e reproduzível a precisão funcional, o comportamento das regras de negócio, a navegação da interface e a latência/desempenho real da plataforma antes de demonstrações ou liberações.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-001`, `RN-002`, `RN-003`: Cadastro idempotente de contratos e vínculos de regras dos 3 motores de referência (`elegibilidade-credito-pf`, `precificacao-desconto-comercial` e `analise-fraude-transacao`).
- `RN-004`, `RN-005`, `RN-009`, `RN-012`: Validação de precisão das regras (`AND`, campo opcional ausente em `NOT_EQUALS`, regra desabilitada ignorada, desempate `PRIORITY`/`order`, `FIRST`, fallback, `defaultOutput` sem match e precisão `BigDecimal`), além da rejeição controlada (`422`) dos cenários negativos.
- `RN-006`, `RN-007`, `RN-008`: Publicação de versões imutáveis dos motores de teste e verificação da avaliação precisa no motor isolado correspondente (preservando isolamento por motor e autonomia de avaliação).
- `RN-010`: Verificação visual e funcional da topologia das instâncias em execução (`ONLINE` e sincronizada após convergência do *heartbeat*).

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Execução ponta a ponta com massa da `US-007`:** A estrutura executa automaticamente a jornada completa para os 3 motores da `US-007` (`elegibilidade-credito-pf`, `precificacao-desconto-comercial` e `analise-fraude-transacao`) e todos os seus `17` cenários (`14` positivos e `3` negativos `422`), cobrindo cadastro/atualização, parametrização da tabela, simulação no Sandbox do Portal, publicação de versão, avaliação no runtime isolado (para os cenários positivos) e visualização no painel de Topologia.
- `CA-02` **Validação objetiva de precisão e navegação:** O fluxo falha com status diferente de zero e identificação explícita da divergência caso qualquer tela esperada do Portal apresente erro inesperado de navegação/renderização ou caso `matched`, `fallbackApplied`, `appliedRuleId`, os valores de `output` (incluindo escala decimal) ou o código de erro esperado divirjam do gabarito oficial da `US-007`.
- `CA-03` **Evidência 1 — Quadro de desempenho:** Ao término da execução, é gerado arquivo de evidência estruturado e legível contendo quadro comparativo de tempos medidos em milissegundos para as etapas relevantes (navegação/ações no Portal, simulação no Sandbox, publicação/convergência até disponibilidade no runtime, avaliação síncrona no motor e sumário mínimo/médio/máximo e `p95` por motor e geral).
- `CA-04` **Evidência 2 — Resultado da execução:** Ao término da execução, é gerado relatório consolidado de resultado registrando data/hora da execução, identificação dos 3 motores e versões avaliadas, contagem total de cenários executados (`aprovados` vs `reprovados`), tabela individual dos `17` cenários com status esperado vs obtido, além de registro de erro/falha quando houver.
- `CA-05` **Evidência 3 — Vídeo com a navegação do portal:** Ao término da execução, é gerado e preservado arquivo de vídeo reproduzível registrando a navegação completa do usuário pelo Portal (listagem/detalhes de motores, editor de regras, execução no Sandbox, publicação/histórico de versões e painel de Topologia com status das instâncias).
- `CA-06` **Reprodutibilidade local em comando único:** Um comando documentado executa o ciclo de teste contra o ambiente real integrado e deposita as três evidências em diretório padronizado e versionável/inspecionável localmente (sem sobrescrever ou exigir edição manual nos dados de origem da `US-007`).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Estrutura automatizada de execução E2E integrada alimentada diretamente pelos arquivos canônicos de `Produtos/plataforma-decisao/exemplos/` (`US-007`).
  - Asserções de precisão de decisão (Sandbox e runtime isolado), navegação real pelo Portal Web e monitoramento de convergência na Topologia.
  - Geração automática e organizada das 3 evidências por execução: Quadro de desempenho, Resultado da execução e Vídeo da navegação do portal.
  - Documentação operacional objetiva de como executar a estrutura e interpretar as evidências geradas.
- **Não inclui (fora de escopo desta fatia):**
  - Testes de carga/estresse massivo em cluster distribuído (milhares de requisições concorrentes por segundo).
  - Alteração de regras de negócio dos 3 motores da `US-007` ou criação de novos recursos funcionais de negócio na plataforma (a menos que sejam necessários ajustes estritamente de orquestração/identificadores de acessibilidade identificados durante o refinamento).
  - Publicação externa de vídeos ou relatórios em pipelines de nuvem/CI corporativos ou envio por mensageria (e-mail/Slack).
- **Dependências:** [US-001](../concluidas/US-001-cadastrar-motor-decisao.md) a [US-007](../concluidas/US-007-colecao-exemplos-motores-simulacao.md) (todas concluídas).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Isolamento da suíte existente (`apps/frontend/e2e/`):** A suíte unitária/E2E de regressão por história (`engines.spec.ts`, `rules.spec.ts`, `sandbox.spec.ts`, `versions.spec.ts`, `topology.spec.ts`) e `playwright.config.ts` permanecem intactos e determinísticos.
- **Nova estrutura dedicada E2E (`US-008`):**
  - `Produtos/plataforma-decisao/apps/frontend/playwright.e2e-suite.config.ts`: configuração Playwright dedicada apontando para `./e2e-suite`, `workers: 1`, `viewport: 1366x820`, `video: { mode: 'on', size: { width: 1366, height: 820 } }`, reutilizando `http://localhost:4200`.
  - `Produtos/plataforma-decisao/apps/frontend/e2e-suite/evidence-writer.ts`: consolidador de métricas (`min`, `avg`, `p50`, `p95`, `max`) e gerador estruturado dos arquivos `quadro-desempenho.md`/`.json` e `resultado-execucao.md`/`.json`.
  - `Produtos/plataforma-decisao/apps/frontend/e2e-suite/us007-integrado.spec.ts`: jornada contínua gravada em vídeo consumindo os arquivos oficiais em `Produtos/plataforma-decisao/exemplos/` (`clientes-ficticios.json` e `{engine.json, draft.json, simulacoes.json}` dos 3 domínios), exercitando Control Plane (`:8080`), Portal Angular (`:4200`), Kafka KRaft (`:9092`), 3 instâncias `engine-runtime` (`:8081`, `:8082`, `:8083`) e Topologia (`/topology`).
  - `Produtos/plataforma-decisao/e2e-suite/executar-e2e-us007.ps1`: script PowerShell orquestrador que verifica serviços (`:8080`, `:8081..:8083`, `:4200`), cria `evidencias-e2e/<timestamp>/`, dispara a suíte Playwright e valida que os 3 artefatos obrigatórios (`quadro-desempenho.md`, `resultado-execucao.md`, `navegacao-portal.webm`) foram gravados.
  - **Versionamento:** artefatos gerados em `Produtos/plataforma-decisao/evidencias-e2e/*` são ignorados no `.gitignore` raiz (preservando `README.md` e `.gitkeep`).

### 2.2 Contratos REST (OpenAPI)
Reutiliza integralmente os contratos existentes (sem novos endpoints em produção):
- Control Plane (`:8080`): `/api/v1/engines`, `/draft`, `/simulate`, `/publish`, `/versions/latest`, `/topology`, `/engines/{engineKey}/instances`.
- Execution Plane (`:8081`, `:8082`, `:8083`): `GET /api/v1/runtime/info` e `POST /api/v1/evaluate`.

### 2.3 Mensageria Kafka (KRaft)
- Exercita ponta a ponta o fluxo assíncrono real `plataforma-decisao.rules.published.v1` (hot-reload após publicação no Portal) e `plataforma-decisao.runtime.heartbeat.v1` (atualização imediata de versão/conectividade para o painel `/topology`).

### 2.4 Modelagem MongoDB
- Nenhum schema ou coleção nova; a jornada persiste e valida os 3 motores da `US-007` no banco `plataforma_decisao_db` em operação idempotente.

### 2.5 Impacto Frontend Angular 22+
- Nenhuma alteração necessária em componentes ou serviços Angular de produção; a suíte navega pelos seletores reais existentes do Portal (`/engines`, `/engines/:key`, `/rules`, `/sandbox`, `/versions`, `/topology`).

### 2.6 Requisitos Não Funcionais (Desempenho, Evidências, Confiabilidade)
- **Resiliência na geração de evidências:** gravação de `quadro-desempenho.*`, `resultado-execucao.*` e `navegacao-portal.webm` protegida em bloco `finally` para preservar diagnóstico inclusive diante de eventual regressão.
- **Precisão numérica (`RN-012`):** comparação numérica tolerante à escala decimal (`0.300 == 0.30`, `500.000 == 500.0`, `2450.000 == 2450.0`), mantendo igualdade matemática estrita nos campos `output`.
- **Métricas de desempenho:** medição com precisão de submilissegundo (`performance.now()`) separando navegação/UI do Portal, Sandbox (`POST /simulate`), convergência de hot-reload (`publish -> /runtime/info vN`) e avaliação síncrona pura em runtime (`POST /evaluate`, mais bateria adicional de `10` iterações por motor para `min`/`avg`/`p50`/`p95`/`max`).

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — Configuração Playwright & `.gitignore`:** criar `playwright.e2e-suite.config.ts`, registrar script `test:e2e:us007` em `package.json`, criar estrutura `evidencias-e2e/` e configurar `.gitignore`.
- [x] **T2 — Consolidador de Evidências (`evidence-writer.ts`):** implementar cálculo estatístico (`min`, `avg`, `p50`, `p95`, `max`) e geração de `quadro-desempenho.md`/`.json` e `resultado-execucao.md`/`.json`.
- [x] **T3 — Suíte Integrada `US-007` (`us007-integrado.spec.ts`):** implementar jornada completa navegando no Portal (`:4200`), validando precisão dos `17` cenários no Sandbox e nos 3 runtimes isolados (`:8081..:8083`), benchmark de avaliação e captura do vídeo `navegacao-portal.webm`.
- [x] **T4 — Orquestrador PowerShell & Execução Real:** implementar `e2e-suite/executar-e2e-us007.ps1`, executar contra toda a stack integrada real e validar as 3 evidências geradas.
- [x] **T5 — Documentação & Sync do Cofre:** atualizar `US-008` (Camada 4 / DoD), `EP-002`, `README.md`, `apps/frontend/README.md`, `CHANGELOG.md` e `estado-sessao.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)
```gherkin
# language: pt
Funcionalidade: Estrutura E2E Integrada com casos da US-007 e Geração de Evidências
  Como Engenheiro de Plataforma (PER-02) ou Analista de Regras (PER-01)
  Quero executar uma suíte E2E única sobre os 3 motores e 17 cenários da US-007
  Para comprovar precisão, navegação no portal e desempenho com evidências auditáveis

  Cenário: CT-01 - Navegação contínua no Portal e carga dos 3 motores da US-007 (CA-01, CA-02)
    Dado que os serviços Control Plane (:8080), Portal (:4200) e os 3 engine-runtime (:8081..:8083) estão ativos
    Quando a suíte navega pelo Portal para /engines, detalhe do motor, /rules, /sandbox e /versions para cada motor da US-007
    Então todas as páginas renderizam sem erros e os 3 motores têm rascunhos salvos e versões publicadas

  Cenário: CT-02 - Validação de precisão dos 17 cenários da US-007 no Sandbox e nos Runtimes Isolados (CA-01, CA-02, RN-004, RN-005, RN-007, RN-009, RN-012)
    Dado os gabaritos oficiais simulacoes.json de credito, precificacao e antifraude
    Quando os 17 cenários são executados no Sandbox (DRAFT) e após convergência hot-reload via POST /api/v1/evaluate em cada runtime
    Então todos os 14 casos positivos retornam exatamente matched, fallbackApplied, appliedRuleId e output esperados
    E todos os 3 casos negativos retornam HTTP 422 com code = "INVALID_EVALUATION_INPUT"

  Cenário: CT-03 - Verificação de convergência hot-reload e Topologia ONLINE/SYNCHRONIZED no Portal (CA-01, RN-008, RN-010)
    Dado que novas versões foram publicadas para os 3 motores no Portal
    Quando a suíte navega até /topology e atualiza o painel
    Então todas as 3 instâncias aparecem como ONLINE e SYNCHRONIZED sem alertas de defasagem

  Cenário: CT-04 - Geração do Quadro de desempenho com métricas por etapa e benchmark (CA-03)
    Dado o encerramento da jornada E2E integrada
    Quando inspecionamos o diretório de evidências gerado
    Então existe o arquivo quadro-desempenho.md contendo latências por etapa (UI, Sandbox, convergência Kafka) e estatísticas min/avg/p50/p95/max por motor

  Cenário: CT-05 - Geração do Resultado da execução com status dos 17 cenários (CA-04)
    Dado o encerramento da jornada E2E integrada
    Quando inspecionamos o relatório resultado-execucao.md
    Então constam data/hora, versões publicadas, total aprovado vs reprovado e o detalhamento cenário a cenário

  Cenário: CT-06 - Geração do Vídeo com a navegação completa do Portal (CA-05, CA-06)
    Dado a gravação contínua ativada na execução Playwright
    Quando a página/contexto da jornada é encerrado
    Então existe o arquivo navegacao-portal.webm não vazio no mesmo diretório das demais evidências
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Evidência / Validação |
| :--- | :--- | :--- | :--- |
| `RN-001..003`, `RN-006` | `CA-01`, `CA-02` | `CT-01` | Navegação UI + `resultado-execucao.md` + `navegacao-portal.webm` |
| `RN-004`, `RN-005`, `RN-007`, `RN-009`, `RN-012` | `CA-01`, `CA-02` | `CT-02` | `17/17` Sandbox + `17/17` Runtime em `resultado-execucao.md` |
| `RN-008`, `RN-010` | `CA-01`, `CA-02` | `CT-03` | `/topology` em vídeo + `resultado-execucao.md` |
| — | `CA-03` | `CT-04` | `quadro-desempenho.md` / `.json` |
| — | `CA-04`, `CA-05`, `CA-06` | `CT-05`, `CT-06` | Comando único `executar-e2e-us007.ps1` + 3 arquivos gerados |

### 3.3 Alvos de Qualidade e Gate DoR
- **Gate DoR:** Casos da `US-007` já entregues e validados, contratos estáveis, arquitetura da suíte separada em `e2e-suite/` preservando `e2e/`, cenários `CT-01..CT-06` definidos. (**Aprovado**)
- **Alvos de validação:** `0` regressões nos testes unitários existentes (`npm.cmd test`), `100%` aprovação dos `17` cenários (Sandbox + Runtime), emissão válida dos 3 artefatos (`quadro-desempenho.md`, `resultado-execucao.md`, `navegacao-portal.webm`).

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Estrutura E2E executada de ponta a ponta utilizando os casos da `US-007` (`17` cenários no Sandbox + `17` nos runtimes isolados)
- [x] Quadro de desempenho, Resultado da execução e Vídeo com a navegação do portal gerados e validados após execução real
- [x] Documentação do projeto (`README.md`, `apps/frontend/README.md`, `CHANGELOG.md`, `estado-sessao.md`, `EP-002` e guia `evidencias-e2e/README.md`) sincronizada

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores (`2026-11-21`):**
  - **Execução E2E integrada (`US-008`):** `powershell -NoProfile -ExecutionPolicy Bypass -File .\Produtos\plataforma-decisao\e2e-suite\executar-e2e-us007.ps1` com Control Plane (`:8080`), Portal (`:4200`), MongoDB 8, Kafka 4.2.2 KRaft e 3 runtimes isolados (`:8081` `elegibilidade-credito-pf`, `:8082` `precificacao-desconto-comercial`, `:8083` `analise-fraude-transacao`) -> **`1 passed (16.6s)`** (`13.48s` de jornada; **`34/34` aprovações**, `0` falhas).
  - **Desempenho real medido (pacote `evidencias-e2e/20261121-170932/`):**
    - Convergência *hot-reload* Kafka (`v2`): Crédito `17.06 ms`, Precificação `16.84 ms`, Antifraude `24.52 ms`.
    - Avaliação nos 17 cenários (`RUNTIME_EVALUATE`): min `11.68 ms`, avg `14.86 ms`, `p95` `20.59 ms`, max `20.59 ms`.
    - Benchmark (`10` iterações por motor em `POST /evaluate`): Crédito avg `12.55 ms` (`p95` `14.01 ms`), Precificação avg `11.90 ms` (`p95` `15.18 ms`), Antifraude avg `14.93 ms` (`p95` `16.52 ms`).
    - Topologia `/topology`: 3 instâncias (`credito-e2e-1`, `preco-e2e-1`, `fraude-e2e-1`) `ONLINE` e `SYNCHRONIZED` em `v2`.
    - Evidências emitidas: `quadro-desempenho.md` (`3.663` bytes), `resultado-execucao.md` (`7.479` bytes) e `navegacao-portal.webm` (`3.487.948` bytes).
  - **Regressão Frontend (`apps/frontend`):** `npm.cmd test` (**`37` arquivos / `87` testes passando**, `0` falhas, `0` skips) e `npm.cmd run build` OK (`10.429s`).
- **Arquivos atualizados / criados no Projeto e Cofre:**
  - Estrutura & Orquestração: [playwright.e2e-suite.config.ts](../../apps/frontend/playwright.e2e-suite.config.ts), [evidence-writer.ts](../../apps/frontend/e2e-suite/evidence-writer.ts), [us007-integrado.spec.ts](../../apps/frontend/e2e-suite/us007-integrado.spec.ts), [executar-e2e-us007.ps1](../../e2e-suite/executar-e2e-us007.ps1), [evidencias-e2e/README.md](../../evidencias-e2e/README.md), [package.json](../../apps/frontend/package.json) e [.gitignore](../../../../.gitignore).
  - Documentação & Governança: [US-008-estrutura-testes-e2e-evidencias-desempenho-precisao.md](./US-008-estrutura-testes-e2e-evidencias-desempenho-precisao.md), [EP-002-runtime-isolado-sincrono-observabilidade.md](../../contexto/epicos/EP-002-runtime-isolado-sincrono-observabilidade.md), [README.md](../../README.md), [apps/frontend/README.md](../../apps/frontend/README.md), [CHANGELOG.md](../../CHANGELOG.md) e [estado-sessao.md](../../contexto/estado-sessao.md).
