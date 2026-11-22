---
id: ADR-0003
tipo: adr
camada: contexto-projeto
status: aceita
data: 2026-11-21
atualizado_em: 2026-11-21
decisores: [Usuário, Agente Arquiteto]
tags: [adr, arquitetura, apache-kie, dmn, feel, java-25, spring-boot-4, control-plane, execution-plane]
---

# ADR-0003 — Motor de Decisão Padrão DMN com Apache KIE (`kie-dmn-core`) Embarcado e Segregação de Domínio

## Contexto e Declaração do Problema
A **Plataforma Interna de Decisão** consolidou nos épicos `EP-001` e `EP-002` uma trilha nativa baseada em Tabelas de Decisão JSON (`decision-core`), persistida em coleções próprias (`engines`, `rule_drafts`, `rule_snapshots`) e executada no runtime `engine-runtime`.

Para evoluir a plataforma com suporte ao padrão aberto **DMN** (*Decision Model and Notation* — incluindo **DRD**, *Decision Tables* compostas com `COLLECT SUM`, *Scorecards* e expressões **FEEL**), via **Apache KIE**, surgiram quatro riscos técnicos e arquiteturais críticos:

1. **Compatibilidade de Framework e Stack (`Java 25 LTS` + `Spring Boot 4.2.0` + `Jackson 3`):** Os starters Spring Boot oficiais do Apache KIE / Kogito ainda miram a geração Spring Boot 3.x (Jackson 2 `com.fasterxml.jackson.*` e autoconfigurações acopladas), enquanto nossa plataforma utiliza **Spring Boot 4.2.0**, **Jackson 3 (`tools.jackson.*`)**, **JUnit 6** e **Java 25 LTS**.
2. **Isolamento Operacional e Cognitivo (`RN-013`):** Misturar metadados, editores, snapshots, tópicos Kafka ou telas de motores nativos (`NATIVE`) com modelos XML `.dmn` (`APACHE_KIE_DMN`) causaria acoplamento acidental e confusão para usuários de negócio (`PER-01`) e SREs (`PER-02`).
3. **Peso de Frontend e Segurança de XML (`RN-014`):** Um editor visual DMN agrega scripts e estilos significativos ao bundle web, e payloads `.dmn` aceitos via API REST/Kafka precisam de limite estrito contra payload gigante e ataques XXE (*XML External Entity*).
4. **Latência e Autonomia no Execution Plane (`RN-015`):** A compilação de um `.dmn` (parser XML + build FEEL/Efesto/bytecode) é ordens de grandeza mais custosa que uma avaliação em memória; realizá-la por requisição comprometeria o p95 síncrono.

---

## Fatores de Decisão
- **Paridade e Zero Quebra na Stack Atual:** Manter `Java 25 LTS`, `Spring Boot 4.2.0`, `Jackson 3`, `PITest` e zero regressão nos fluxos nativos (`US-001` a `US-008`).
- **Segregação Explícita (`RN-013`):** Área exclusiva no Portal (`/kie-engines`), rotas REST próprias (`/api/v1/kie-engines`), *bounded context* separado (`kiedmn`) e coleções MongoDB isoladas (`kie_engines`, futuras `kie_drafts` e `kie_snapshots`).
- **Autonomia Offline e Baixa Latência:** Avaliar DMN em memória no runtime sem MongoDB e sem parsing XML por requisição.
- **Portabilidade Open Standard:** Executar XML DMN 1.3–1.5 aderente ao padrão OMG sem vendor lock-in.

---

## Opções Consideradas

1. **Adotar `kie-server` ou Kogito Spring Boot Starters (`kogito-spring-boot-starter`) diretamente:**
   - **Rejeitada:** Os starters Kogito geram conflito direto de autoconfiguração, starters Web/Jackson 2 e dependências com **Spring Boot 4.2.0 (`tools.jackson.*`)**, além de exporem contratos REST próprios não aderentes ao modelo da plataforma (`RFC 9457 ProblemDetail`, Embedded Outbox, Heartbeat).
2. **Embutir apenas a biblioteca pura Java `org.kie:kie-dmn-core:10.2.0` (sem starters Kogito) em *bounded context* e microsserviço segregados:**
   - **Escolhida e validada via Spike (Fase 0 da `US-009`):**
     - `kie-dmn-core:10.2.0` resolveu normalmente do Maven Central e compilou em Java 25 (`release 25`).
     - A dependência transitiva `com.fasterxml.jackson.*:2.21.8` (usada internamente por `kie-dmn-feel` / `pmml-model`) coexiste em namespace distinto do Jackson 3 (`tools.jackson.*:3.1.8`) usado pelo Spring Boot 4.2.0 sem conflito de classes.
     - Testes de compilação e avaliação DMN 1.5 + Decision Table FEEL (`>= 700` -> `"APROVADO"`, fallback `-` -> `"REPROVADO"`) e toda a suíte existente do `control-plane` (`125/125`) executaram com sucesso.
3. **Executar motor DMN em processo externo não-JVM (Node/WASM):**
   - **Rejeitada:** Duplicaria infraestrutura, observabilidade, mensageria Kafka e perderia o avaliador oficial Apache KIE DMN (Drools/FEEL/Efesto) em Java.

