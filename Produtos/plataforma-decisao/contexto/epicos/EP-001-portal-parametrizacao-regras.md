---
id: EP-001
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: alta
atualizado_em: 2026-11-22
tags: [epico, control-plane, portal, tabela-decisao]
---

# EP-001 — Portal Único de Parametrização e Governança de Regras

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Centralizar o cadastro de motores, edição visual de tabelas de decisão, simulação segura e publicação versionada em um único portal de governança.
- **Hipótese de negócio:** Acreditamos que entregando um **Control Plane único com simulador e versionamento imutável** para o Analista de Regras (`PER-01`) e Engenheiro de Plataforma (`PER-02`), reduziremos o tempo de alteração de regras de dias para segundos sem risco de publicar regras não testadas.

---

## 2. Escopo Funcional de Alto Nível
- Cadastro de motores de decisão (`engineKey`) com contrato tipado de entrada e saída.
- Editor de Tabela de Decisão (`DRAFT`) com condições JSON (estilo DMN simplificado) e *Hit Policy* (`FIRST`, `PRIORITY`).
- Simulador (Sandbox) pré-publicação com rastreabilidade da linha casada.
- Publicação de versões imutáveis e notificação assíncrona via Kafka para os motores isolados.

### Fora de Escopo deste Épico
- Suporte a expressões CEL ou scripts Python (evolução futura).
- Fluxo de aprovação em duas etapas (maker-checker).

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :--- | :--- | :--- | :--- |
| 1 | `US-001` | Cadastrar motor de decisão e contrato de entrada/saída | `concluida` |
| 2 | `US-002` | Criar e editar tabela de decisão em rascunho (`DRAFT`) | `concluida` |
| 3 | `US-003` | Simular regras no Sandbox do portal antes de publicar | `concluida` |
| 4 | `US-004` | Publicar versão imutável e distribuir evento de atualização | `concluida` |
| 5 | `US-007` | Coleção completa de 3 exemplos de motores (crédito, preço e antifraude), clientes fictícios, regras e massas para simulação (sem construção de código) | `concluida` |

---

## 4. Dependências e Riscos de Negócio
- Manter o modelo de definição de regra extensível desde o início para acomodar novos formatos além da Tabela de Decisão no futuro.
