---
tipo: glossario
camada: contexto-projeto
status: ativo
atualizado_em: 2026-11-20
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
| **Heartbeat de Instância** | Sinal periódico emitido por cada container de motor informando `engineKey`, `instanceId` e `activeVersion`. | Ping de rede | `InstanceHeartbeat` / `US-006` |
