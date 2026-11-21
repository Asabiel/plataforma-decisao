---
id: US-007
epico: EP-001
titulo: "Elaborar coleção completa de 3 exemplos de motores (crédito, precificação e antifraude) com massas e regras para simulação"
status: backlog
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

> **Nota para refinamento (sem construção de código):** definir o formato e diretório canônico dos artefatos da coleção (ex.: coleção estruturada em JSON / documentação guiada / script opcional de carga local apenas para testes manuais, caso desejado) garantindo alinhamento 1:1 com os contratos de [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md) e execução direta contra o Control Plane (`:8080`) e Portal Angular (`:4200`).

### 2.1 Análise de Impacto Arquitetural
*(A preencher na etapa de refinamento técnico via skill `refinar-historia-tecnica`)*

### 2.2 Contratos REST (OpenAPI)
- Reutiliza os contratos existentes (`US-001`..`US-003`), sem novos endpoints.

### 2.3 Mensageria Kafka (KRaft)
- N/A na `US-007` (escopo sem construção e baseado no Control Plane/Sandbox já entregues).

### 2.4 Modelagem MongoDB
- *(A confirmar no refinamento: coleção de artefatos versionada no repositório vs carga manual/script na base local `plataforma_decisao_db` sem alterar schemas.)*

### 2.5 Impacto Frontend Angular 22+
- N/A — sem criação ou alteração de código frontend.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
*(A preencher na etapa de refinamento técnico)*

### 2.7 Decomposição em Tarefas
- [ ] **T1 — Curadoria dos dados de clientes fictícios e contratos dos 3 motores (`credito`, `preco`, `antifraude`)**
- [ ] **T2 — Elaboração das Tabelas de Decisão completas (`DRAFT`) cobrindo `RN-003`, `RN-004`, `RN-005`, `RN-009` e `RN-012`**
- [ ] **T3 — Elaboração da coleção de payloads de entrada, cenários negativos e resultados esperados para simulação**
- [ ] **T4 — Validação prática dos 3 exemplos contra o ambiente local (`control-plane` + Sandbox Angular) e documentação de uso**

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

*(A preencher na etapa BDD / DoR via skill `garantir-qualidade`)*

### 3.1 Cenários BDD (Gherkin)
*(Pendente)*

### 3.2 Matriz de Rastreabilidade
*(Pendente)*

### 3.3 Alvos de Qualidade e Critérios de Aceitação da Coleção
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [ ] Coleção com os 3 exemplos de motores completos, dados de clientes fictícios, regras e payloads de simulação criada e validada sem alterar código de produção
- [ ] Simulação de todos os cenários positivos e negativos validada na prática no Control Plane / Sandbox local
- [ ] Documentação do projeto (`README.md`, `CHANGELOG.md`, `estado-sessao.md` e guia da coleção) sincronizada

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Evidências:** `<registrar validações reais após conclusão>`
- **Arquivos atualizados no Projeto / Cofre:** `<links>`
