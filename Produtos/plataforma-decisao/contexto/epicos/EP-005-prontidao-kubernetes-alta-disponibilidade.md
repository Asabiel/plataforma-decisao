---
id: EP-005
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: alta
atualizado_em: 2026-12-24
tags: [epico, kubernetes, multi-no, alta-disponibilidade, hpa, observabilidade]
---

# EP-005 — Prontidão Kubernetes Multi-Nó e Alta Disponibilidade

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Os runtimes isolados (`engine-runtime` e `kie-engine-runtime`) já nascem *stateless*, sem MongoDB e em containers não-root, porém ainda apresentam lacunas operacionais para execução confiável em cluster Kubernetes com múltiplos nós (probes de *readiness* prematuras, ausência de *graceful shutdown*/`preStop`, vazamento de *consumer groups* efêmeros no Kafka, ausência de *lease* distribuído nos Outbox Relays do `control-plane`, falsos alertas `OFFLINE` após *scale-down*/*rolling update* e ausência de manifestos K8s).
- **Hipótese de negócio:** Acreditamos que tornando os **motores e o Control Plane prontos para Kubernetes multi-nó (`zero-downtime rolling updates`, HPA, distribuição multi-AZ e encerramento limpo)** para o Engenheiro de Plataforma / SRE (`PER-02`) e os Sistemas Consumidores (`PER-03`), alcançaremos alta disponibilidade real sem perda de requisições em voo nem falsos incidentes operacionais no Portal.

---

## 2. Escopo Funcional de Alto Nível
- Probes Kubernetes semanticamente corretas (`startupProbe`, `readinessProbe`, `livenessProbe`) com opção de exigir snapshot compilado antes de receber tráfego.
- *Graceful shutdown* (`SIGTERM` + `preStop`) drenando chamadas síncronas em voo e emitindo evento de desligamento controlado (`SHUTDOWN`).
- Identidade de Pod/Nó via Downward API (`POD_NAME`, `POD_IP`, `NODE_NAME`, `POD_NAMESPACE`) refletida na topologia.
- Prevenção de vazamento de *consumer groups* efêmeros no Kafka e ordenação determinística entre assinatura Kafka e bootstrap HTTP.
- Alta disponibilidade do `control-plane` multi-réplica com *claim* atômico nos Outbox Relays e exposição de `/actuator/prometheus`.
- Endurecimento de imagens container (incluindo `control-plane/Dockerfile`) e manifestos Kustomize (`base` + `overlays/{dev,prod}`) com `HPA`, `PodDisruptionBudget`, `topologySpreadConstraints`/`podAntiAffinity`, `securityContext` restritivo e `ServiceMonitor`.

### Fora de Escopo deste Épico
- Provisionamento de infraestrutura de nuvem / clusters gerenciados (EKS, GKE, AKS via Terraform/Pulumi).
- Adoção de Service Mesh (Istio/Linkerd) ou pipeline GitOps (ArgoCD/Flux).
- Escalabilidade de brokers gerenciados de MongoDB Atlas / Confluent Cloud / Strimzi (assumem-se endpoints externos acessíveis pelo cluster).

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :---: | :--- | :--- | :---: |
| 1 | [US-017](../../historias/concluidas/US-017-prontidao-kubernetes-multi-no-motores.md) | Preparar motores (nativo e Apache KIE) e Control Plane para operação em cluster Kubernetes multi-nó | `concluida` |

---

## 4. Dependências e Riscos de Negócio
- **Dependências diretas:** `US-005`, `US-006`, `US-013` e `US-014` (compatível com a telemetria prevista na `US-016`).
- **Risco de indisponibilidade em deploy:** sem *readiness* vinculada à carga do snapshot e *graceful shutdown*, um *rolling update* pode rotear tráfego para pods `503 ENGINE_NOT_READY` ou cortar requisições em voo.
- **Risco de sobrecarga de metadados no Kafka:** centenas de ciclos de HPA/deploy com `groupId` único por pod podem acumular *consumer groups* órfãos no cluster Kafka se não houver limpeza/estratégia adequada.
