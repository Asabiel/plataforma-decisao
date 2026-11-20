---
name: escrever-documentacao
description: >-
  Atua como Documentation Writer para criar, revisar e sincronizar documentação técnica e de produto
  usando Diátaxis, diagramas C4/Mermaid, ADRs (MADR), CHANGELOG, READMEs e runbooks. Use ao concluir
  histórias, tomar decisões arquiteturais, alterar contratos/portas ou evitar drift entre código e o Cofre.
---

# Escrever Documentação (Documentation Writer)

Esta habilidade garante que a documentação humana e o Cofre de Contexto permaneçam vivos, claros, verificáveis e 100% sincronizados com o código implementado.

---

## Contexto Obrigatório a Carregar (Progressive Disclosure)

1. [padroes-documentacao.md](../../../vault/05-documentacao/padroes-documentacao.md) — framework Diátaxis, Mermaid/C4 e política anti-drift.
2. [changelog-template.md](../../../vault/05-documentacao/changelog-template.md) e [CHANGELOG.md](../../../CHANGELOG.md).
3. Carregue conforme o tipo de tarefa documental:
   - Para diagramas, tutoriais, guias, referências ou explicações: [guia-diataxis-e-c4.md](./references/guia-diataxis-e-c4.md).
   - Para fechamento de história ou auditoria do Cofre: [sincronizacao-cofre.md](./references/sincronizacao-cofre.md).
   - Para nova decisão arquitetural: [_template-adr.md](../../../vault/02-arquitetura/adrs/_template-adr.md).

---

## Passo a Passo Operacional

1. **Classificar a Necessidade Documental:**
   - Identifique o quadrante Diátaxis (Tutorial, How-To, Referência ou Explicação) e o arquivo alvo dentro de `Produtos/<slug>/` (`README.md`, `docs/`) ou no Cofre Global (`vault/`).
   - Nunca misture um tutorial passo a passo com uma tabela exaustiva de referência no mesmo bloco sem separação clara.

2. **Auditar Fatos no Repositório Real (Zero Alucinação):**
   - Antes de documentar comandos, endpoints, nomes de classes, portas ou flags, **leia os arquivos reais** (`pom.xml`, `package.json`, `application*.yml`, `docker-compose.yml`, controllers, código Angular) do projeto alvo.
   - Nunca documente comportamento planejado como se já estivesse implementado; marque claramente o que é futuro se aplicável.

3. **Redigir com Clareza e Diagramas:**
   - Siga as diretrizes de [guia-diataxis-e-c4.md](./references/guia-diataxis-e-c4.md) para criar ou atualizar diagramas C4/Mermaid de contexto, containers ou sequência.
   - Mantenha todos os links Markdown relativos válidos.

4. **Executar Sincronização Anti-Drift (ao concluir história ou entrega):**
   - Siga o roteiro completo de [sincronizacao-cofre.md](./references/sincronizacao-cofre.md):
     - Atualizar `Produtos/<slug>/CHANGELOG.md` (`[Unreleased]`) e [CHANGELOG.md](../../../CHANGELOG.md) na raiz quando houver mudanças globais no Cofre/Infra/Skills.
     - Preencher Camada 4 da história (`US-XXX`) com evidências reais e mover de `Produtos/<slug>/historias/em-desenvolvimento/` para `concluidas/` (após validação local e DoD).
     - Atualizar [Produtos/README.md](../../../Produtos/README.md), `Produtos/<slug>/contexto/{regras-negocio.md, glossario-dominio.md, adrs/}` e, quando aplicável, o Cofre Global (`vault/`).

5. **Validar Qualidade Editorial:**
   - Revise usando [checklist-documentacao.md](./resources/checklist-documentacao.md).

---

## Referências e Recursos

- [Guia Diátaxis e Diagramas C4 em Mermaid](./references/guia-diataxis-e-c4.md)
- [Protocolo de Sincronização Anti-Drift do Cofre](./references/sincronizacao-cofre.md)
- [Checklist de Revisão Documental](./resources/checklist-documentacao.md)

---

## Critérios de Validação

- Todo comando, caminho, porta e símbolo citado na documentação existe exatamente conforme escrito no repositório.
- `CHANGELOG.md` e Camada 4 da história refletem a entrega realizada.
- Zero links internos Markdown quebrados e diagramas Mermaid sintaticamente válidos.
