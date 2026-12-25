---
id: ADR-0006
tipo: adr
camada: 02-arquitetura
status: aceita
data: 2026-12-25
atualizado_em: 2026-12-25
decisores: [Equipe / IA]
tags: [adr, arquitetura, experimentacao, shadow-mode, champion-challenger, outbox, kafka, lgpd]
---

# ADR-0006 — Experimentos em Shadow Mode e Champion/Challenger Dual-Snapshot

## Contexto e Declaração do Problema
Com a governança estática e de regressão entregue na Onda 1 (`EP-006`), times de risco e negócio ainda precisavam validar políticas candidatas frente à distribuição real de tráfego produtivo sem expor 100% das decisões a erro imediato. Precisávamos suportar **Shadow Mode** (avaliação paralela silenciosa com risco zero) e **Champion/Challenger (`SPLIT`)** com roteamento determinístico nos dois tipos de runtime isolados (`engine-runtime` `NATIVE` e `kie-engine-runtime` `APACHE_KIE_DMN`), mantendo autonomia offline sem MongoDB (`RN-008`), pré-compilação DMN fora do caminho crítico (`RN-015`) e compatibilidade com o CAS monotônico de versões (`RN-006`, `RN-019`).

---

## Fatores de Decisão
- **Zero impacto na latência síncrona e disponibilidade (`RN-008`):** falhas ou lentidão na versão `Challenger` em `SHADOW` jamais podem afetar a resposta `Champion`.
- **Autonomia e isolamento (`RN-007`, `RN-015`):** runtimes permanecem sem MongoDB e só ativam um experimento quando ambas as versões (`Champion` e `Challenger`) estão carregadas e pré-compiladas em memória.
- **Determinismo e rastreabilidade (`RN-023`):** em `SPLIT`, a mesma `routingKey` deve sempre cair na mesma variante (`CHAMPION` ou `CHALLENGER`) com percentual entre `1%` e `99%`.
- **Compatibilidade com governança (`RN-006`, `RN-019`, `RN-022`):** no máximo `1` experimento ativo por motor; promoções devem gerar uma nova versão publicada sequencial (`vN+1`) em vez de mutar versões antigas; motores com `fourEyesRequired=true` exigem aprovação 4-olhos.

---

## Opções Consideradas
1. **Opção A — Gateway/proxy externo roteando para deployments separados por versão:** exige duplicar pods/deployments inteiros por experimento e não resolve `SHADOW` assíncrono em memória com mínimo overhead.
2. **Opção B — Slot dual-version em memória nos runtimes com política via Kafka (`experiments.policy.v1`) e Embedded Outbox:** mantém exatamente os mesmos containers, pré-carrega/pré-compila ambas as versões antes de trocar o slot atômico e promove a `Challenger` criando `vN+1` imutável.
3. **Opção C — Consulta síncrona ao `control-plane` por requisição para decidir variante:** violaria `RN-008` e degradaria latência p99.

---

## Decisão Tomada
**Opção escolhida:** **Opção B — Slot dual-version em memória nos runtimes**, porque preserva isolamento total sem MongoDB, mantém latência submilissegundo na avaliação síncrona e reutiliza exatamente o mesmo mecanismo de CAS monotônico e Outbox Lease distribuído (`ADR-0004`).

Principais decisões de implementação:
- **`decision-core` (`com.plataformadecisao.core.experiment`):** `ExperimentMode` (`SHADOW`, `SPLIT`), `DecisionVariant` (`CHAMPION`, `CHALLENGER`, `SHADOW`), `ExperimentStatus` (`ACTIVE`, `PROMOTED`, `STOPPED`), `ExperimentPolicy`, `DeterministicTrafficSplitter` (hash SHA-256 sem sinal `% 100`) e `ShadowComparisonDiff`.
- **`control-plane` (`com.plataformadecisao.controlplane.experiment`):**
  - Coleção `experiment_policies` com **índice parcial único** para `status == "ACTIVE"` por `(engineType, engineKey)` garantindo no máximo `1` experimento ativo.
  - `ExperimentPolicyOutboxRelay` com *claim lease* distribuído (`findAndModify`, `claimLease=30s`) publicando em `plataforma-decisao.experiments.policy.v1`.
  - Bloqueio `409 ACTIVE_EXPERIMENT_CONFLICT` em publicações e rollbacks diretos via `ActiveExperimentCheckPort` enquanto houver experimento ativo.
  - Promoção reaproveita snapshot imutável `vN+1` (mesmo `checksumSha256` da `Challenger`, `promotedFromExperimentId`) e publica política `STOPPED`.
  - Integração 4-olhos com `ChangeRequestType.ACTIVATE_EXPERIMENT` e `PROMOTE_EXPERIMENT` (`202 Accepted` quando `fourEyesRequired=true`).
  - Consumidor `ShadowComparisonKafkaListener` persistindo divergências em `shadow_comparisons` com índice TTL configurável (`30` dias por padrão).
- **`engine-runtime` & `kie-engine-runtime`:**
  - `ActiveExperimentSlot` / `ActiveKieExperimentSlot` mantidos em `AtomicReference` lock-free (`InMemoryExperimentSlotStore` / `InMemoryKieExperimentSlotStore`).
  - `ExperimentPolicyKafkaListener` / `KieExperimentPolicyKafkaListener` buscam sob demanda versões faltantes em `/versions/{v}` antes de ativar o slot.
  - `ShadowEvaluationDispatcherAdapter` / `KieShadowEvaluationDispatcherAdapter` usam pool limitado (`queueCapacity=2048`, `DiscardPolicy` sem bloquear o request path), publicando em `plataforma-decisao.experiments.shadow.v1`. Execuções `SHADOW` não incrementam `executionsLastMinute` (`RN-017`).

---

## Consequências

### Positivas
- Validação realista em produção com risco zero (`SHADOW`) e exposição gradual determinística (`SPLIT` `1..99%`).
- Zero dependência adicional de infraestrutura ou duplicação de pods por versão experimental.
- Simetria completa entre motores `NATIVE` e `APACHE_KIE_DMN`.
- Promoção `vN+1` mantém convergência garantida em todos os runtimes via CAS monotônico.

### Negativas / Trade-offs e Mitigações
- Uso adicional de memória para manter até 2 snapshots simultâneos por instância ativa — *Mitigação:* cache limitado apenas às versões necessárias ao experimento ativo; ao encerrar/promover, o slot é liberado.
- Saturação sob pico pode descartar avaliações `SHADOW` — *Mitigação:* comportamento intencional e não-bloqueante com fila limitada (`2048`) e telemetria de descarte (`RN-008`).

---

## Links e Referências
- Histórias relacionadas: `US-022`, `US-024`
- Regras relacionadas: `RN-006`, `RN-007`, `RN-008`, `RN-013`, `RN-015`, `RN-017`, `RN-019`, `RN-022`, `RN-023`
- ADRs relacionadas: [ADR-0001](./ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](./ADR-0002-modelo-regras-outbox-fanout-runtime.md), [ADR-0003](./ADR-0003-motor-apache-kie-dmn.md), [ADR-0004](./ADR-0004-prontidao-kubernetes-multi-no.md), [ADR-0005](./ADR-0005-autenticacao-oidc-rbac-maker-checker.md)
