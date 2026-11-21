---
id: US-007
epico: EP-001
titulo: "Elaborar coleção completa de 3 exemplos de motores (crédito, precificação e antifraude) com massas e regras para simulação"
status: concluida
prioridade: media
regras_negocio: [RN-001, RN-002, RN-003, RN-004, RN-005, RN-009, RN-012]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
tags: [historia, exemplos, massa-dados, sandbox, credito, precificacao, antifraude]
---

# US-007 — Elaborar coleção completa de 3 exemplos de motores (crédito, precificação e antifraude) com massas e regras para simulação

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD. Esta história possui escopo **sem construção de código** de produto, concentrando-se na geração e validação de uma coleção completa de exemplos, massas e casos de simulação.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Com o Control Plane, o editor de Tabelas de Decisão e o Sandbox já implementados (`US-001`, `US-002` e `US-003`), o Analista de Regras de Negócio (`PER-01`) e o Engenheiro de Plataforma (`PER-02`) precisam demonstrar, testar e explorar a plataforma com cenários realistas próximos à operação corporativa, sem ter que inventar contratos, cadastros de clientes e massas de entrada do zero.

Esta história **não envolve construção de funcionalidades novas no código da aplicação** — ela produz uma **coleção completa de 3 exemplos de motores** cobrindo domínios amplamente conhecidos (**Crédito PF**, **Precificação Comercial / Descontos** e **Análise Antifraude em Transações**), acompanhada de perfis fictícios de clientes, definições de contratos, tabelas de decisão e casos de simulação prontos para uso imediato no Portal e nas APIs REST.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** dispor de uma coleção estruturada contendo 3 exemplos completos de motores (**Crédito**, **Preço / Precificação Comercial** e **Antifraude**), com base fictícia de clientes, contratos tipados, regras de tabela de decisão e payloads de simulação com saídas esperadas
- **Para que** eu possa cadastrar, parametrizar e simular os 3 motores de ponta a ponta no Portal/Sandbox imediatamente após subir o ambiente, acelerando demonstrações, treinamentos e testes funcionais sem qualquer implementação adicional de código.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-001`: Identificadores únicos em formato `kebab-case` para os 3 motores (`elegibilidade-credito-pf`, `precificacao-desconto-comercial` e `analise-fraude-transacao`).
- `RN-002`: Contratos completos contendo campos tipados de entrada (`STRING`, `NUMBER`, `BOOLEAN`, `LIST`) e saída para cada motor.
- `RN-003`: Todas as condições e saídas das regras na coleção referenciam exclusivamente campos declarados no contrato de seu respectivo motor.
- `RN-004`: Regras demonstram combinação `AND` intralinha, comportamento de campo opcional ausente (`false`, inclusive em `NOT_EQUALS`), linha desabilitada, fallback único e saída mínima por linha.
- `RN-005`: Coleção exercita explicitamente as *Hit Policies* `PRIORITY` (incluindo desempate determinístico por `order`) e `FIRST`.
- `RN-009`: Cenários contemplam tanto captura por fallback quanto ausência de match sem fallback retornando saída padrão configurada.
- `RN-012`: Coleção utiliza todos os tipos (`STRING`, `NUMBER`, `BOOLEAN`, `LIST`), seus operadores compatíveis (`EQUALS`, `NOT_EQUALS`, `GREATER_THAN`, `GREATER_OR_EQUAL`, `LESS_THAN`, `LESS_OR_EQUAL`, `IN`, `CONTAINS`) e precisão decimal (`BigDecimal`).

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: A coleção cobre exatamente **3 domínios completos e distintos** — **Crédito PF** (`elegibilidade-credito-pf`), **Precificação Comercial** (`precificacao-desconto-comercial`) e **Análise Antifraude em Transações** (`analise-fraude-transacao`) — cada um contendo definição completa do motor, contrato de entrada/saída e Tabela de Decisão com múltiplas regras ordenadas, *Hit Policy* configurada (`FIRST` e `PRIORITY`), regra desabilitada, linha fallback e/ou saída padrão (`defaultOutput`).
- `CA-02`: A coleção inclui um catálogo de **clientes/perfis e contextos fictícios** (dados 100% sintéticos, sem qualquer dado pessoal real / em total conformidade LGPD), com atributos correlacionados aos payloads de entrada dos 3 motores.
- `CA-03`: Para cada um dos 3 motores, existem múltiplos casos de simulação documentando o **payload JSON de entrada** e o **resultado esperado** (`matched`, `fallbackApplied`, `appliedRuleId` e `output`), exercitando caminho feliz, desempate por prioridade/ordem (`RN-005`), comparação numérica decimal (`RN-012`), campo opcional ausente (`RN-004`), linha desabilitada ignorada, acionamento de fallback, retorno de saída padrão sem match (`RN-009`) e ao menos 1 cenário negativo por motor validando rejeição controlada (`422` / contrato).
- `CA-04`: Todos os payloads e definições de regras da coleção são 100% compatíveis com o funcionamento atual do Control Plane e do Sandbox (`US-001`, `US-002` e `US-003`), permitindo cadastro direto via Portal ou API REST e simulação imediata sem erro de validação estrutural.
- `CA-05`: Esta história **não cria nem altera código de produção** (backend Java ou frontend Angular); todas as entregas concentram-se na coleção de exemplos, dados de clientes fictícios, regras, cenários de simulação e instruções objetivas de execução/carga no ambiente local.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Definição completa de contrato (`inputFields` e `outputFields`) dos 3 motores (`elegibilidade-credito-pf`, `precificacao-desconto-comercial` e `analise-fraude-transacao`).
  - Tabelas de Decisão em formato compatível com rascunho (`DRAFT`) para cada motor.
  - Catálogo sintético de clientes/perfis fictícios que alimentam os casos de simulação.
  - Bateria de payloads de entrada e gabarito de respostas esperadas para simulação no Sandbox e/ou via HTTP/API.
  - Guia prático de uso/carga no ambiente local sem modificar o código da plataforma.
- **Não inclui (fora de escopo desta fatia):**
  - Construção de novas telas Angular, endpoints Java, jobs de carga automática no código da aplicação ou alteracões arquiteturais no backend/frontend.
  - Uso de dados reais de clientes ou informações sensíveis (LGPD).
  - Publicação e consumo distribuído via Kafka (`US-004`/`US-005` permanecem em histórias próprias).
- **Dependências:** [US-001](../concluidas/US-001-cadastrar-motor-decisao.md), [US-002](../concluidas/US-002-editar-tabela-decisao-rascunho.md) e [US-003](../concluidas/US-003-simular-regras-sandbox-portal.md) (já concluídas).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

> **Diretriz estrutural (`CA-05`):** esta história **não cria nem altera código de produção** (`apps/backend/` e `apps/frontend/` permanecem intocados). Todos os artefatos são versionados como coleção estruturada sob `Produtos/plataforma-decisao/exemplos/`, com contratos JSON 1:1 alinhados ao `control-plane` (`CreateEngineRequest`, `SaveRuleDraftRequest`, `SimulationRequest`) e validados contra o ambiente local em `:8080`.

### 2.1 Análise de Impacto Arquitetural
- **Diretório canônico da coleção:** `Produtos/plataforma-decisao/exemplos/`:
  - `clientes-ficticios.json`: catálogo sintético com `12` perfis fictícios (`CLI-001` a `CLI-012`) correlacionados aos casos de simulação dos 3 motores.
  - `elegibilidade-credito-pf/{engine.json,draft.json,simulacoes.json}`: Motor 1 (`elegibilidade-credito-pf`), *Hit Policy* `PRIORITY`, fallback explícito e cenários de desempate determinístico por `order`, precisão decimal `BigDecimal`, campo opcional ausente (`RN-004`), regra desabilitada e erro `422`.
  - `precificacao-desconto-comercial/{engine.json,draft.json,simulacoes.json}`: Motor 2 (`precificacao-desconto-comercial`), *Hit Policy* `FIRST`, tabela **sem fallback** com `defaultOutput` para exercitar ausência de match (`RN-009`), precisão decimal `BigDecimal`, operadores `IN` e `LIST CONTAINS`, campo opcional ausente, regra desabilitada e erro `422`.
  - `analise-fraude-transacao/{engine.json,draft.json,simulacoes.json}`: Motor 3 (`analise-fraude-transacao`), *Hit Policy* `PRIORITY`, regras de bloqueio prioritário, desafio MFA com desempate por `order`, fallback de aprovação, regra desabilitada, campo opcional ausente e erro `422`.
  - `README.md`: guia operacional de carga e simulação via Portal Angular (`:4200`), REST (`:8080`) e script utilitário.
  - `scripts/validar-exemplos-local.ps1`: script PowerShell local e idempotente para cadastrar/atualizar os 3 motores + rascunhos em `http://localhost:8080` e validar automaticamente todos os casos positivos e negativos em `simulacoes.json`.

