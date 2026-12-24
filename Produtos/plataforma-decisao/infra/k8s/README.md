# Manifestos Kubernetes Multi-Nó (`US-017`, `RN-018`)

Estrutura Kustomize para implantação multi-nó e alta disponibilidade da **Plataforma Interna de Decisão**.

## Estrutura

- `base/control-plane/`: `Deployment` (`replicas: 2`), `Service`, `ConfigMap`, `PodDisruptionBudget`, `HPA`, `ServiceMonitor`.
- `base/engine-runtime/`: template de motor nativo parametrizado por `ENGINE_KEY`, `Deployment` (`replicas: 2`), `Service`, `ConfigMap`, `PodDisruptionBudget`, `HPA`, `ServiceMonitor`.
- `base/kie-engine-runtime/`: template de motor Apache KIE DMN parametrizado por `ENGINE_KEY`, `Deployment` (`replicas: 2`), `Service`, `ConfigMap`, `PodDisruptionBudget`, `HPA`, `ServiceMonitor`.
- `base/frontend/`: Portal Angular servido em modo não-root (`readOnlyRootFilesystem: true`).
- `overlays/dev/`: 1 réplica por serviço e `APP_READINESS_REQUIRE_SNAPSHOT=false`.
- `overlays/prod/`: réplicas HA (`control-plane: 2`, runtimes: `3`, `frontend: 2`) e `whenUnsatisfiable: DoNotSchedule` em `kubernetes.io/hostname`.

## Segredos

Não versione credenciais nos manifestos. Crie a secret `control-plane-secrets` no namespace alvo antes do deploy:

```bash
kubectl -n plataforma-decisao-prod create secret generic control-plane-secrets \
  --from-literal=mongodb-uri="mongodb+srv://<usuario>:<senha>@<cluster>/plataforma_decisao_db"
```

## Renderização e Aplicação

```bash
# Renderizar overlay de dev
kubectl kustomize Produtos/plataforma-decisao/infra/k8s/overlays/dev

# Renderizar overlay de prod
kubectl kustomize Produtos/plataforma-decisao/infra/k8s/overlays/prod

# Aplicar no cluster
kubectl apply -k Produtos/plataforma-decisao/infra/k8s/overlays/prod
```

## Garantias de Produção (`RN-018`)

- **Probes independentes:** `startupProbe` e `livenessProbe` usam `/actuator/health/liveness` (`livenessState`), enquanto `readinessProbe` usa `/actuator/health/readiness` (`readinessState,snapshotReadiness`).
- **Graceful shutdown:** `preStop` (`sleep 10`) + Spring graceful shutdown (`30s`) + `terminationGracePeriodSeconds: 45`.
- **Rolling Update zero-downtime:** `maxUnavailable: 0`, `maxSurge: 1` e `PodDisruptionBudget` (`minAvailable: 1`).
- **Distribuição multi-nó/AZ:** `topologySpreadConstraints` por `kubernetes.io/hostname` e `topology.kubernetes.io/zone` + `podAntiAffinity`.
- **Segurança em container:** `runAsNonRoot: true`, `allowPrivilegeEscalation: false`, `readOnlyRootFilesystem: true`, `capabilities.drop: ["ALL"]`, `seccompProfile: RuntimeDefault` e `emptyDir` apenas em `/tmp`.
- **Observabilidade:** `ServiceMonitor` coletando `/actuator/prometheus` nos 3 serviços backend.
