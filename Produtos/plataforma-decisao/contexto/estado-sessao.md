---
tipo: estado-sessao
camada: contexto-projeto
status: ativo
atualizado_em: 2026-12-25
---

# Estado da Sessão — Plataforma Interna de Decisão

## 1. Situação Geral

- **Branch / HEAD:** `master` — **Onda 4 (`EP-009: US-028 a US-030`)** publicada em `origin/master` (`7e6942d`), seguida por auditoria/correções pós-Onda 4 e nova capacidade de revalidação ao vivo (`12/12 PASS`) ainda não commitadas no working tree.
- **Caminho físico do repositório:** `C:\Users\parai\Documents\Projetos\Desenvolvimento` (nunca usar caminho virtual OneDrive).
- **Épicos concluídos:** **`EP-001` a `EP-009`** (todos concluídos!).
- **Histórias concluídas:** **`US-001` a `US-030`** em `historias/concluidas/`.
- **Regras de negócio ativas:** **`RN-001` a `RN-031`** (`0` propostas pendentes).
- **ADRs aceitas:** **`ADR-0001` a `ADR-0012`**.
- **Repositórios satélites oficiais (revisão obrigatória em mudanças de runtime/gateway/Kafka/K8s):** [Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) (`NATIVE`, `9523897`) e [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm) (`APACHE_KIE_DMN`, `d4228ff`) — catálogo e matriz anti-drift em `docs/repositorios-exemplo-producao.md`.
- **Ambiente local:** parado e portas liberadas (`ALL_PORTS_FREE`: `4200, 8080, 8088, 27017, 9092, 8085, 8086`) após smoke live e `docker compose down` (sem `-v`).

---

## 2. Baseline de Qualidade Verificado (`EP-009` — Onda 4)

- **Pureza hexagonal:** `HEX_VIOLATIONS=0` (`0` imports proibidos nos 5 módulos).
- **Maven `verify` (todos os 5 módulos + Testcontainers `mongo:8` e `apache/kafka:4.2.2`):** **`511/511`** (`0` falhas, `0` erros, `0` skips)
  - `decision-core`: `108` unitários
  - `control-plane`: `264` unitários/`@WebMvcTest` + `24` ITs (incluindo `Onda4DecisionIntelligenceMultiTenantIT` e todos os ITs de Ondas 1–3 com índices compostos `idx_*_tenant_*`)
  - `engine-runtime`: `53` unitários/`@WebMvcTest` + `1` IT (`EngineRuntimeIT`)
  - `kie-engine-runtime`: `52` unitários/`@WebMvcTest` + `1` IT (`KieEngineRuntimeIT`)
  - `decision-gateway`: `7` unitários/`@WebMvcTest` + `1` IT (`DecisionGatewayIT`)
- **PITest (threshold `>= 80%`, sem exclusões):**
  - `decision-core`: **`80%`** (`1306/1623`, linha `95%`, força `81%`)
  - `control-plane`: **`81%`** (`1444/1781`, linha `97%`, força `83%`)
  - `engine-runtime`: **`80%`** (`192/241`, linha `99%`, força `80%`)
  - `kie-engine-runtime`: **`80%`** (`217/272`, linha `99%`, força `80%`)
  - `decision-gateway`: **`93%`** (`62/67`, linha `100%`, força `93%`)
- **Frontend Angular 22.3.0:**
  - Vitest: **`86/86` arquivos, `202/202` testes**
  - `ng build`: Initial total **`308.04 kB` (`83.86 kB` gzip)** (`< 500 kB`)
  - StrykerJS focado Onda 4 (`core/tenant`, `ml-models`, `promotions`, `tenants`, `gitops`, `ai-assistant`): **`80.69%`** (`163` mortos, `36` sobreviventes, `3` sem cobertura; cobertos **`81.91%`**)
  - Playwright E2E: **`19/19`** (incluindo `e2e/onda4-decision-intelligence-multitenancy.spec.ts`), `PORT_4200_FREE`
- **Smoke live sobre volume MongoDB real (pré-Onda 4 migrado):**
  - `control-plane` (`:8080`, perfil `local`): `/actuator/health` `200 UP`, `/api/v1/tenants` `200` (contendo `default`), `/api/v1/ml-models` `200 []`, `/api/v1/promotions/history` `200 []`, `/api/v1/engines` `200` (motores legados preservados, ex.: `analise-fraude-transacao`).
  - `decision-gateway` (`:8088`, perfil `local`): `/actuator/health` `200 UP`, `/api/v1/gateway/routes` `200 []`.

---

## 3. Próximos Passos Sugeridos

Todas as ondas planejadas (`EP-001` a `EP-009` / `US-001` a `US-030`) foram concluídas e verificadas localmente. Próximas ações opcionais:
1. Publicar commits locais no GitHub (`git push`) quando autorizado pelo usuário.
2. Evoluir adaptadores externos (S3/MinIO para GridFS, cliente HTTP GitHub/GitLab API para export automático GitOps, ONNX Runtime nativo opcional via SPI caso modelos profundos sejam exigidos).
3. Executar testes de carga/chaos em Kubernetes multi-nó (`infra/k8s/`).