### 2.2 Contratos REST (OpenAPI)
- Reutiliza integralmente os contratos existentes do Control Plane ([contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md)), sem novos endpoints:
  - `POST /api/v1/engines` (`CreateEngineRequest` — payloads em `engine.json`)
  - `GET /api/v1/engines/{engineKey}/draft` e `PUT /api/v1/engines/{engineKey}/draft` (`SaveRuleDraftRequest` — payloads em `draft.json`, preenchendo `version` quando já existir rascunho no ambiente)
  - `POST /api/v1/engines/{engineKey}/simulate` (`SimulationRequest` com `target: "DRAFT"` — payloads e gabaritos em `simulacoes.json`)

### 2.3 Mensageria Kafka (KRaft)
- N/A na `US-007` (escopo sem construção, baseado no Control Plane e Sandbox já entregues; os mesmos motores podem opcionalmente ser publicados manualmente pelo usuário no Portal para exercitar `US-004`/`US-005`/`US-006`).

### 2.4 Modelagem MongoDB
- Nenhum schema, coleção ou índice novo. O script utilitário e o uso via Portal utilizam exclusivamente os fluxos REST existentes que persistem nas coleções `engines` e `rule_drafts` da base `plataforma_decisao_db`.

### 2.5 Impacto Frontend Angular 22+
- N/A — sem criação ou alteração de código frontend. Todos os JSONs de `engine.json`, `draft.json` e `simulacoes.json` (`input`) são diretamente utilizáveis no formulário e no Editor JSON do Portal (`:4200`).

