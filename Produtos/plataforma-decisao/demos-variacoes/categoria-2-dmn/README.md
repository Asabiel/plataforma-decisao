# Demo Categoria 2 — Motores Apache KIE DMN (`VAR-02.1`..`VAR-02.5`)

Demonstração executável ao vivo que sobe simultaneamente **dois runtimes com a mesma chave** (`demo-cat2-coexistencia` em `NATIVE :8081` e `APACHE_KIE_DMN :8091`) e um **Scorecard DRD multi-nó** (`demo-cat2-scorecard-dmn` em `:8092`), valida **todos os 5 cenários da Categoria 2** contra `MongoDB 8`, `Kafka 4.2.2 KRaft` e `Portal Angular (:4200)`, e grava relatório, JSON, screenshots e vídeo de navegação.

## Como Executar

```powershell
# Modo interativo: executa, abre o Portal na área DMN para conferência e pergunta 'parar' ou 'manter'
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\demos-variacoes\categoria-2-dmn\executar-demo-categoria-2.ps1

# Manter no ar automaticamente após executar
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\demos-variacoes\categoria-2-dmn\executar-demo-categoria-2.ps1 -ManterNoAr

# Modo regressão automatizada (sem abrir navegador, encerra tudo e valida ALL_PORTS_FREE)
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\demos-variacoes\categoria-2-dmn\executar-demo-categoria-2.ps1 -Regressao
```

## Roteiro de Conferência no Portal e via API

| ID | O que é demonstrado | Onde conferir |
| :--- | :--- | :--- |
| `VAR-02.1` | Mesma `engineKey` (`demo-cat2-coexistencia`) ativa ao mesmo tempo em `NATIVE` (`:8081`) e `APACHE_KIE_DMN` (`:8091`), ambas `ONLINE` e `SYNCHRONIZED` | `http://127.0.0.1:4200/topology?motor=demo-cat2-coexistencia` |
| `VAR-02.2` | DRD multi-nó (`PontuacaoPerfil` + `BonusRelacionamento` `COLLECT SUM` + `DecisaoCreditoFinal` + data FEEL `+10d`) em execução completa vs `decisionNames=['PontuacaoPerfil']` | `http://127.0.0.1:4200/kie-engines/demo-cat2-scorecard-dmn/sandbox` |
| `VAR-02.3` | Bloqueios `400 DMN_PAYLOAD_TOO_LARGE` (`> 512 KB`), `400 DMN_SECURITY_VIOLATION` (XXE) e `422 INVALID_DMN_MODEL` (sem `<decision>`) preservando rascunho ativo | `http://127.0.0.1:4200/kie-engines/demo-cat2-scorecard-dmn/editor` |
| `VAR-02.4` | Diff estrutural/XML DMN (`vBase` vs `vNext`), *hot-reload* em `:8092` (`APROVADO_VIP` → `APROVADO`) e rollback imutável (`vN+1`, pré-compilação com `compilationTimeMs > 0` → `APROVADO_VIP`) | `http://127.0.0.1:4200/kie-engines/demo-cat2-scorecard-dmn/versions` |
| `VAR-02.5` | Editor Visual DMN *lazy-loaded* (`iframe` editável ↔ aba XML) vs gaveta *read-only* de versão publicada (`0` controles de edição) | `http://127.0.0.1:4200/kie-engines/demo-cat2-scorecard-dmn/editor` e `/versions` |
| Topologia DMN | Área exclusiva de topologia DMN listando `demo-cat2-coexistencia` e `demo-cat2-scorecard-dmn` | `http://127.0.0.1:4200/kie-engines/topology` |

## Evidências Geradas

Em `Produtos/plataforma-decisao/evidencias-demo/categoria-2-<timestamp>/`:
- `relatorio-demo-categoria-2.md` e `variacoes-categoria-2.json`
- `01-editor-visual-dmn.png`, `02-editor-xml-dmn.png`, `03-gaveta-readonly-dmn.png`, `04-topologia-dmn.png`, `05-coexistencia-topologia.png`
- `navegacao-demo-categoria-2.webm`
