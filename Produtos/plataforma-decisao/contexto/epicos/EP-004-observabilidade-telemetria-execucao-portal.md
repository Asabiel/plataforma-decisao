---
id: EP-004
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: media
atualizado_em: 2026-12-24
tags: [epico, observabilidade, telemetria, topologia, portal]
---

# EP-004 — Observabilidade e Telemetria de Execução no Portal Único

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Evoluir a topologia em tempo real entregue nas histórias `US-006` e `US-014` para ir além da conectividade (`ONLINE`/`OFFLINE`) e sincronia de versão (`DEFASADA`), trazendo telemetria operacional leve diretamente para dentro do Portal Único — permitindo acompanhar o volume de regras executadas no último minuto em motores nativos (`NATIVE`) e Apache KIE DMN (`APACHE_KIE_DMN`) sem exigir acesso externo ao Prometheus ou Grafana.
- **Hipótese de negócio:** Acreditamos que exibindo **métricas leves de execução em tempo quase real (iniciando pelo volume de avaliações no último minuto por instância e por motor)** para o Engenheiro de Plataforma / SRE (`PER-02`) e o Analista de Regras de Negócio (`PER-01`), reduziremos o tempo de confirmação visual de tráfego ativo após publicações, testes de carga ou incidentes operacionais.

---

## 2. Escopo Funcional de Alto Nível
- Contabilização leve e em memória de execuções em janela móvel nos runtimes isolados (`engine-runtime` e `kie-engine-runtime`).
- Transporte retrocompatível da telemetria no heartbeat periódico via Kafka (`plataforma-decisao.runtime.heartbeat.v1`).
- Agregação por instância, por motor e global no Control Plane (`GET /api/v1/topology` e endpoints de instâncias por motor).
- Exibição integrada no painel `/topology`, no painel exclusivo `/kie-engines/topology` e nas telas de detalhe de motores nativos e DMN.

### Fora de Escopo deste Épico
- Armazenamento de séries temporais históricas longas (horas, dias ou semanas — Prometheus/Grafana permanecem como fonte histórica oficial).
- Alertas externos automatizados (e-mail, Slack, PagerDuty) ou autoescalonamento Kubernetes.
- Rastreamento distribuído com captura de payloads de negócio (conformidade LGPD).

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :---: | :--- | :--- | :---: |
| 1 | [US-016](../../historias/concluidas/US-016-exibir-execucoes-ultimo-minuto-topologia-portal.md) | Exibir quantidade de execuções no último minuto por instância e por motor no Portal (`NATIVE` e `APACHE_KIE_DMN`) | `concluida` |

---

## 4. Dependências e Riscos de Negócio
- **Dependências diretas:** topologia consolidada e chave composta `(engineType, engineKey)` entregues em `US-006` e `US-014`, além da base de métricas dos runtimes `US-005` e `US-013`.
- **Risco de degradação no caminho crítico:** a contabilização em memória nos runtimes precisa ser `O(1)` e *lock-free* para jamais impactar a latência síncrona de `POST /api/v1/evaluate` (`RN-008`, `RN-015`).
- **Risco de dado congelado:** instâncias `OFFLINE` precisam exibir `0` execuções no último minuto para evitar leituras enganosas de tráfego antigo (`RN-010`, `RN-017`).
