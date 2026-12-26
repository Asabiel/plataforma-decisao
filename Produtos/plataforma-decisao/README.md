# Plataforma Interna de Decisão (`Produtos/plataforma-decisao/`)

Plataforma distribuída de motores de regras isolados (Execution Plane em containers independentes e configuráveis por `ENGINE_KEY`) geridos por um **Portal Único de Parametrização** (Control Plane).

---

O [guia de navegação do Portal](./docs/portal.md) descreve o painel inicial, a investigação de incidentes, os catálogos e a consulta de evidências locais.

## Visão Geral e Configuração de Isolamento

- **Slug do Projeto:** `plataforma-decisao`
- **Banco MongoDB (na infra compartilhada):** `plataforma_decisao_db`
- **Prefixo de Tópicos Kafka:** `plataforma-decisao.<entidade>.<evento>.v1`
- **Portas Locais Previstas:**
  - Portal / Control Plane Backend: `8080`
  - Gateway Central Stateless (`decision-gateway`): `8088`
  - Portal Frontend Angular: `4200`
  - Instâncias de Motor Isolado (`engine-runtime`): `8081`, `8082`, `8083`, ... (parametrizáveis por container)
  - Instâncias de Motor Apache KIE DMN (`kie-engine-runtime`): `8091`, `8092`, `8093` via [docker-compose.kie-runtimes.yml](./infra/local/docker-compose.kie-runtimes.yml) (`8081` padrão local em processo)

---

## Arquitetura Conceitual

```mermaid
flowchart LR
    UI["Portal Único (Angular 22+)<br/>Parametrização, Sandbox & Topologia"] -->|"REST (:8080)"| CP["Control Plane<br/>(Spring Boot 4 + Java 25)"]
    CP -->|"plataforma_decisao_db"| DB[("MongoDB 8")]
    CP -->|"Publica versão (rules.published.v1)"| K["Apache Kafka 4 KRaft"]
    K -->|"Hot-reload snapshot"| E1["Motor Isolado: elegibilidade-credito<br/>(1..N containers)"]
    K -->|"Hot-reload snapshot"| E2["Motor Isolado: alerta-fraude<br/>(1..N containers)"]
    E1 -->|"Heartbeat (runtime.heartbeat.v1)"| K
    E2 -->|"Heartbeat (runtime.heartbeat.v1)"| K
    Client["Sistemas Consumidores"] -->|"POST /api/v1/evaluate (REST Síncrono)"| E1
    Client -->|"POST /api/v1/evaluate (REST Síncrono)"| E2
```

---

## Navegação do Projeto

