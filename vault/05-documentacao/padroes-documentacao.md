---
tipo: documentacao
camada: 05-documentacao
status: ativo
atualizado_em: 2026-11-20
tags: [documentacao, diataxis, c4, mermaid, docs-as-code]
---

# Padrões de Documentação (Docs-as-Code)

Toda documentação do repositório segue a filosofia **Docs-as-Code**: versionada em Git ao lado do código, escrita em Markdown claro em PT-BR e mantida livre de desatualizações (*anti-drift*).

---

## 1. Framework Diátaxis

Antes de criar ou editar um documento, identifique seu quadrante no **Diátaxis** para evitar misturar formatos:

| Quadrante | Foco | Quando Escrever | Onde Fica |
| :--- | :--- | :--- | :--- |
| **Tutoriais** | Aprender fazendo (guiado) | Onboarding de novo dev ou primeiro exercício | `README.md` (seção inicial) |
| **Guias How-To** | Resolver uma tarefa prática | Passos para executar algo específico | `vault/05-documentacao/runbooks/` |
| **Referência** | Descrever fatos técnicos exatos | Portas, contratos REST/Kafka, comandos, stack | `vault/02-arquitetura/`, `vault/06-operacao-local/` |
| **Explicação** | Entender o porquê das decisões | Contexto arquitetural, trade-offs, visão de domínio | `vault/02-arquitetura/adrs/`, `padroes-arquitetura.md` |

---

## 2. Diagramas C4 em Mermaid

Prefira diagramas **Mermaid** (`flowchart TD`, `flowchart LR`, `sequenceDiagram`, `erDiagram`, `stateDiagram-v2`) versionáveis em texto puro.

Regras práticas:
- Sempre coloque rótulos com parênteses/caracteres especiais entre aspas: `id["Serviço Backend (Spring Boot 4)"]`.
- Evite tags HTML complexas nos nós; use `<br/>` apenas para quebra de linha simples quando necessário.
- Mantenha diagramas focados (5 a 12 nós por diagrama) para legibilidade.

---

## 3. Política Anti-Drift (Sincronização Obrigatória)

Documentação desatualizada é pior que ausência de documentação. Ao concluir qualquer entrega:
1. Atualize `Produtos/<projeto>/CHANGELOG.md` (e [CHANGELOG.md](../../CHANGELOG.md) na raiz quando houver mudança global no Cofre/Habilidades/Infra) na seção `[Unreleased]`.
2. Verifique se novas `RN-XXX` (`Produtos/<projeto>/contexto/regras-negocio.md`), termos (`glossario-dominio.md` / [glossario.md](../00-indice/glossario.md)), catálogo em [Produtos/README.md](../../Produtos/README.md), contratos, variáveis ou portas mudaram e atualize os arquivos afetados.
3. Valide que todos os links relativos em Markdown apontam para caminhos reais.
4. Use a habilidade [escrever-documentacao](../../.agents/skills/escrever-documentacao/SKILL.md) como etapa padrão antes de mover uma história para `Produtos/<projeto>/historias/concluidas/`.