### 2.6 Requisitos Não Funcionais (Segurança, Conformidade LGPD, Idempotência)
- **Conformidade LGPD (Dados 100% Sintéticos):** nomes, identificadores (`CLI-001`..`CLI-012`), e-mails (`@exemplo.local`), faixas e atributos financeiros em `clientes-ficticios.json` são estritamente fictícios, sem CPF real, documento real ou dado pessoal identificável.
- **Idempotência de execução local:** `validar-exemplos-local.ps1` trata `409 RN-001` (motor já cadastrado) e consulta `GET /draft` para encadear o `version` corrente no `PUT /draft`, permitindo reexecuções repetidas com saída determinística (`exit 0` somente quando 100% dos casos passarem).
- **Precisão numérica e determinismo (`RN-005`, `RN-012`):** todos os limiares monetários/percentuais/escore exercitam valores com casas decimais compatíveis com `BigDecimal.compareTo`, garantindo igualdade exata independentemente de zeros à direita (ex.: `0.300 == 0.30` e `500.000 == 500.0`).

### 2.7 Decomposição em Tarefas
- [x] **T1 — Curadoria dos dados de clientes fictícios e contratos dos 3 motores (`credito`, `preco`, `antifraude`)**
- [x] **T2 — Elaboração das Tabelas de Decisão completas (`DRAFT`) cobrindo `RN-003`, `RN-004`, `RN-005`, `RN-009` e `RN-012`**
- [x] **T3 — Elaboração da coleção de payloads de entrada, cenários negativos e resultados esperados para simulação**
- [x] **T4 — Validação prática dos 3 exemplos contra o ambiente local (`control-plane` + script de simulação) e documentação de uso**

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
# language: pt
Funcionalidade: Coleção de exemplos completos de motores (Crédito PF, Precificação e Antifraude)
  Como Analista de Regras de Negócio ou Engenheiro de Plataforma
  Quero dispor de 3 exemplos completos compatíveis com o Control Plane e Sandbox
  Para demonstrar, validar e simular todos os recursos sem criar código adicional

  Cenário: CT-01 - Cadastro dos 3 motores de domínio distinto com tipagem completa (CA-01, RN-001, RN-002)
    Dado que os payloads "engine.json" definem "elegibilidade-credito-pf", "precificacao-desconto-comercial" e "analise-fraude-transacao"
    Quando cada payload é enviado para "POST /api/v1/engines" (ou atualizado quando já existente)
    Então os 3 motores são aceitos pelo Control Plane declarando campos STRING, NUMBER, BOOLEAN e LIST válidos

  Cenário: CT-02 - Parametrização das Tabelas de Decisão cobrindo PRIORITY, FIRST, fallback e defaultOutput (CA-01, RN-003, RN-004, RN-005, RN-009)
    Dado os rascunhos "draft.json" dos 3 motores com regras ordenadas, regra desabilitada e operadores compatíveis
    Quando cada rascunho é salvo em "PUT /api/v1/engines/{engineKey}/draft"
    Então todos os rascunhos são validados e persistidos sem erros de contrato ou tipagem (HTTP 200)

  Cenário: CT-03 - Desempate determinístico em Hit Policy PRIORITY por menor order (CA-03, RN-005)
    Dado o motor "elegibilidade-credito-pf" ou "analise-fraude-transacao" com duas regras casadas de mesma prioridade
    Quando simulamos o perfil correlacionado em "POST /api/v1/engines/{engineKey}/simulate"
    Então a resposta retorna matched = true e appliedRuleId igual à regra de menor posição (order)

  Cenário: CT-04 - Precisão decimal exata via BigDecimal (CA-03, RN-012)
    Dado limiares decimais como comprometimentoRenda <= 0.30 no Crédito e valorCarrinho >= 500.0 na Precificação
    Quando simulamos entradas com escala diferente (ex.: 0.300 e 500.000)
    Então a comparação numérica exata considera igualdade matemática e seleciona a regra esperada

  Cenário: CT-05 - Campo opcional ausente e regra desabilitada ignorada na avaliação (CA-03, RN-004, RN-005)
    Dado uma regra desabilitada (enabled = false) e outra com condição NOT_EQUALS sobre campo opcional ausente no input
    Quando simulamos o payload sem o campo opcional
    Então a regra desabilitada é marcada como ignorada, a condição NOT_EQUALS resulta em false e vence a regra esperada

  Cenário: CT-06 - Acionamento de fallback e retorno de saída padrão sem match RN-009 (CA-03, RN-004, RN-009)
    Dado o motor "elegibilidade-credito-pf" (com fallback) e o motor "precificacao-desconto-comercial" (sem fallback, com defaultOutput)
    Quando enviamos payloads que não satisfazem nenhuma regra condicional em ambos os motores
    Então o Crédito retorna matched = true, fallbackApplied = true e appliedRuleId = "credito-fallback-analise-manual"
    E a Precificação retorna matched = false, fallbackApplied = false, appliedRuleId = null e output igual a defaultOutput

  Cenário: CT-07 - Rejeição controlada 422 por violação de contrato na simulação (CA-03, RN-012)
    Dado um payload inválido em cada um dos 3 motores (campo obrigatório ausente ou tipo incompatível com FieldType)
    Quando enviamos para "POST /api/v1/engines/{engineKey}/simulate"
    Então o Control Plane retorna HTTP 422 com code = "INVALID_EVALUATION_INPUT"

  Cenário: CT-08 - Ausência de alteração em código de produção e conformidade LGPD (CA-02, CA-05)
    Dado o repositório ao final da US-007
    Quando inspecionamos git status e o arquivo clientes-ficticios.json
    Então não existem modificações em apps/backend/ nem em apps/frontend/ e todos os dados de clientes são 100% sintéticos
