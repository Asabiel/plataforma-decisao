---
id: US-015
epico: EP-003
titulo: "Criar coleção de exemplos DMN (DRD + Scorecard COLLECT SUM), Insomnia e suíte E2E comparativa com evidências"
status: backlog
prioridade: media
regras_negocio: [RN-006, RN-007, RN-008, RN-010, RN-013, RN-014, RN-015, RN-016]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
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
- `RN-013`, `RN-014`, `RN-015`, `RN-016` *(propostas)*: Segregação na área DMN, limites de segurança (`<= 512 KB`, anti-XXE), pré-compilação em *hot-reload* e visibilidade por `engineType`.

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
- [ ] Exemplos `.dmn`, collection Insomnia e suíte E2E DMN implementados e executados contra ambiente real
- [ ] Quadro de desempenho, Resultado da execução e Vídeo gerados e validados
- [ ] Documentação do projeto (`README.md`, `CHANGELOG.md`, `estado-sessao.md` e `EP-003`) sincronizada

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:** `<registrar resultados reais após execução>`
- **Arquivos atualizados no Projeto / Cofre:** `<links>`
