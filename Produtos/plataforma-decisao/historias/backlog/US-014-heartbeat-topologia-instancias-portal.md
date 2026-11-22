---
id: US-014
epico: EP-003
titulo: "Registrar heartbeat de instâncias Apache KIE e visualizar topologia dedicada no Portal"
status: backlog
prioridade: media
regras_negocio: [RN-008, RN-010, RN-013, RN-016]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
tags: [historia, apache-kie, dmn, heartbeat, topologia, observabilidade, ep-003]
---

# US-014 — Registrar heartbeat de instâncias Apache KIE e visualizar topologia dedicada no Portal

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Com os containers isolados `kie-engine-runtime` em operação (`US-013`), o Engenheiro de Plataforma (`PER-02`) e o Analista de Regras (`PER-01`) precisam saber, em tempo real na própria área DMN do Portal (e diferenciadamente na topologia geral), quais instâncias Apache KIE estão vivas (`ONLINE`/`OFFLINE`) e se alguma réplica ficou em versão anterior (`DEFASADA`).

Para evitar mistura operacional com os motores de Tabela de Decisão nativos, o sinal de *heartbeat* e os painéis de controle precisam identificar explicitamente o tipo do motor (`APACHE_KIE_DMN` vs `NATIVE`).

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** visualizar na área exclusiva DMN do Portal (e diferenciadamente na topologia) o status em tempo real e a versão compilada ativa de cada instância `kie-engine-runtime`, além de dispor de ambiente Compose multi-instância pronto para subir os runtimes KIE
- **Para que** eu confirme rapidamente a convergência após publicações de modelos `.dmn` e identifique containers defasados ou offline sem confundir com instâncias nativas.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-008`: Falhas de envio de heartbeat nunca podem bloquear ou degradar a avaliação REST síncrona em `kie-engine-runtime`.
- `RN-010`: Janela de conectividade (`ONLINE`/`OFFLINE`, padrão `30s`) e detecção de versão defasada (`DEFASADA` quando `activeVersion != latestPublishedVersion`).
- `RN-013`, `RN-016` *(propostas)*: Identificação obrigatória de `engineType` (`APACHE_KIE_DMN` vs `NATIVE`), segregação operacional na área exclusiva DMN e diferenciação explícita nas consultas de topologia.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Emissão periódica e pós-reload em `kie-engine-runtime`:** Cada instância `kie-engine-runtime` emite heartbeat periódico e disparo imediato logo após ativar/pré-compilar um novo snapshot `.dmn`, identificando `engineKey`, `instanceId`, `engineType = APACHE_KIE_DMN`, `activeVersion` e timestamps, mantendo avaliações `/evaluate` íntegras mesmo se o broker falhar (`RN-008`).
- `CA-02` **Ingestão monotônica e classificação por tipo (`RN-016`):** O Control Plane registra os heartbeats com garantia monotônica (`lastHeartbeatAt`), TTL automático de limpeza e cálculo de `ONLINE`/`OFFLINE`/`DEFASADA` comparando `activeVersion` contra a última versão publicada do respectivo motor DMN, permitindo filtragem por `engineType`.
- `CA-03` **Visibilidade dedicada na área DMN e Topologia:** A tela de detalhes do motor DMN exibe a seção de instâncias em execução filtrada para aquele motor; o painel exclusivo/filtro DMN mostra apenas instâncias `APACHE_KIE_DMN` e o painel `/topology` exibe claramente o badge de tipo (`KIE DMN` vs `Nativo`), garantindo que motores nativos não sofram regressão.
- `CA-04` **Execução local multi-instância:** Arquivo Compose dedicado permite subir múltiplas instâncias `kie-engine-runtime` em rede local conectadas ao Control Plane e Kafka para testes e demonstrações.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Módulo `heartbeat` em `kie-engine-runtime` acoplado à ativação de snapshot DMN compilado.
  - Evolução compatível da ingestão/consulta de topologia com `engineType` (`NATIVE` default retrocompatível para instâncias antigas e `APACHE_KIE_DMN` para os runtimes KIE).
  - Visualização de instâncias na área `/kie-engines` + filtro/badge por tipo em `/topology` + Compose local para runtimes KIE.
- **Não inclui (fora de escopo desta fatia):**
  - Alertas externos por e-mail/Slack/PagerDuty ou autoescalonamento Kubernetes.
- **Diretriz de Mitigação:** preservar retrocompatibilidade de contratos para `engineType = NATIVE` quando ausente em eventos anteriores e filtrar estritamente por tipo na área exclusiva KIE/DMN.
- **Dependências:** `US-006` (`Topologia base`) e `US-013` (`kie-engine-runtime`).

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
- [ ] Heartbeat KIE, filtragem por `engineType` e painéis Portal/Topologia implementados
- [ ] Testes unitários verdes, mutação (PITest/Stryker), Testcontainers e Playwright E2E verdes
- [ ] Documentação, diagramas e Compose local sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:** `<registrar resultados reais após execução>`
- **Arquivos atualizados no Projeto / Cofre:** `<links>`
