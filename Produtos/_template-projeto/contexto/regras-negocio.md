---
tipo: produto
camada: contexto-projeto
status: ativo
atualizado_em: 2026-11-20
tags: [regras-negocio, governanca, rastreabilidade]
---

# Catálogo de Regras de Negócio — `<Nome do Projeto>`

Este documento é a **fonte única de verdade** para todas as regras de negócio (`RN-XXX`) deste projeto. Nenhuma regra de negócio deve existir apenas no código-fonte sem estar registrada e rastreada aqui.

---

## Convenções de Governança

1. **ID imutável:** Cada regra recebe um identificador sequencial (`RN-001`, `RN-002`, ...). Nunca reutilize o ID de uma regra removida.
2. **Ciclo de vida:**
   - `proposta` — Identificada na criação da história, aguardando validação.
   - `ativa` — Aprovada e vigente no sistema.
   - `alterada` — Substituída por uma nova regra (informe a substituta nas observações).
   - `obsoleta` — Não se aplica mais (mantenha no catálogo para histórico).
3. **Rastreabilidade obrigatória:** Toda `RN-XXX` ativa deve apontar para as histórias (`US-XXX`) que a implementam e os casos de teste (`CT-XX`) ou suítes que a validam.

---

## Registro de Regras de Negócio

| ID | Domínio / Módulo | Descrição da Regra | Critério de Verificação | Status | Histórias Vinculadas |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RN-000` | *(Exemplo)* | *(Exemplo: Todo valor monetário deve ser >= 0,01 e usar escala de 2 casas decimais)* | *(Teste unitário de Value Object rejeita zero e negativos)* | `exemplo` | `—` |

---

## Detalhamento de Regras Complexas (Opcional)

Quando uma regra possuir tabela verdade, cálculo específico ou máquina de estados, documente o detalhamento abaixo referenciando o ID correspondente (`### RN-XXX — Título`).
