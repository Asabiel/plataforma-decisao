---
name: revalidar-plataforma-decisao
description: >-
  Executa a revalidação completa e determinística da Plataforma Interna de Decisão
  (EP-001 a EP-009 / US-001 a US-030 / RN-001 a RN-031) contra todos os serviços reais
  (Control Plane, Engine Runtime, KIE Engine Runtime, Decision Gateway, Portal Angular,
  MongoDB 8 e Apache Kafka 4.2.2) e gera relatório estruturado em Markdown. Use sempre
  após mudanças, correções, upgrades ou antes de releases.
---

# Revalidar Plataforma de Decisão (Full-System Live)

Esta habilidade padroniza a revalidação ponta a ponta de todos os recursos da `plataforma-decisao`.

---

## Como Executar

### 1. Revalidação Full-System Live (rápida — usa JARs já empacotados)
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\e2e-suite\executar-revalidacao-completa.ps1
```

### 2. Revalidação Total + Regressão Completa (`mvnw verify` + Vitest + `ng build` + Playwright mock)
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\e2e-suite\executar-revalidacao-completa.ps1 -IncluirRegressaoCompleta
```

---

## Matriz das 12 Fases Exercitadas

| Fase | Capacidades | Histórias / Regras |
| :---: | :--- | :--- |
| 1 | Multi-tenancy lógico (`default`, `reval-a`, `reval-b`) | `US-030` / `RN-031` |
| 2 | Motor Nativo CRUD, tabela `DRAFT`, análise estática, Sandbox, `v1`/`v2`, imutabilidade `405` | `US-001..US-004`, `US-019` |
| 3 | Motor KIE DMN CRUD, anti-XXE, análise estática, Sandbox, `v1`/`v2` | `US-009..US-012`, `US-019` |
| 4 | Diff estrutural Nativo/DMN, suíte de regressão multi-tenant e rollback imutável | `US-018`, `US-020` |
| 5 | Governança 4-olhos (CR `202`, autoaprovação `403`, aprovação `200`) | `US-021` / `RN-022` |
| 6 | Hot-reload real em `:8081` e `:8091`, gateway `:8088`, telemetria/min e topologia `ONLINE` | `US-005`, `US-006`, `US-013`, `US-014`, `US-016`, `US-025` |
| 7 | Experimento `SPLIT`, backtesting CSV assíncrono, auditoria LGPD e analytics/dead-rules | `US-022..US-024`, `US-026` |
| 8 | Conectores gerenciados e bloqueio anti-SSRF (`169.254.169.254 -> 422`) | `US-027` / `RN-028` |
| 9 | Model Registry ML (PMML/ONNX GridFS, XXE `422`, SHA-256, `PMML` em `NATIVE` `422`, Sandbox `appliedModels[]`, `409 IN_USE`) | `US-028` / `RN-029` |
| 10 | Contrafactual determinístico `read-only` (`500 -> 700`) e guardrails IA (`503`) | `US-029` / `RN-030` |
| 11 | Pacotes de promoção assinados (`422` adulterado, `201 AS_DRAFT`) e GitOps webhook HMAC (`401`/`202`/`DUPLICATE_IGNORED`) | `US-030` / `RN-031` |
| 12 | Navegação Chromium real por 15 rotas do Portal `:4200` com `0` erros `5xx` | UI `EP-001..EP-009` |

---

## Critérios de Aprovação
- **`12/12` fases `PASS`** no relatório `Produtos/plataforma-decisao/evidencias-revalidacao/<timestamp>/relatorio-revalidacao.md`.
- **`ALL_PORTS_FREE`** (`4200, 8080, 8081, 8088, 8091, 27017, 9092, 8085, 8086`) ao encerrar.
- `docker compose down` executado **sem `-v`** para preservar dados locais.

---

## Validação dos Repositórios Satélites de Produção

Quando os checkouts irmãos estiverem presentes, valide também a paridade de `deploy/values-{dev,hml,prod}.yaml` com `engine-runtime/application.yml` e `kie-engine-runtime/application.yml` (ver `Produtos/plataforma-decisao/docs/repositorios-exemplo-producao.md`):

```powershell
node C:\Users\parai\Documents\Projetos\motor-exemplo\scripts\validate-values.mjs
node C:\Users\parai\Documents\Projetos\motor-exemplo-dm\scripts\validate-values.mjs
```
*(execute cada comando com o diretório de trabalho na raiz do respectivo repositório).*
