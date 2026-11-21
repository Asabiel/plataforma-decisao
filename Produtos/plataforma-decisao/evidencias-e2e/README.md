# Evidências de Execução E2E Integrada (`US-008`)

Este diretório armazena os pacotes de evidências gerados automaticamente pela suíte E2E da **`US-008`** utilizando os 3 motores e 17 cenários da **`US-007`**.

Cada execução cria uma subpasta por carimbo de data/hora (`<YYYYMMDD-HHmmss>/`, ignorada pelo `.gitignore` raiz para não versionar arquivos `.webm` binários) contendo:

1. **`quadro-desempenho.md`** (+ `.json`) — quadro de latências em milissegundos das etapas de Portal/UI, Sandbox, publicação + convergência *hot-reload* e estatísticas (`min`, `avg`, `p50`, `p95`, `max`) de avaliação síncrona pura nos 3 runtimes isolados.
2. **`resultado-execucao.md`** (+ `.json`) — resultado consolidado (aprovados/reprovados, versões publicadas, precisão por cenário nos 17 casos tanto no Sandbox quanto no Runtime, e status de topologia `ONLINE`/`SYNCHRONIZED`).
3. **`navegacao-portal.webm`** — vídeo contínuo da navegação pelo Portal Angular (`:4200`): `/engines`, detalhes do motor, `/rules`, `/sandbox`, `/versions` (publicação) e `/topology`.

Para gerar um novo pacote completo contra o ambiente local:

```powershell
.\Produtos\plataforma-decisao\e2e-suite\executar-e2e-us007.ps1
```