```

### 3.2 Matriz de Rastreabilidade
| Regra / Critério | Motor(es) / Artefato | Cenário BDD |
| :--- | :--- | :--- |
| `RN-001`, `RN-002`, `CA-01` | 3 arquivos `engine.json` | `CT-01` |
| `RN-003`, `RN-012`, `CA-01`, `CA-04` | 3 arquivos `draft.json` | `CT-02`, `CT-04` |
| `RN-005`, `CA-03` | `elegibilidade-credito-pf`, `analise-fraude-transacao`, `precificacao-desconto-comercial` | `CT-03`, `CT-05` |
| `RN-004`, `RN-009`, `CA-03` | `credito-fallback`, `precificacao` (`defaultOutput`), `NOT_EQUALS` em opcional ausente | `CT-05`, `CT-06` |
| `CA-03`, `RN-012` | Cenários negativos nos 3 `simulacoes.json` | `CT-07` |
| `CA-02`, `CA-05` | `clientes-ficticios.json`, `git status` | `CT-08` |

### 3.3 Alvos de Qualidade e Gate DoR
- **DoR:** Regras `RN-001..RN-005`, `RN-009`, `RN-012` ativas no catálogo, Camada 2 refinada com contratos 1:1 do `control-plane` e cenários `CT-01` a `CT-08` especificados. (**Aprovado**)
- **Critérios objetivos de conclusão da coleção:**
  1. `100%` dos casos positivos e negativos (`validar-exemplos-local.ps1`) aprovados contra `http://localhost:8080` real + MongoDB 8.
  2. `0` arquivos modificados sob `Produtos/plataforma-decisao/apps/backend/` ou `Produtos/plataforma-decisao/apps/frontend/` (`CA-05`).

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Coleção com os 3 exemplos de motores completos, dados de clientes fictícios, regras e payloads de simulação criada e validada sem alterar código de produção (`CA-05`)
- [x] Simulação de todos os cenários positivos e negativos validada na prática contra `control-plane :8080` + MongoDB 8 local (`17/17` cenários aprovados)
- [x] Documentação do projeto (`README.md`, `CHANGELOG.md`, `estado-sessao.md`, `EP-001` e guia da coleção `exemplos/README.md`) sincronizada

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Evidências (`2026-11-21`):**
  - **Execução 1 (Carga inicial `POST 201` + `PUT /draft version=0` + `17` simulações):** `powershell -NoProfile -ExecutionPolicy Bypass -File .\Produtos\plataforma-decisao\exemplos\scripts\validar-exemplos-local.ps1` contra `control-plane :8080` + `mongo:8` -> **`17 cenarios avaliados, 0 falha(s)`** (`elegibilidade-credito-pf`: `SIM-CRED-01..07` OK incluindo `422 INVALID_EVALUATION_INPUT`; `precificacao-desconto-comercial`: `SIM-PRECO-01..05` OK incluindo `RN-009` `matched=false` + `defaultOutput` e `422`; `analise-fraude-transacao`: `SIM-FRAUDE-01..05` OK).
  - **Execução 2 (Idempotência `PUT 200` + `PUT /draft version=1` + `17` simulações):** reexecução de `validar-exemplos-local.ps1` -> **`17 cenarios avaliados, 0 falha(s)`**.
  - **Inspeção de código de produção (`CA-05`):** `git status --short -uall` confirmou `0` arquivos alterados em `Produtos/plataforma-decisao/apps/backend/` ou `Produtos/plataforma-decisao/apps/frontend/`.
- **Arquivos atualizados / criados no Projeto e Cofre:**
  - Coleção de exemplos: [exemplos/README.md](../../exemplos/README.md), [clientes-ficticios.json](../../exemplos/clientes-ficticios.json), [elegibilidade-credito-pf](../../exemplos/elegibilidade-credito-pf/engine.json), [precificacao-desconto-comercial](../../exemplos/precificacao-desconto-comercial/engine.json), [analise-fraude-transacao](../../exemplos/analise-fraude-transacao/engine.json) e [validar-exemplos-local.ps1](../../exemplos/scripts/validar-exemplos-local.ps1).
  - Documentação e governança: [US-007-colecao-exemplos-motores-simulacao.md](./US-007-colecao-exemplos-motores-simulacao.md), [EP-001-portal-parametrizacao-regras.md](../../contexto/epicos/EP-001-portal-parametrizacao-regras.md), [README.md](../../README.md), [CHANGELOG.md](../../CHANGELOG.md) e [estado-sessao.md](../../contexto/estado-sessao.md).
