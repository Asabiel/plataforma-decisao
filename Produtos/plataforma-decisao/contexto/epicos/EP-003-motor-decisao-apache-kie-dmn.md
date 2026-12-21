---
id: EP-003
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: alta
atualizado_em: 2026-12-21
tags: [epico, apache-kie, dmn, drd, feel, execution-plane, portal]
---

# EP-003 — Motores de Decisão Padrão DMN com Apache KIE e Gestão Dedicada no Portal

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Capacitar a plataforma a suportar modelos abertos **DMN** (*Decision Model and Notation* — incluindo **DRD**, *Decision Tables* avançadas com `COLLECT SUM`, *Scorecards* e expressões **FEEL**), executados por um novo microsserviço isolado baseado em **Apache KIE**, e geridos por uma área exclusiva no Portal Único sem impactar nem misturar operação com os motores nativos (`EP-001` e `EP-002`).
- **Hipótese de negócio:** Acreditamos que oferecendo uma **linha completa e isolada para motores Apache KIE / DMN (cadastro, editor visual DMN, sandbox, publicação, runtime isolado e topologia)** para o Analista de Regras (`PER-01`) e o Engenheiro de Plataforma (`PER-02`), atenderemos cenários avançados de decisão composta e portabilidade padrão de mercado mantendo a mesma simplicidade operacional e segurança do MVP nativo.

---

## 2. Escopo Funcional de Alto Nível
- Área exclusiva no Portal Angular (`/kie-engines`) segregada dos motores nativos (`/engines`).
- Cadastro de motores `APACHE_KIE_DMN` com isolamento de metadados e validação estrita.
- Edição visual de diagramas DMN/DRD/FEEL em rascunho com importação/exportação `.dmn`, proteção XXE e limite `512 KB`.
- Simulação pré-publicação (*Sandbox DMN*) exibindo resultados intermediários do DRD e alertas FEEL.
- Publicação imutável de snapshots `.dmn`, Embedded Outbox e distribuição via tópico Kafka dedicado.
- Novo microsserviço isolado de Execution Plane (`kie-engine-runtime`) baseado em **`kie-dmn-core` embarcado** (Zero MongoDB, pré-compilação no *hot-reload*, avaliação REST síncrona e autonomia offline).
- Emissão de heartbeat com `engineType = APACHE_KIE_DMN` e acompanhamento na área exclusiva DMN e Topologia.
- Pacote demonstrativo `.dmn` (`DRD` + `Scorecard COLLECT SUM`) e validação E2E comparativa com evidências.

### Fora de Escopo deste Épico
- Execução de regras DRL (*Drools Rule Language* / *Forward-Chaining*) ou modelos PMML binários externos (pode ser avaliado em épico posterior).
- Migração automática ou conversão entre tabelas JSON nativas (`EP-001`) e XML `.dmn`.
- Controle de acesso RBAC / aprovação *maker-checker* (demanda transversal futura).

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :---: | :--- | :--- | :---: |
| 1 | [US-009](../../historias/concluidas/US-009-cadastro-motores-kie-dmn-area-portal.md) | Cadastro de motores Apache KIE/DMN, validação de arquitetura (`ADR-0003`) e área exclusiva no Portal | `concluida` |
| 2 | [US-010](../../historias/concluidas/US-010-editor-visual-dmn-rascunho-portal.md) | Editor visual DMN (*lazy-loaded*) no Portal e gestão segura de rascunhos `.dmn` (`<= 512 KB`, anti-XXE) | `concluida` |
| 3 | [US-011](../../historias/concluidas/US-011-sandbox-dmn-simulacao-portal.md) | Sandbox DMN *read-only* no Portal com execução de DRD, saídas intermediárias e diagnóstico FEEL | `concluida` |
| 4 | [US-012](../../historias/concluidas/US-012-publicacao-imutavel-dmn-outbox-kafka.md) | Publicação imutável de snapshots `.dmn`, Embedded Outbox e distribuição Kafka dedicada | `concluida` |
| 5 | [US-013](../../historias/concluidas/US-013-executar-motor-isolado-apache-kie-runtime.md) | Novo microsserviço `kie-engine-runtime` (`kie-dmn-core`, zero MongoDB, pré-compilação em *hot-reload*, avaliação REST síncrona) | `concluida` |
| 6 | [US-014](../../historias/concluidas/US-014-heartbeat-topologia-instancias-portal.md) | Heartbeat `APACHE_KIE_DMN`, painel de topologia DMN e Compose multi-instância | `concluida` |
| 7 | [US-015](../../historias/concluidas/US-015-exemplos-dmn-benchmark-e2e-evidencias.md) | Coleção de exemplos `.dmn` (DRD + Scorecard `COLLECT SUM`) e suíte E2E integrada com quadro comparativo | `concluida` |

---

## 4. Dependências, Riscos e Estratégias de Mitigação Assumidas
1. **Compatibilidade Apache KIE 10.x com Java 25 LTS e Spring Boot 4.2:** utilizar **`kie-dmn-core` puro embarcado** sem depender de starters Spring Boot 3.x do Kogito, evitando conflitos de autoconfiguração e Jackson 3 (`US-009`, `US-013`).
2. **Peso do editor DMN no frontend:** isolar o editor visual DMN (`@kie-tools/dmn-editor-standalone`) em rota estritamente *lazy-loaded* (`/kie-engines/:engineKey/editor`), sem aumentar o bundle inicial do Portal (`US-010`).
3. **Segurança e tamanho de payload XML (XXE / Kafka):** bloquear DTDs e entidades externas no parser antes da compilação e impor teto de **`512 KB`** por `.dmn`, mantendo eventos Kafka bem abaixo de `1 MB` (`RN-014`, `US-010`, `US-012`).
4. **Latência em runtime na avaliação síncrona:** pré-compilar o modelo DMN (`DMNModel`/`DMNRuntime`) apenas na carga inicial e no *hot-reload*, realizando troca atômica lock-free em memória sem parsing XML durante chamadas `POST /api/v1/evaluate` (`RN-015`, `US-013`).
5. **Segregação operacional de domínios:** separar APIs/coleções/tópicos ou particionar explicitamente por `engineType` (`NATIVE` vs `APACHE_KIE_DMN`) desde o cadastro e na topologia (`RN-013`, `RN-016`).
