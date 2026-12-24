# Testes `curl` — `credito-corporativo-dmn` (63 Regras / 6 Decisões DRD)

- **Runtime isolado (`kie-engine-runtime`):** `http://localhost:8094`
- **Control Plane:** `http://localhost:8080`
- **Portal Angular:** `http://localhost:4200/kie-engines/credito-corporativo-dmn`
- **Collection Postman v2.1:** [credito-corporativo-dmn-postman-collection.json](../../postman/credito-corporativo-dmn-postman-collection.json)

---

## 1. Bash / Linux / macOS / Git Bash

### `CORP-01` — AAA `APROVADO_AUTOMATICO` (taxa `1.15%`)
```bash
curl -sS -X POST "http://localhost:8094/api/v1/evaluate" \
  -H "Content-Type: application/json" \
  -d '{
    "input": {
      "faturamentoAnual": 150000000,
      "margemEbitdaPct": 24,
      "indiceEndividamento": 1.1,
      "tempoAtividadeAnos": 15,
      "relacionamentoMeses": 48,
      "garantiaTipo": "IMOVEL",
      "coberturaGarantiaPct": 140,
      "produtosAtivos": ["DOMICILIO_BANCARIO", "FOLHA_PAGAMENTO", "INVESTIMENTOS"],
      "setorEconomico": "TECNOLOGIA",
      "historicoInadimplencia12m": 0,
      "restricoesCadastrais": false,
      "valorSolicitado": 5000000,
      "prazoMeses": 36
    },
    "decisionNames": []
  }'
```

### `CORP-04` — BBB `APROVADO_CONDICIONAL` (taxa `1.99%`)
```bash
curl -sS -X POST "http://localhost:8094/api/v1/evaluate" \
  -H "Content-Type: application/json" \
  -d '{
    "input": {
      "faturamentoAnual": 12000000,
      "margemEbitdaPct": 14,
      "indiceEndividamento": 2.4,
      "tempoAtividadeAnos": 6,
      "relacionamentoMeses": 20,
      "garantiaTipo": "RECEBIVEIS",
      "coberturaGarantiaPct": 80,
      "produtosAtivos": ["DOMICILIO_BANCARIO"],
      "setorEconomico": "VAREJO",
      "historicoInadimplencia12m": 0,
      "restricoesCadastrais": false,
      "valorSolicitado": 600000,
      "prazoMeses": 24
    },
    "decisionNames": []
  }'
```

### `CORP-07` — Restrição Cadastral (`NEGADO_RESTRICAO_CADASTRAL`, taxa `0`)
```bash
curl -sS -X POST "http://localhost:8094/api/v1/evaluate" \
  -H "Content-Type: application/json" \
  -d '{
    "input": {
      "faturamentoAnual": 150000000,
      "margemEbitdaPct": 24,
      "indiceEndividamento": 1.1,
      "tempoAtividadeAnos": 15,
      "relacionamentoMeses": 48,
      "garantiaTipo": "IMOVEL",
      "coberturaGarantiaPct": 140,
      "produtosAtivos": ["DOMICILIO_BANCARIO", "FOLHA_PAGAMENTO", "INVESTIMENTOS"],
      "setorEconomico": "TECNOLOGIA",
      "historicoInadimplencia12m": 0,
      "restricoesCadastrais": true,
      "valorSolicitado": 5000000,
      "prazoMeses": 36
    },
    "decisionNames": []
  }'
```

### Saúde, Versão Ativa e Métricas Prometheus
```bash
curl -sS "http://localhost:8094/api/v1/runtime/info"
curl -sS "http://localhost:8094/actuator/prometheus" | grep "plataforma_decisao_kie"
```

---

## 2. Windows PowerShell (`curl.exe`)

```powershell
$body = '{"input":{"faturamentoAnual":150000000,"margemEbitdaPct":24,"indiceEndividamento":1.1,"tempoAtividadeAnos":15,"relacionamentoMeses":48,"garantiaTipo":"IMOVEL","coberturaGarantiaPct":140,"produtosAtivos":["DOMICILIO_BANCARIO","FOLHA_PAGAMENTO","INVESTIMENTOS"],"setorEconomico":"TECNOLOGIA","historicoInadimplencia12m":0,"restricoesCadastrais":false,"valorSolicitado":5000000,"prazoMeses":36},"decisionNames":[]}'
$body | curl.exe -sS -X POST "http://localhost:8094/api/v1/evaluate" -H "Content-Type: application/json" --data-binary "@-"
```
