---
tipo: template
camada: 01-produto
status: template
atualizado_em: 2026-11-20
tags: [regras-negocio, governanca, rastreabilidade, template]
---

# Template Canônico — Catálogo de Regras de Negócio

> **Instrução de uso:** Cada projeto mantém seu catálogo vivo em `Produtos/<slug-do-projeto>/contexto/regras-negocio.md`. Nenhuma regra de negócio deve existir apenas no código-fonte sem estar registrada e rastreada no catálogo do respectivo projeto.

---

## Convenções de Governança

1. **ID imutável:** Cada regra recebe um identificador sequencial por projeto (`RN-001`, `RN-002`, ...). Nunca reutilize o ID de uma regra removida.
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