---

## Decisão Tomada

1. **Biblioteca DMN Pura (`org.kie:kie-dmn-core:10.2.0`) Sem Starters Kogito:**
   - Gerenciar `org.kie:kie-dmn-core` com versão centralizada `<apache-kie.version>10.2.0</apache-kie.version>` no POM pai (`apps/backend/pom.xml`), utilizada via `DMNRuntimeBuilder` / `DMNRuntime` dentro de adaptadores de infraestrutura (`adapter/out/kie/`), mantendo os pacotes `domain/` e `application/` 100% puros em Java 25.
   - Expor um probe leve (`KieDmnRuntimeProbeAdapter`) e um `HealthIndicator` Actuator (`kieDmn`) no `control-plane` para monitorar continuamente a operacionalidade do runtime KIE DMN na stack.

2. **Segregação Estrutural no Control Plane e Portal (`RN-013`):**
   - Criar o *bounded context* dedicado `com.plataformadecisao.controlplane.kiedmn` reutilizando apenas `EngineKey` (`decision-core`) e `PagedResponse`/`ProblemDetail`.
   - Persistir motores DMN na coleção dedicada `kie_engines` (índice único `idx_kie_engines_engine_key_unique`) com `engineType = "APACHE_KIE_DMN"` e metadados DMN (`modelNamespace`, `modelName`).
   - Expor API segregada em `/api/v1/kie-engines` e área exclusiva no Portal Angular em `/kie-engines` (`Motores DMN (KIE)`), preservando intactos `/api/v1/engines` e `/engines`.

3. **Diretrizes Arquiteturais para as Próximas Histórias do Épico (`US-010` a `US-015`):**
   - **Editor Visual DMN Lazy-Loaded (`US-010`):** Carregar o editor apenas na rota `/kie-engines/:engineKey/editor` via *lazy loading*, sem onerar o bundle inicial do Portal.
   - **Proteção XML XXE e Limite de Payload (`RN-014`, `US-010`):** Bloquear `DOCTYPE` / entidades externas no parser XML antes da compilação KIE e limitar cada `.dmn` a `<= 512 KB`, garantindo também tráfego Kafka bem abaixo de `1 MB`.
   - **Novo Execution Plane (`kie-engine-runtime` — `US-013`) e Pré-compilação no Hot-Reload (`RN-015`):** Compilar o `DMNModel`/`DMNRuntime` uma única vez no bootstrap/hot-reload Kafka e efetuar troca atômica lock-free em memória; zero acesso a MongoDB no runtime e zero parsing XML nas chamadas `POST /api/v1/evaluate`.
   - **Topologia Diferenciada (`RN-016`, `US-014`):** Identificar explicitamente `engineType = APACHE_KIE_DMN` nos eventos de heartbeat e visão dedicada DMN.

---

## Consequências

### Positivas
- **Compatibilidade real comprovada em Java 25 LTS e Spring Boot 4.2.0** sem downgrade de plataforma nem conflito entre Jackson 2 (interno do FEEL) e Jackson 3 (Web/Kafka/Mongo do Spring Boot 4).
- **Zero impacto nos motores nativos (`US-001` a `US-008`):** APIs, coleções, stores e fluxos nativos permanecem intocados.
- **Arquitetura hexagonal limpa:** Nenhum import de `org.kie.*` ou `org.drools.*` contamina `domain/` ou `application/`.

### Negativas / Trade-offs e Mitigações
- **Presença transitiva de XStream (`1.4.21`) via `kie-dmn-backend`:** Na inicialização DMN sob JDK 25, o XStream emite um aviso (*warning*) não bloqueante de `sun.misc.Unsafe::objectFieldOffset`.
  *Mitigação:* Isolado no adapter `adapter/out/kie/`; monitorar atualização futura da linha Apache KIE (`10.x` / `11.x`) que remova ou atualize o uso de `Unsafe` antes de futuras versões do JDK que removam o método.
- **Necessidade de namespace XML padrão explícito nos `.dmn`:** Sem `xmlns="..."` padrão na tag `<definitions>`, o `DefinitionsConverter` registra `WARN`.
  *Mitigação:* Garantir `xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"` nos templates e exemplos `.dmn` gerados pela plataforma.
- **Tamanho adicional de dependências no runtime JVM (`kie-dmn-core` + `drools-compiler`/`ecj`/`saxon`):** Mantido restrito apenas aos serviços que realmente avaliam ou validam DMN (`control-plane` e futuro `kie-engine-runtime`), mantendo `engine-runtime` nativo enxuto.

---

## Links e Referências
- Decisões anteriores: [ADR-0001](./ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](./ADR-0002-modelo-regras-outbox-fanout-runtime.md)
- Épico relacionado: [EP-003](../epicos/EP-003-motor-decisao-apache-kie-dmn.md)
- História inauguradora: [US-009](../../historias/concluidas/US-009-cadastro-motores-kie-dmn-area-portal.md)
- Regra de negócio vinculada: `RN-013` em [regras-negocio.md](../regras-negocio.md)
