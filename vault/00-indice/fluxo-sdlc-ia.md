---
tipo: processo
camada: 00-indice
status: ativo
atualizado_em: 2026-11-20
tags: [sdlc, fluxo, handoff, gates, ia]
---

# Fluxo SDLC Assistido por IA

Este documento define o fluxo ponta a ponta para transformar uma ideia de produto em software testado, documentado e executando localmente, utilizando as habilidades do repositório.

---

## Diagrama do Fluxo

```mermaid
flowchart TD
    S0["Ideia / Demanda de Produto"] --> S1["Fase 1: História de Negócio<br/>Skill: criar-historia-negocio"]
    S1 --> S2["Fase 2: Refinamento Técnico<br/>Skill: refinar-historia-tecnica"]
    S2 --> S3["Fase 3: Casos de Teste BDD<br/>Skill: garantir-qualidade (Modo BDD)"]
    S3 --> G1{"Gate DoR<br/>Negócio + Técnico + BDD OK?"}
    G1 -- "Não" --> S2
    G1 -- "Sim (mover p/ refinadas/)" --> S4A["Fase 4A: Backend Java 25 / Spring Boot 4<br/>Skill: desenvolver-backend-java"]
    G1 -- "Sim (mover p/ refinadas/)" --> S4B["Fase 4B: Frontend Angular 22+<br/>Skill: desenvolver-frontend-angular"]
    S4A --> S5["Fase 5: Qualidade Contínua<br/>Skill: garantir-qualidade (Unit, Mutação, Integração/E2E)"]
    S4B --> S5
    S5 --> G2{"Gate DoD<br/>Testes + Mutação + Build OK?"}
    G2 -- "Falhou" --> S4A
    G2 -- "Aprovado" --> S6["Fase 6: Documentação & Sync do Cofre<br/>Skill: escrever-documentacao"]
    S6 --> S7["Fase 7: Execução & Validação Local<br/>Skill: rodar-projeto-local"]
    S7 --> END["História movida para concluidas/"]
```

---

## Tabela de Handoffs entre Fases

| Fase | Habilidade | Entrada Mínima | Artefatos Produzidos / Atualizados | Critério de Passagem (Gate) |
| :--- | :--- | :--- | :--- | :--- |
| **1. Negócio** | `criar-historia-negocio` | Demanda + `Produtos/<projeto>/contexto/{visao-produto.md, regras-negocio.md}` | Nova US em `Produtos/<projeto>/historias/backlog/` (Camada 1), novas `RN-XXX` e termos no `glossario-dominio.md` | Critérios INVEST e checklist de negócio atendidos |
| **2. Engenharia** | `refinar-historia-tecnica` | US com Camada 1 + `vault/02-arquitetura/` | Camada 2 da US preenchida (APIs, Kafka `<slug>.*`, MongoDB `<slug>_db`, Angular, RNFs, tarefas) + eventual nova ADR | Checklist de engenharia fullstack completo |
| **3. Qualidade BDD** | `garantir-qualidade` (Modo 1) | US com Camadas 1 e 2 + `Produtos/<projeto>/contexto/regras-negocio.md` | Camada 3 da US preenchida (Gherkin `CT-XXX` + matriz de rastreabilidade) | **DoR aprovado**: história movida para `Produtos/<projeto>/historias/refinadas/` |
| **4. Desenvolvimento** | `desenvolver-backend-java` / `desenvolver-frontend-angular` | US em `refinadas/` | História movida para `em-desenvolvimento/`, código em `Produtos/<projeto>/apps/` + testes iniciais | Código compila, segue padrões e implementa todos os CAs/CTs |
| **5. Garantia de Qualidade** | `garantir-qualidade` (Modos 2, 3 e 4) | Código + US em `em-desenvolvimento/` | Testes unitários refinados, mutação PITest/Stryker, Testcontainers/Playwright | **DoD técnico**: 100% testes verdes e limiares de mutação atingidos |
| **6. Documentação** | `escrever-documentacao` | US implementada e validada | Camada 4 da US preenchida, READMEs, `CHANGELOG.md` do projeto, ADRs e sync do projeto/Cofre | **DoD documental**: zero drift entre código e documentos, links válidos |
| **7. Operação Local** | `rodar-projeto-local` | Projeto em `Produtos/<projeto>/` + `infra/local/docker-compose.yml` | Ambiente validado (MongoDB, Kafka KRaft, Backend, Frontend saudáveis) | Healthcheck local aprovado; US movida para `concluidas/` |

---

## Ciclo de Feedback

- **Dúvida de regra durante o refinamento ou código:** pare e acione `criar-historia-negocio` para formalizar a regra em `Produtos/<projeto>/contexto/regras-negocio.md` (modelo em [_template-regras-negocio.md](../01-produto/_template-regras-negocio.md)) antes de implementar.
- **Mudança arquitetural relevante:** registre uma nova ADR a partir de [_template-adr.md](../02-arquitetura/adrs/_template-adr.md) antes de codificar.
- **Mutantes sobreviventes:** nunca relaxe o threshold; adicione ou fortaleça cenários de teste unitário até eliminar os mutantes relevantes de domínio/aplicação.
