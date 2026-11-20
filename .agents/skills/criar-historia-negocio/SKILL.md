---
name: criar-historia-negocio
description: >-
  Cria, estrutura e fatia histórias de usuário de negócio, épicos e regras de negócio
  com critérios INVEST e critérios de aceite objetivos. Use quando o usuário pedir para
  criar histórias de negócio, definir regras de negócio, estruturar épicos, revisar escopo
  funcional ou fatiar demandas grandes antes do refinamento técnico.
---

# Criar História de Negócio

Esta habilidade atua como Product Owner / Analista de Negócios para transformar ideias ou demandas em histórias de usuário claras, independentes e orientadas a valor dentro da pasta do respectivo projeto em `Produtos/<slug-do-projeto>/`.

---

## Contexto Obrigatório a Carregar (Progressive Disclosure)

1. Identifique o **projeto alvo** em [Produtos/README.md](../../../Produtos/README.md) (`Produtos/<slug-do-projeto>/`).
2. Carregue o contexto do projeto alvo:
   - `Produtos/<slug>/contexto/visao-produto.md` (modelo em [_template-visao-produto.md](../../../vault/01-produto/_template-visao-produto.md))
   - `Produtos/<slug>/contexto/personas.md` (modelo em [_template-personas.md](../../../vault/01-produto/_template-personas.md))
   - `Produtos/<slug>/contexto/regras-negocio.md` (modelo em [_template-regras-negocio.md](../../../vault/01-produto/_template-regras-negocio.md))
   - `Produtos/<slug>/contexto/glossario-dominio.md`
3. Carregue do Cofre Global:
   - [_template-historia.md](../../../vault/03-historias/_template-historia.md) — estrutura oficial das histórias.
   - [glossario.md](../../../vault/00-indice/glossario.md) — vocabulário base do repositório.
   - *(Se houver necessidade de criar um épico antes da história, leia [_template-epico.md](../../../vault/01-produto/epicos/_template-epico.md).)*

---

## Passo a Passo Operacional

1. **Garantir Projeto Isolado em `Produtos/`:**
   - Identifique para qual projeto (`<slug-do-projeto>` em `kebab-case`) a demanda pertence.
   - Se for um **novo projeto** que ainda não existe em `Produtos/`, crie `Produtos/<slug-do-projeto>/` copiando `Produtos/_template-projeto/`, atualize o `README.md` do projeto e registre-o na tabela de [Produtos/README.md](../../../Produtos/README.md) antes de criar histórias.

2. **Entender a Demanda e o Valor:**
   - Identifique a persona (`PER-XX`), a dor/necessidade resolvida e o impacto de negócio esperado.
   - Se `visao-produto.md` ou `personas.md` do projeto ainda estiverem vazios/rascunho ou houver ambiguidades críticas de regra de negócio, faça perguntas objetivas ao usuário antes de assumir regras silenciosamente.

3. **Avaliar Tamanho e Fatiamento (INVEST + SPIDR):**
   - Consulte [criterios-invest-e-fatiamento.md](./references/criterios-invest-e-fatiamento.md).
   - Se a demanda abarcar múltiplos fluxos independentes, proponha o fatiamento em `US-XXX`, `US-YYY` (eventualmente agrupadas em `Produtos/<slug>/contexto/epicos/EP-XXX.md`).

4. **Catalogar Regras de Negócio e Linguagem Ubíqua do Produto:**
   - Para cada nova regra identificada, atribua o próximo ID sequencial (`RN-001`, `RN-002`...) em `Produtos/<slug>/contexto/regras-negocio.md` com status `proposta` ou `ativa`.
   - Registre novos termos de domínio em `Produtos/<slug>/contexto/glossario-dominio.md`.

5. **Redigir a Camada 1 da História:**
   - Determine o próximo ID `US-XXX` verificando os arquivos existentes em `Produtos/<slug>/historias/`.
   - Crie `Produtos/<slug>/historias/backlog/US-XXX-slug-descritivo.md` copiando a estrutura de [_template-historia.md](../../../vault/03-historias/_template-historia.md).
   - Preencha **exclusivamente** o frontmatter e a **Camada 1 — Visão de Negócio** (`RN-XXX`, `CA-01...`, escopo vs fora de escopo, dependências). Mantenha as Camadas 2, 3 e 4 como placeholders para as próximas skills.
   - **Não invente detalhes técnicos de banco, endpoints ou frameworks na Camada 1** (isso pertence à skill `refinar-historia-tecnica`).

6. **Validar Qualidade de Negócio:**
   - Revise a história usando [checklist-negocio.md](./resources/checklist-negocio.md).
   - Indique claramente ao usuário o próximo passo recomendado: acionar `refinar-historia-tecnica` para evoluir a Camada 2 da história.

---

## Referências e Recursos

- [Critérios INVEST e Técnicas de Fatiamento SPIDR](./references/criterios-invest-e-fatiamento.md)
- [Checklist de Revisão de Negócio](./resources/checklist-negocio.md)

---

## Critérios de Validação

- Projeto isolado em `Produtos/<slug-do-projeto>/` e cadastrado em `Produtos/README.md`.
- Arquivo criado em `Produtos/<slug>/historias/backlog/US-XXX-*.md` com `status: backlog` no frontmatter.
- Regras novas registradas em `Produtos/<slug>/contexto/regras-negocio.md` sem conflito de IDs.
- Critérios de aceite (`CA-XX`) observáveis e aprovados no checklist de negócio.
