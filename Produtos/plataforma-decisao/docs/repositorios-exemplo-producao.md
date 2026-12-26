# Repositórios Satélites de Exemplo de Produção (Portal-First)

Na demo local, `app.async-evaluation.concurrency` controla apenas o listener de decisões de cada runtime. Sem valor explícito, usa `spring.kafka.listener.concurrency` ou 1 se essa propriedade também estiver ausente. O particionamento e os grupos de `plataforma-decisao.demo.*` ficam restritos ao [cenário local](../demo-4-motores/README.md). Os valores de implantação dos dois exemplos de produção permanecem inalterados.

A **Plataforma Interna de Decisão** mantém **dois repositórios satélites oficiais** que demonstram exatamente como configurar, conectar e subir pods de motores reais em produção (**Azure AKS** ou **AWS EKS**) via GitOps Pull-Based (ArgoCD / Flux v2 + Helm Chart central).

> **Modelo Portal-First:** o **Portal + MongoDB (PRD)** são a única fonte de verdade de contrato (`inputFields`/`outputFields`), regras/DMN, cenários de regressão (`US-020`), modelos ML (`US-028`), versões e aprovação 4-olhos. Os repositórios satélites guardam **apenas configuração de runtime, conexões, dimensionamento, segurança e guardrails de CI** (7 arquivos cada).

---

## Catálogo Oficial

| Repositório GitHub | Checkout Local Padrão | Tipo de Motor | Runtime | Service DNS (`decision-gateway`) |
| :--- | :--- | :--- | :--- | :--- |
| [Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) | `C:\Users\parai\Documents\Projetos\motor-exemplo` | `NATIVE` | `engine-runtime` | `<engineKey>-runtime:8081` |
| [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm) | `C:\Users\parai\Documents\Projetos\motor-exemplo-dm` | `APACHE_KIE_DMN` | `kie-engine-runtime` | `<engineKey>-kie-runtime:8081` |

Estrutura enxuta mantida em ambos os repositórios:
- `deploy/values-{dev,hml,prod}.yaml` — overrides de ambiente mapeados às propriedades reais dos runtimes (pontos dependentes de ambiente marcados com `[ALTERAR]`).
- `scripts/validate-values.mjs` — validação de consistência, tópicos Kafka, guardrails de produção (`RN-018`), bloqueio de segredos literais e aviso de placeholders (bloqueante com `STRICT_PROD_ENDPOINTS=true`).
- `.github/workflows/validar-config-motor.yml` — esteira de validação no PR e push em `main`.
- `README.md` e `.gitignore`.

---

## Matriz de Impacto e Revisão Obrigatória (Anti-Drift)

Sempre que houver alteração nos componentes abaixo em `Produtos/plataforma-decisao/`, **revise e sincronize ambos os repositórios satélites** (ou o correspondente ao tipo afetado):

| Alteração em `plataforma-decisao` | O que revisar / atualizar nos satélites |
| :--- | :--- |
| `apps/backend/engine-runtime/src/main/resources/application.yml` ou `@Value` | `motor-exemplo`: `deploy/values-*.yaml` e `scripts/validate-values.mjs` |
| `apps/backend/kie-engine-runtime/src/main/resources/application.yml` ou `@Value` | `motor-exemplo-dm`: `deploy/values-*.yaml` e `scripts/validate-values.mjs` |
| `apps/backend/decision-gateway/src/main/resources/application.yml` (convenção DNS/porta) | Ambos: comentários de Service DNS, `README.md` e saída de `validate-values.mjs` |
| Nomes/adição/remoção de tópicos Kafka ou `group-prefix` | Ambos: bloco `kafka.topics`, `kafka.consumerGroupPrefix` e `REQUIRED_TOPICS` no validador |
| Probes, graceful shutdown, segurança de container ou HA (`RN-018` / `infra/k8s/`) | Ambos: `deploy/values-prod.yaml`, guardrails de `validate-values.mjs` e `README.md` |
| Segredos obrigatórios, autenticação Kafka SASL/TLS ou `APP_AUDIT_MASKING_SALT` | Ambos: comentários de `envFromSecrets`, `FORBIDDEN_SECRET_PATTERNS` e tabela `[ALTERAR]` no `README.md` |
| Nova versão oficial das imagens `engine-runtime` / `kie-engine-runtime` | Ambos: `image.tag` em `deploy/values-hml.yaml` e `deploy/values-prod.yaml` |

---

## Validação Rápida Local

```powershell
# Motor Nativo
Set-Location 'C:\Users\parai\Documents\Projetos\motor-exemplo'
node scripts/validate-values.mjs

# Motor Apache KIE DMN
Set-Location 'C:\Users\parai\Documents\Projetos\motor-exemplo-dm'
node scripts/validate-values.mjs
```

> Ao abrir mudanças em um repositório satélite, confirme também que o workflow `.github/workflows/validar-config-motor.yml` concluiu com sucesso no GitHub Actions.