- **Checkpoint Atual da Sessão:** [estado-sessao.md](./contexto/estado-sessao.md)
- **Contexto de Negócio:** [visao-produto.md](./contexto/visao-produto.md), [personas.md](./contexto/personas.md), [regras-negocio.md](./contexto/regras-negocio.md), [glossario-dominio.md](./contexto/glossario-dominio.md)
- **Épicos:** [EP-001](./contexto/epicos/EP-001-portal-parametrizacao-regras.md), [EP-002](./contexto/epicos/EP-002-runtime-isolado-sincrono-observabilidade.md), [EP-003](./contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md), [EP-004](./contexto/epicos/EP-004-observabilidade-telemetria-execucao-portal.md), [EP-005](./contexto/epicos/EP-005-prontidao-kubernetes-alta-disponibilidade.md), [EP-006](./contexto/epicos/EP-006-seguranca-mudanca-e-governanca.md), [EP-007](./contexto/epicos/EP-007-experimentacao-segura-e-explicabilidade.md), [EP-008](./contexto/epicos/EP-008-escala-eventos-analytics-e-conectividade.md) e [EP-009](./contexto/epicos/EP-009-decision-intelligence-hibrida-e-ciclo-multi-ambiente.md)
- **ADRs do Projeto:** [ADR-0001](./contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](./contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md), [ADR-0003](./contexto/adrs/ADR-0003-motor-apache-kie-dmn.md), [ADR-0004](./contexto/adrs/ADR-0004-prontidao-kubernetes-multi-no.md), [ADR-0005](./contexto/adrs/ADR-0005-autenticacao-oidc-rbac-maker-checker.md), [ADR-0006](./contexto/adrs/ADR-0006-experimentos-shadow-champion-challenger.md), [ADR-0007](./contexto/adrs/ADR-0007-trilha-auditoria-lgpd-e-analytics-assincrono.md), [ADR-0008](./contexto/adrs/ADR-0008-gateway-central-e-avaliacao-assincrona-kafka.md), [ADR-0009](./contexto/adrs/ADR-0009-conectores-enriquecimento-ssrf-resiliencia.md), [ADR-0010](./contexto/adrs/ADR-0010-modelos-preditivos-ml-pmml-onnx-gridfs.md), [ADR-0011](./contexto/adrs/ADR-0011-assistente-autoria-ia-e-contrafactuais-deterministicos.md) e [ADR-0012](./contexto/adrs/ADR-0012-multi-tenancy-logico-promocao-assinada-e-gitops.md)
- **Documentação Técnica (`docs/`):** [contratos-rest-control-plane.md](./docs/contratos-rest-control-plane.md), [contratos-rest-engine-runtime.md](./docs/contratos-rest-engine-runtime.md), [contratos-rest-kie-engine-runtime.md](./docs/contratos-rest-kie-engine-runtime.md), [contratos-rest-decision-gateway.md](./docs/contratos-rest-decision-gateway.md), [revalidacao-completa-sistema.md](./docs/revalidacao-completa-sistema.md), [repositorios-exemplo-producao.md](./docs/repositorios-exemplo-producao.md), [boas-decisoes-e-padroes.md](./docs/boas-decisoes-e-padroes.md) e [arquitetura-componentes.drawio](./docs/arquitetura-componentes.drawio)
- **Histórias Concluídas:**
  - [US-001 — Cadastrar motor de decisão e definir contrato de entrada e saída](./historias/concluidas/US-001-cadastrar-motor-decisao.md)
  - [US-002 — Criar e editar tabela de decisão em rascunho com condições JSON e Hit Policy](./historias/concluidas/US-002-editar-tabela-decisao-rascunho.md)
  - [US-003 — Simular execução de regras no Sandbox do portal antes de publicar](./historias/concluidas/US-003-simular-regras-sandbox-portal.md)
  - [US-004 — Publicar versão imutável de regras e distribuir evento via Kafka](./historias/concluidas/US-004-publicar-versao-regras-e-distribuir.md)
  - [US-005 — Executar motor isolado configurável com avaliação síncrona REST e hot-reload](./historias/concluidas/US-005-executar-motor-isolado-avaliacao-rest.md)
  - [US-006 — Registrar heartbeat das instâncias isoladas e visualizar topologia no portal](./historias/concluidas/US-006-heartbeat-topologia-instancias-portal.md)
  - [US-007 — Coleção completa de 3 exemplos de motores (crédito, precificação e antifraude), clientes fictícios e simulações](./historias/concluidas/US-007-colecao-exemplos-motores-simulacao.md)
  - [US-008 — Estrutura de testes E2E integrados com casos da `US-007` gerando evidências de desempenho, resultado e vídeo](./historias/concluidas/US-008-estrutura-testes-e2e-evidencias-desempenho-precisao.md)
  - [US-009 — Área exclusiva DMN (Apache KIE) no Portal e cadastro segregado de motores](./historias/concluidas/US-009-cadastro-motores-kie-dmn-area-portal.md)
  - [US-010 — Editor visual DMN sob demanda e rascunhos seguros (anti-XXE / 512 KB)](./historias/concluidas/US-010-editor-visual-dmn-rascunho-portal.md)
  - [US-011 — Sandbox DMN read-only no Portal (execução DRD e diagnóstico FEEL)](./historias/concluidas/US-011-sandbox-dmn-simulacao-portal.md)
  - [US-012 — Publicação imutável DMN, Embedded Outbox e Kafka](./historias/concluidas/US-012-publicacao-imutavel-dmn-outbox-kafka.md)
  - [US-013 — Novo microsserviço isolado `kie-engine-runtime` (pré-compilação em hot-reload)](./historias/concluidas/US-013-executar-motor-isolado-apache-kie-runtime.md)
  - [US-014 — Heartbeat `APACHE_KIE_DMN` e topologia dedicada no Portal](./historias/concluidas/US-014-heartbeat-topologia-instancias-portal.md)
  - [US-015 — Exemplos DMN (DRD + Scorecard `COLLECT SUM`) e suíte E2E comparativa](./historias/concluidas/US-015-exemplos-dmn-benchmark-e2e-evidencias.md)
  - [US-016 — Exibir quantidade de execuções no último minuto por instância e por motor no Portal](./historias/concluidas/US-016-exibir-execucoes-ultimo-minuto-topologia-portal.md)
  - [US-017 — Preparar motores (nativo e Apache KIE) e Control Plane para Kubernetes multi-nó](./historias/concluidas/US-017-prontidao-kubernetes-multi-no-motores.md)
  - [US-018 — Realizar rollback imutável em 1 clique e visualizar diff estrutural entre versões](./historias/concluidas/US-018-rollback-um-clique-e-diff-visual-versoes.md)
  - [US-019 — Executar análise estática de qualidade de regras (gaps, overlaps e redundâncias)](./historias/concluidas/US-019-analise-estatica-qualidade-regras-gaps-overlaps.md)
  - [US-020 — Manter suíte de testes de regressão (JSON/CSV e .scesim) como gate de publicação](./historias/concluidas/US-020-suite-testes-regressao-gate-publicacao.md)
  - [US-021 — Implementar autenticação OIDC/JWT, RBAC e aprovação 4-olhos (Maker-Checker)](./historias/concluidas/US-021-autenticacao-oidc-rbac-aprovacao-quatro-olhos.md)
  - [US-022 — Executar experimentos em Shadow Mode e Champion/Challenger com split de tráfego](./historias/concluidas/US-022-shadow-mode-e-champion-challenger-split-trafego.md)
  - [US-023 — Executar backtesting e simulação em lote (What-If) com matriz de impacto](./historias/concluidas/US-023-backtesting-e-simulacao-em-lote-what-if.md)
  - [US-024 — Persistir trilha de auditoria (LGPD) e exibir Decision Trace visual no Portal](./historias/concluidas/US-024-trilha-auditoria-persistida-decision-trace-visual.md)
  - [US-025 — Suportar avaliação assíncrona via Kafka e Gateway central stateless de roteamento](./historias/concluidas/US-025-execucao-assincrona-kafka-e-gateway-central-roteamento.md)
  - [US-026 — Exibir Decision Analytics (hit-rate por regra, regras mortas e alertas de drift)](./historias/concluidas/US-026-decision-analytics-hit-rate-e-deteccao-drift.md)
  - [US-027 — Gerenciar conectores de enriquecimento de dados pré-avaliação com cache e fallback](./historias/concluidas/US-027-enriquecimento-dados-conectores-cache-fallback.md)
  - [US-028 — Integrar modelos preditivos ML (PMML e ONNX) versionados às decisões](./historias/concluidas/US-028-modelos-preditivos-ml-integrados-pmml-onnx.md)
  - [US-029 — Oferecer assistente de autoria por IA (somente DRAFT) e análise contrafactual no Sandbox](./historias/concluidas/US-029-assistente-autoria-ia-e-explicacoes-contrafactuais.md)
  - [US-030 — Suportar multi-tenancy lógico, pacotes de promoção assinados (DEV→HML→PRD) e GitOps](./historias/concluidas/US-030-promocao-multi-ambiente-multi-tenancy-gitops.md)
  - [US-031 — Medir a decisão assíncrona (`EP-010`)](./historias/concluidas/US-031-correlacao-kafka.md)
  - [US-032 — Acompanhar totais por rodada (`EP-010`)](./historias/concluidas/US-032-totais-da-rodada.md)
  - [US-033 — Medir continuidade e propagação (`EP-010`)](./historias/concluidas/US-033-continuidade-kind.md)
  - [US-034 — Investigar incidentes na Topologia (`EP-010`)](./historias/concluidas/US-034-topologia-operacional.md)
  - [US-035 — Portal por tarefa (`EP-011`)](./historias/concluidas/US-035-portal.md)
