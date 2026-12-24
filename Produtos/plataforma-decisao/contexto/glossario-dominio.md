---
tipo: glossario
camada: contexto-projeto
status: ativo
atualizado_em: 2026-12-24
tags: [glossario, ddd, linguagem-ubiqua, plataforma-decisao]
---

# Glossário de Domínio (Linguagem Ubíqua) — Plataforma Interna de Decisão

Para termos globais de engenharia e do Cofre, consulte [vault/00-indice/glossario.md](../../../vault/00-indice/glossario.md).

---

| Termo de Negócio | Definição Oficial | Sinônimos a Evitar | Entidade / História Relacionada |
| :--- | :--- | :--- | :--- |
| **Motor de Decisão (`Engine`)** | Unidade lógica isolada de decisão identificada por um `engineKey` único (ex.: `elegibilidade-credito`). | Serviço genérico, Worker | `Engine` / `US-001` |
| **Control Plane (Portal Único)** | Aplicação central onde motores são cadastrados, regras são editadas/simuladas/publicadas e instâncias são monitoradas. | Admin, Backoffice | `Portal` / `US-001`..`US-004` |
| **Execution Plane (Runtime Isolado)** | Container executável do motor parametrizado por `ENGINE_KEY`, que avalia requisições de forma autônoma em memória. | Microsserviço de cadastro | `EngineRuntime` / `US-005` |
| **Tabela de Decisão** | Conjunto ordenado de linhas (regras), cada uma composta por condições de entrada e valores de saída/decisão, regida por uma *Hit Policy*. | Planilha, Script | `DecisionTable` / `US-002` |
| **Hit Policy** | Estratégia que define como o motor resolve múltiplas linhas satisfeitas: `FIRST` (primeira linha na ordem) ou `PRIORITY` (maior prioridade numérica). | Ordem aleatória | `HitPolicy` / `US-002` |
| **Rascunho (`DRAFT`)** | Versão editável de um conjunto de regras ainda não publicada para os motores em execução. | Versão em produção | `RuleSetVersion` / `US-002` |
| **Snapshot Publicado (`PUBLISHED`)** | Versão imutável, numerada (`v1`, `v2`...) e distribuída aos containers isolados do motor via Kafka. | Rascunho ativo | `RuleSnapshot` / `US-004` |
| **Sandbox (Simulador)** | Ambiente de teste dentro do Portal para avaliar um JSON de entrada contra uma versão `DRAFT` ou `PUBLISHED` sem afetar métricas de produção. | Teste em prod | `Sandbox` / `US-003` |
| **Heartbeat de Instância** | Sinal periódico emitido por cada container de motor informando `engineType`, `engineKey`, `instanceId`, `activeVersion` e telemetria leve de execução (`executionsLastMinute`). | Ping de rede | `InstanceHeartbeat` / `US-006`, `US-014`, `US-016` |
| **Execuções no Último Minuto (`executionsLastMinute`)** | Quantidade de avaliações síncronas concluídas por uma instância em janela móvel dos últimos `60` segundos em `POST /api/v1/evaluate` (excluindo Sandbox e rejeições pré-avaliação `400`/`413`/`422`/`503`); exibida como `0` para instâncias `OFFLINE`. | Total histórico acumulado, Hits do Sandbox | `ExecutionRate` / `US-016` |
| **Desligamento Gracioso (`Graceful Shutdown` / `SHUTDOWN`)** | Encerramento controlado de um pod/instância ao receber `SIGTERM`, drenando requisições REST em voo e publicando sinal `SHUTDOWN` no tópico de heartbeat para removê-lo da visão ativa sem gerar falso alerta `OFFLINE`. | Kill abrupto (`SIGKILL`), Queda de nó | `LifecycleState` / `US-017` |
| **Motor KIE/DMN (`APACHE_KIE_DMN`)** | Tipo de motor de decisão executado sobre **Apache KIE (`kie-dmn-core`)** em microsserviço isolado próprio e controlado em área dedicada do Portal. | Motor nativo, Tabela JSON simples | `KieEngine` / `US-009`..`US-015` |
| **DMN (*Decision Model and Notation*)** | Padrão aberto OMG em XML (`.dmn`) para modelagem e execução de decisões de negócio em níveis de requisitos e lógica. | Fluxograma BPMN, Script imperativo | `DmnModel` / `US-010`..`US-015` |
| **DRD (*Decision Requirements Diagram*)** | Grafo acíclico visual dentro do DMN que expressa dependências entre dados de entrada, decisões intermediárias e decisões finais. | Fluxo de tela | `DecisionGraph` / `US-010`, `US-015` |
| **FEEL (*Friendly Enough Expression Language*)** | Linguagem funcional declarativa padrão do DMN usada para faixas (`[18..65]`), condições, listas e expressões determinísticas sem efeitos colaterais. | Código Java/Python arbitrário | `FeelExpression` / `US-010`, `US-011`, `US-015` |
