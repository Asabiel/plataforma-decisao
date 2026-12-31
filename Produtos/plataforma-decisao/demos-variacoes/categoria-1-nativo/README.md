# Demo Categoria 1 — Motores Nativos de Tabelas de Decisão (`VAR-01.1`..`VAR-01.6`)

Demonstração executável ao vivo que prepara dois motores reais (`demo-cat1-credito-nativo` e `demo-cat1-sem-fallback`), valida **todos os 6 cenários da Categoria 1** contra `MongoDB 8`, `Kafka 4.2.2 KRaft`, `control-plane (:8080)`, `engine-runtime (:8081)` e `Portal Angular (:4200)`, e grava relatório, JSON, screenshots e vídeo de navegação.

## Como Executar

```powershell
# Modo interativo: executa, abre o Portal para conferência e pergunta 'parar' ou 'manter'
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\demos-variacoes\categoria-1-nativo\executar-demo-categoria-1.ps1

# Manter no ar automaticamente após executar
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\demos-variacoes\categoria-1-nativo\executar-demo-categoria-1.ps1 -ManterNoAr

# Modo regressão automatizada (sem abrir navegador, encerra tudo e valida ALL_PORTS_FREE)
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\demos-variacoes\categoria-1-nativo\executar-demo-categoria-1.ps1 -Regressao
```

## Roteiro de Conferência no Portal e via API

| ID | O que é demonstrado | Onde conferir |
| :--- | :--- | :--- |
| `VAR-01.1` | `STRING` (`IN`, `CONTAINS`), `NUMBER` (`5000.000 == 5000.00`, `0.300 == 0.30`), `BOOLEAN`, `LIST` e bloqueio `422 INVALID_OPERATOR_FOR_TYPE` | `http://127.0.0.1:4200/engines/demo-cat1-credito-nativo/sandbox` |
| `VAR-01.2` | `FIRST` (`r1-primeira-ordem`) vs `PRIORITY` (`r2-empate-prio80-ordem2` vencendo empate `80 == 80` por menor `order`) + `SKIPPED_DISABLED` (`r0-desabilitada`) | `http://127.0.0.1:4200/engines/demo-cat1-credito-nativo/rules` |
| `VAR-01.3` | Campo opcional ausente em `NOT_EQUALS` → `false`; sem fallback → `matched=false` + `defaultOutput` (`demo-cat1-sem-fallback`); com fallback → `r4-fallback` | `http://127.0.0.1:4200/engines/demo-cat1-sem-fallback/sandbox` |
| `VAR-01.4` | `PUT /engines/{key}`: alteração de campo em uso no `DRAFT` → `409 RN-011`; remoção de campo livre → `200 OK`; versão defasada → `409 OPTIMISTIC_LOCK_CONFLICT` | `http://127.0.0.1:4200/engines/demo-cat1-credito-nativo/edit` |
| `VAR-01.5` | `POST /publish` (`201`), *hot-reload* em `:8081`, replay `Idempotency-Key` (`200`), conflito (`409`) e imutabilidade `PUT`/`PATCH`/`DELETE` (`405`) | `http://127.0.0.1:4200/engines/demo-cat1-credito-nativo/versions` |
| `VAR-01.6` | `GET /versions/diff?from=vBase&to=DRAFT`, rollback redundante (`422 ROLLBACK_SAME_VERSION`) e rollback imutável (`vN+1`, mesmo SHA-256) | `http://127.0.0.1:4200/engines/demo-cat1-credito-nativo/versions` |
| Topologia | Instância `demo-cat1-nativo-1` `ONLINE` e `SYNCHRONIZED` na versão pós-rollback | `http://127.0.0.1:4200/topology?motor=demo-cat1-credito-nativo` |

## Evidências Geradas

Em `Produtos/plataforma-decisao/evidencias-demo/categoria-1-<timestamp>/`:
- `relatorio-demo-categoria-1.md` e `variacoes-categoria-1.json`
- `01-detalhe-motor.png`, `02-editor-regras.png`, `03-sandbox.png`, `04-versoes-rollback.png`, `05-topologia.png`
- `navegacao-demo-categoria-1.webm`