- **Histórias em Backlog:** *(todas as histórias `US-001` a `US-035` / `EP-001` a `EP-011` concluídas)*
- **Operação, continuidade e portal:** [EP-010](./contexto/epicos/EP-010-operacao.md), [EP-011](./contexto/epicos/EP-011-portal.md), [continuidade-kind.md](./docs/continuidade-kind.md), [portal.md](./docs/portal.md) e [estado-sessao.md](./contexto/estado-sessao.md).
- **Manifestos Kubernetes (`US-017`):** [infra/k8s/README.md](./infra/k8s/README.md) (Kustomize `base/` + `overlays/{dev,prod}`)
- **Repositórios Satélites de Produção (AKS/EKS — Portal-First):** [Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) (`NATIVE`) e [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm) (`APACHE_KIE_DMN`) — guia e matriz de sincronização obrigatória em [repositorios-exemplo-producao.md](./docs/repositorios-exemplo-producao.md)
- **Coleção de Exemplos & Simulação (`US-007` & `US-015`):** [exemplos/](./exemplos/README.md) (nativos + `exemplos/dmn/` `credito-scorecard-dmn` e `elegibilidade-seguro-dmn` + collections Insomnia v4)
- **Suíte E2E Integrada & Evidências (`US-008` & `US-015`):** [executar-e2e-us007.ps1](./e2e-suite/executar-e2e-us007.ps1), [evidencias-e2e/README.md](./evidencias-e2e/README.md), [executar-e2e-us015.ps1](./e2e-suite/executar-e2e-us015.ps1) e [evidencias-e2e-dmn/README.md](./evidencias-e2e-dmn/README.md) (`quadro-desempenho-dmn.md`, `resultado-execucao-dmn.md`, `navegacao-portal-dmn.webm`)
- **Demo Reutilizável de Carga (4 Motores @ 50 TPS cada — Sync + Async):** [demo-4-motores/README.md](./demo-4-motores/README.md) (`executar-demo-4-motores.ps1` + JMeter `demo-4-motores-50tps.jmx`)
- **Aplicações:** [apps/backend/](./apps/backend/README.md) e [apps/frontend/](./apps/frontend/README.md)
- **Changelog do Produto:** [CHANGELOG.md](./CHANGELOG.md)

