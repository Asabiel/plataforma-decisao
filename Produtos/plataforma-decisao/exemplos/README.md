---
tipo: guia-pratico
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-11-21
tags: [exemplos, sandbox, credito, precificacao, antifraude, massa-dados, us-007]
---

# Coleção de Exemplos de Motores e Simulação (`US-007`)

Esta coleção fornece **3 motores completos e realistas** prontos para cadastro, parametrização e simulação no **Control Plane** (`:8080`) e no **Portal Angular** (`:4200`), acompanhados de uma base sintética de **12 perfis fictícios** (`LGPD-compliant`, 100% artificiais) e **17 casos de simulação** com gabaritos verificáveis.

---

## Estrutura dos Arquivos

```text
exemplos/
├── README.md                                   # Este guia de uso e execução
├── clientes-ficticios.json                     # Catálogo sintético com 12 perfis (CLI-001 a CLI-012)
├── scripts/
│   └── validar-exemplos-local.ps1              # Carga idempotente e validação E2E dos 17 cenários em :8080
├── insomnia/
│   └── plataforma-decisao-insomnia-collection.json # Collection Insomnia v4 com casos prontos por motor e Sandbox
├── elegibilidade-credito-pf/
│   ├── engine.json                             # Contrato CreateEngineRequest
│   ├── draft.json                              # Tabela de Decisão PRIORITY + fallback
│   └── simulacoes.json                         # 6 cenários positivos + 1 negativo (422)
├── precificacao-desconto-comercial/
│   ├── engine.json                             # Contrato CreateEngineRequest
│   ├── draft.json                              # Tabela FIRST sem fallback com defaultOutput (RN-009)
│   └── simulacoes.json                         # 4 cenários positivos + 1 negativo (422)
└── analise-fraude-transacao/
    ├── engine.json                             # Contrato CreateEngineRequest
    ├── draft.json                              # Tabela PRIORITY + LIST CONTAINS + fallback
    └── simulacoes.json                         # 4 cenários positivos + 1 negativo (422)
```

---

## Visão Geral dos 3 Motores

| `engineKey` | Domínio | *Hit Policy* | Comportamento Sem Match | Regras & Conceitos Exercitados | Cenários |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `elegibilidade-credito-pf` | Crédito Pessoa Física | `PRIORITY` | Fallback explícito (`credito-fallback-analise-manual`) | `RN-004` (`NOT_EQUALS` em `codigoCampanhaParceiro` ausente, `enabled=false`, fallback), `RN-005` (desempate por `order` em `priority=80`), `RN-012` (`0.300 <= 0.30`, `CONTAINS` em `LIST`, `IN`) | `6` positivos + `1` negativo (`422`) |
| `precificacao-desconto-comercial` | Precificação Comercial | `FIRST` | Sem fallback; retorna `defaultOutput` (`RN-009`) | `RN-004` (opcional `cupomPromocional` ausente vs presente, `enabled=false`), `RN-005` (`SKIPPED_AFTER_FIRST`), `RN-009` (`matched=false`), `RN-012` (`500.000 >= 500.0`, `IN` numérico/string, `CONTAINS`) | `4` positivos + `1` negativo (`422`) |
| `analise-fraude-transacao` | Análise Antifraude | `PRIORITY` | Fallback explícito (`fraude-fallback-aprovar`) | `RN-004` (`codigoDesafioAnterior` ausente em `NOT_EQUALS`, `enabled=false`, fallback), `RN-005` (desempate por `order` em `priority=70`), `RN-012` (`2450.000 >= 2450.0`, `alertasAtivos CONTAINS "IP_TOR"`, `IN`) | `4` positivos + `1` negativo (`422`) |

> **Conformidade LGPD (`CA-02`):** todos os nomes, identificadores (`CLI-001`..`CLI-012`), documentos (`FICT-*`) e endereços `@exemplo.local` em [clientes-ficticios.json](clientes-ficticios.json) são estritamente fictícios.

---

## Como Executar e Explorar no Ambiente Local

### Pré-requisitos
1. Infraestrutura Docker local ativa (`MongoDB 8` em `:27017` e `Kafka 4.2.2` em `:9092`):
   ```powershell
   docker compose -f infra/local/docker-compose.yml up -d
   ```
