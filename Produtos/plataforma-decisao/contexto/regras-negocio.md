---
tipo: produto
camada: contexto-projeto
status: ativo
atualizado_em: 2026-11-20
tags: [regras-negocio, governanca, rastreabilidade, plataforma-decisao]
---

# Catálogo de Regras de Negócio — Plataforma Interna de Decisão

Este documento é a **fonte única de verdade** para todas as regras de negócio (`RN-XXX`) da **Plataforma Interna de Decisão**.

---

## Convenções de Governança

1. **ID imutável:** Cada regra recebe um identificador sequencial (`RN-001`, `RN-002`, ...).
2. **Ciclo de vida:** `proposta` | `ativa` | `alterada` | `obsoleta`.
3. **Rastreabilidade obrigatória:** Toda `RN-XXX` aponta para as histórias (`US-XXX`) e casos de teste (`CT-XX`) correspondentes.

---

## Registro de Regras de Negócio

| ID | Domínio / Módulo | Descrição da Regra | Critério de Verificação | Status | Histórias Vinculadas |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RN-001` | Motores | Todo motor deve possuir um `engineKey` único em formato `kebab-case` (letras minúsculas, números e hífen, ex.: `elegibilidade-credito`). | Cadastro rejeita duplicidade ou caracteres fora do padrão. | `proposta` | `US-001` |
| `RN-002` | Motores | Um motor deve declarar ao menos 1 campo de entrada e 1 campo de saída no seu contrato antes de publicar regras. | Validação impede publicação sem contrato mínimo definido. | `proposta` | `US-001`, `US-004` |
| `RN-003` | Regras / Tabela | Toda versão em edição (`DRAFT`) pertence a um único motor e cada linha da tabela deve referenciar exclusivamente campos declarados no contrato de entrada/saída daquele motor. | Edição rejeita referência a campo inexistente no contrato do motor. | `proposta` | `US-002` |
| `RN-004` | Regras / Avaliação | Na avaliação por Tabela de Decisão, uma linha só é considerada satisfeita (*matched*) quando **todas** as condições definidas naquela linha forem verdadeiras (`AND` intralinha). Condição sobre campo opcional (`required = false`) ausente ou nulo avalia para `false` (inclusive `NOT_EQUALS`). Linha sem condições atua como regra padrão (*fallback/else*), sendo permitida no máximo `1` por tabela e aplicada apenas quando nenhuma linha condicional casar. Cada linha deve declarar ao menos `1` campo de saída válido do contrato (saídas parciais permitidas). | Avaliador respeita `AND`, campo opcional ausente -> `false`, unicidade/precedência de fallback e saída mínima por linha. | `proposta` | `US-002`, `US-003`, `US-005` |
| `RN-005` | Regras / Hit Policy | A resolução de conflitos entre múltiplas linhas satisfeitas deve obedecer à *Hit Policy* configurada: `FIRST` (retorna a primeira linha na ordem) ou `PRIORITY` (retorna a de maior prioridade numérica; em caso de empate, vence a linha de menor posição `order` crescente). Linhas desabilitadas (`enabled = false`) são ignoradas na avaliação. | Testes unitários validam `FIRST`, `PRIORITY`, desempate determinístico por `order` e linhas desabilitadas. | `proposta` | `US-002`, `US-003`, `US-005` |
| `RN-006` | Versionamento | Versões publicadas (`PUBLISHED`) são estritamente imutáveis e recebem numeração sequencial crescente por motor (`1`, `2`, `3`...). Só é permitido publicar uma versão que contenha ao menos 1 regra válida. | Tentativa de alterar versão publicada ou publicar tabela vazia é recusada. | `proposta` | `US-004` |
| `RN-007` | Isolamento Runtime | Cada container do motor (`Execution Plane`) deve carregar e avaliar **exclusivamente** snapshots publicados do seu próprio `ENGINE_KEY`, ignorando eventos de publicação de outros motores. | Evento de publicação de `motor-B` não altera snapshot de `motor-A`. | `proposta` | `US-004`, `US-005` |
| `RN-008` | Autonomia Runtime | Se o motor receber requisição REST de avaliação enquanto o Control Plane estiver indisponível, deve avaliar normalmente usando o último snapshot válido carregado em memória. | Avaliação funciona com Control Plane offline após carga inicial. | `proposta` | `US-005` |
| `RN-009` | Avaliação / Sem Match | Se nenhuma linha da tabela de decisão for satisfeita para o payload recebido (e não houver linha fallback), o motor deve retornar decisão com `matched = false` e saída padrão configurada (sem erro HTTP 500). | Resposta explícita de `matched=false` retornada ao chamador. | `proposta` | `US-003`, `US-005` |
| `RN-010` | Topologia / Heartbeat | Uma instância de motor é considerada `ONLINE` no portal se enviou heartbeat dentro da janela configurada (ex.: últimos 30s) e `OFFLINE` após expirar o timeout; se `activeVersion` divergir da última versão publicada do motor, deve ser sinalizada como `DEFASADA` (*out-of-sync*). | Painel calcula corretamente `ONLINE`, `OFFLINE` e `DEFASADA`. | `proposta` | `US-006` |
| `RN-011` | Motores / Contratos | Alterações no contrato de um motor que removam ou mudem o tipo de campo referenciado pelo rascunho (`DRAFT`) ativo são bloqueadas com conflito (`409` / `RN-011`); versões já publicadas permanecem isoladas via `contractSnapshot` (`RN-006`). | Atualização de contrato incompatível com rascunho existente retorna `409 RN-011` e preserva o contrato anterior. | `proposta` | `US-001`, `US-002` |
| `RN-012` | Regras / Tipagem | Condições de regra devem usar exclusivamente operadores compatíveis com o `FieldType` do campo (`STRING`: `EQUALS, NOT_EQUALS, CONTAINS, IN`; `NUMBER`: `EQUALS, NOT_EQUALS, GREATER_THAN, GREATER_OR_EQUAL, LESS_THAN, LESS_OR_EQUAL, IN` com comparação decimal exata `BigDecimal`; `BOOLEAN`: `EQUALS, NOT_EQUALS`; `LIST`: `CONTAINS, EQUALS, NOT_EQUALS`) e valores compatíveis com o tipo declarado no contrato. | Validador rejeita operador/valor incompatível (`422`) e avaliador compara números via `BigDecimal.compareTo`. | `proposta` | `US-002`, `US-003`, `US-005` |