---

## Como Executar Localmente (Quickstart)

1. **Subir infraestrutura compartilhada (MongoDB 8, Kafka 4.2.2 KRaft, Kafbat UI `:8085`, Mongo Express `:8086`):**
   ```powershell
   docker compose -f infra/local/docker-compose.yml up -d
   ```
2. **Subir o Control Plane Backend (`:8080`, perfil `local` com JDK 25):**
   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
   $env:Path = "$env:JAVA_HOME\bin;$env:Path"
   Set-Location Produtos\plataforma-decisao\apps\backend
   .\mvnw.cmd -pl decision-core install "-DskipTests"
   .\mvnw.cmd -pl control-plane spring-boot:run "-Dspring-boot.run.profiles=local"
   ```
3. **Subir o Portal Frontend Angular (`:4200` com proxy `/api` -> `:8080`):**
   ```powershell
   Set-Location Produtos\plataforma-decisao\apps\frontend
   npm.cmd start
   ```
4. **Subir instâncias isoladas do Execution Plane (`engine-runtime` — `:8081+`, opcional via processo ou Compose):**
   ```powershell
   # Opção A — Processo único local (PowerShell)
   $env:ENGINE_KEY = 'elegibilidade-credito'; $env:INSTANCE_ID = 'credito-local-1'; $env:SERVER_PORT = '8081'
   Set-Location Produtos\plataforma-decisao\apps\backend
   .\mvnw.cmd -pl engine-runtime spring-boot:run "-Dspring-boot.run.profiles=local"

   # Opção B — Multi-instância containerizada (2x elegibilidade-credito + 1x alerta-fraude)
   docker compose -f Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml up -d --build
   ```
5. **Validar saúde consolidada (na raiz do repositório):**
   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File .agents/skills/rodar-projeto-local/scripts/healthcheck-local.ps1 -Projeto plataforma-decisao
   ```

---

## Padrões Globais de Engenharia

Este projeto segue integralmente o Cofre Global e o fluxo SDLC assistido por IA:
- [MOC.md](../../vault/00-indice/MOC.md)
- [fluxo-sdlc-ia.md](../../vault/00-indice/fluxo-sdlc-ia.md)
- [Infraestrutura Local Compartilhada](../../infra/local/docker-compose.yml)