2. Control Plane rodando em `http://localhost:8080` (perfil `local`):
   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
   $env:Path = "$env:JAVA_HOME\bin;$env:Path"
   .\mvnw.cmd -f Produtos\plataforma-decisao\apps\backend\pom.xml -pl control-plane spring-boot:run "-Dspring-boot.run.profiles=local"
   ```

### Opção 1 — Carga e Validação Automatizada em `:8080`
Execute o script idempotente abaixo a partir da raiz do repositório:

```powershell
.\Produtos\plataforma-decisao\exemplos\scripts\validar-exemplos-local.ps1
```

O script realiza automaticamente:
1. Verifica `GET /actuator/health`.
2. Para cada um dos 3 motores, cria (`POST /api/v1/engines`) ou sincroniza (`PUT /api/v1/engines/{engineKey}`) o contrato definido em `engine.json`.
3. Carrega `GET /draft` para obter a `version` otimista (ou `null` quando inexistente) e grava a Tabela de Decisão de `draft.json` via `PUT /draft`.
4. Executa todos os `17` cenários de `simulacoes.json` em `POST /simulate` e valida status HTTP (`200` ou `422 INVALID_EVALUATION_INPUT`), `matched`, `fallbackApplied`, `appliedRuleId`, valores exatos de `output` (incluindo escala decimal) e rastro `evaluatedRules` (`SKIPPED_DISABLED`, `NOT_MATCHED`, `SKIPPED_AFTER_FIRST`).

### Opção 2 — Uso Interativo no Portal Angular (`:4200`)
Após rodar `validar-exemplos-local.ps1` (ou copiando manualmente os arquivos `engine.json`, `draft.json` e os objetos `request.input` de `simulacoes.json`):
1. Suba o frontend (`npm.cmd start` em `Produtos/plataforma-decisao/apps/frontend`) e acesse `http://localhost:4200`.
2. Abra qualquer um dos 3 motores na lista **Motores**, navegue para **Regras (`DRAFT`)** para visualizar/editar condições e **Sandbox** para preencher os formulários ou colar os payloads no **Editor JSON**.
3. Opcionalmente, clique em **Versões / Publicar** para publicar snapshots imutáveis (`US-004`) e observá-los em instâncias `engine-runtime` (`US-005`/`US-006`).

---

## Coleção Apache KIE DMN (`US-015` — `exemplos/dmn/`)

Além dos 3 motores nativos acima, o diretório `exemplos/dmn/` disponibiliza **2 exemplos DMN 1.5 completos** com dados 100% sintéticos (`<= 512 KB`, sem `<!DOCTYPE>`/`<!ENTITY>`, `RN-014`):

| `engineKey` | Modelo DMN | Estrutura DRD / FEEL | Cenários |
| :--- | :--- | :--- | :--- |
| `credito-scorecard-dmn` | `CreditoScorecardDRD` | 3 decisões encadeadas: `PontuacaoPerfil` (`COLLECT SUM` + faixas `[25..59]`, `>= 60`), `BonusRelacionamento` (`list contains` + `COLLECT SUM`) e `DecisaoCreditoFinal` (`requiredDecision`) | `5` positivos + `1` diagnóstico FEEL (`hasErrors: true`) + `1` negativo (`400`) |
| `elegibilidade-seguro-dmn` | `ElegibilidadeSeguroDRD` | 2 decisões encadeadas: `PerfilRiscoSeguro` -> `ElegibilidadeCobertura` (`hitPolicy="FIRST"` + FEEL) | `4` positivos + `1` negativo (`400`) |

- **Script REST idempotente:** `.\Produtos\plataforma-decisao\exemplos\scripts\validar-exemplos-dmn-local.ps1`
- **Collection Insomnia v4 DMN:** [plataforma-decisao-dmn-insomnia-collection.json](./insomnia/plataforma-decisao-dmn-insomnia-collection.json) (Control Plane `/api/v1/kie-engines/*` + runtimes `:8091`, `:8092`, `:8093`)
- **Suíte E2E Integrada com Evidências:** `.\Produtos\plataforma-decisao\e2e-suite\executar-e2e-us015.ps1` (gera `quadro-desempenho-dmn.md`, `resultado-execucao-dmn.md` e `navegacao-portal-dmn.webm` em `evidencias-e2e-dmn/<timestamp>/`)
