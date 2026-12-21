# Evidências E2E — Apache KIE DMN (`US-015`)

Este diretório armazena as evidências geradas automaticamente por [executar-e2e-us015.ps1](../e2e-suite/executar-e2e-us015.ps1) em subpastas timestampadas (`yyyyMMdd-HHmmss/`, ignoradas pelo Git via `.gitignore`):

1. `quadro-desempenho-dmn.md` — tempo de carregamento *lazy* do editor visual DMN, Sandbox, publicação, pré-compilação/*hot-reload* Kafka (`compilationTimeMs` + convergência), estatísticas aquecidas (`min`/`avg`/`p50`/`p95`/`max` em `10` iterações/motor) e comparativo KIE DMN vs Nativo (`engine-runtime`).
2. `resultado-execucao-dmn.md` — resumo geral, versões convergidas nas réplicas `:8091`, `:8092` e `:8093`, validação dos nós DRD e tabela cenário a cenário.
3. `navegacao-portal-dmn.webm` — gravação completa da navegação Playwright pela área exclusiva `/kie-engines`, editor visual DMN, Sandbox, publicação/gaveta *read-only*, `/kie-engines/topology` e `/topology`.

## Como Gerar Localmente

```powershell
.\Produtos\plataforma-decisao\e2e-suite\executar-e2e-us015.ps1
```
