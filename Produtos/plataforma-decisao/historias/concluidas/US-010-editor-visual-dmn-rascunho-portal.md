---
id: US-010
epico: EP-003
titulo: "Implementar editor visual DMN sob demanda no Portal e gerenciar rascunhos seguros (.dmn)"
status: concluida
prioridade: alta
regras_negocio: [RN-006, RN-013, RN-014]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-11-21
tags: [historia, apache-kie, dmn, editor-visual, seguranca, xxe, ep-003]
---

# US-010 — Implementar editor visual DMN sob demanda no Portal e gerenciar rascunhos seguros (.dmn)

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Após cadastrar um motor `APACHE_KIE_DMN` (`US-009`), o Analista de Regras (`PER-01`) precisa modelar visualmente o diagrama de decisões (**DRD**), **Decision Tables**, **Boxed Expressions** e expressões **FEEL** na área exclusiva DMN, além de poder importar e exportar arquivos `.dmn` padrão OMG.

Ao mesmo tempo, receber XML externo e embutir um editor DMN completo exige **duas proteções críticas desde a origem**: segurança no processamento XML no servidor (bloqueio a ataques **XXE** e limite máximo de tamanho `512 KB`) e carregamento estritamente **sob demanda (*lazy-loading*)** no navegador para não tornar o restante do Portal lento.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** modelar, importar, validar e salvar o rascunho (`DRAFT`) de um modelo `.dmn` diretamente em um editor visual dedicado dentro da área DMN do Portal
- **Para que** eu possa construir regras padrão DMN com autonomia e segurança, sem depender de ferramentas externas nem comprometer a performance das demais telas do Portal.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`: Separação entre rascunho editável (`DRAFT`) e snapshots publicados.
- `RN-013`: Edição restrita à área exclusiva de motores `APACHE_KIE_DMN`.
- `RN-014`: Limite máximo de **`512 KB`** por modelo `.dmn`, parser XML protegido contra **XXE** (DTDs e entidades externas bloqueadas) e validação semântica/estrutural DMN obrigatória ao salvar rascunho.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Gestão de rascunho DMN:** É possível consultar e salvar o XML `.dmn` em rascunho (`DRAFT`) do motor com controle otimista de versão e diagnóstico explícito caso ainda não exista rascunho inicial (permitindo iniciar um diagrama base padrão DMN com um clique).
- `CA-02` **Editor visual DMN isolado e *lazy-loaded*:** A rota de edição carrega o editor visual DMN completo em um container isolado apenas quando acessada pelo usuário, sem aumentar o bundle inicial das páginas nativas (`/engines`, `/topology`) e sem conflitos visuais com o tema do Portal.
- `CA-03` **Importação e exportação `.dmn`:** O analista pode importar um arquivo `.dmn` válido da máquina local para o editor e baixar/exportar o `.dmn` atual para intercâmbio com outras ferramentas compatíveis.
- `CA-04` **Proteção XXE e limite `512 KB` (`RN-014`):** Modelos acima de `512 KB`, XMLs contendo `<!DOCTYPE` ou declarações de entidades externas (`XXE`) e XMLs com erro de sintaxe ou modelo DMN inválido são rejeitados com erro claro (`400`/`422`), preservando o conteúdo em edição na tela sem perda do trabalho do analista.
- `CA-05` **Consistência de modelo:** O salvamento valida que o XML possui ao menos 1 decisão definida e extrai metadados resumidos (namespace, nome do modelo e lista de decisões/entradas) visíveis nos detalhes do motor DMN.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Persistência e consulta do rascunho `.dmn` por motor DMN com controle de concorrência otimista.
  - Sanitização/proteção anti-XXE, verificação de tamanho `<= 512 KB` e validação via compilador DMN antes de gravar.
  - Componente visual editor DMN carregado sob demanda com ações de iniciar modelo, importar `.dmn`, exportar `.dmn` e salvar rascunho.
- **Não inclui (fora de escopo desta fatia):**
  - Simulação de execução do modelo DMN (`US-011`).
  - Publicação imutável de versões `.dmn` e envio ao Kafka (`US-012`).
- **Diretriz de Mitigação:** encapsular o editor standalone DMN em componente/rota *lazy-loaded* dedicada e aplicar configuração segura de parser XML anti-XXE antes da compilação no backend.
- **Dependências:** `US-009` (`Cadastro e Área Exclusiva DMN`), [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Expansão do Bounded Context `com.plataformadecisao.controlplane.kiedmn` (`control-plane`):**
  - `domain/` (`model/KieDmnDraft.java`, `model/KieDmnModelSummary.java`, exceções de domínio, `port/in/{GetKieDmnDraftUseCase,SaveKieDmnDraftUseCase}`, `port/out/{KieDmnDraftRepositoryPort,DmnModelValidatorPort}`) e `application/service/KieDmnDraftManagementService.java` permanecem **100% Java 25 puro**, sem dependências de Spring, MongoDB, Jackson, KIE ou parsers XML (`javax.xml.*`/`org.xml.*`).
  - `adapter/out/kie/KieDmnModelValidatorAdapter.java`: realiza dupla defesa antes de entregar o XML ao motor Apache KIE — (1) rejeição explícita de declarações `<!DOCTYPE` / `<!ENTITY`, (2) parse DOM endurecido contra XXE (`disallow-doctype-decl=true`, `external-general-entities=false`, `external-parameter-entities=false`, `load-external-dtd=false`, `ACCESS_EXTERNAL_DTD=""`, `ACCESS_EXTERNAL_SCHEMA=""`, `XIncludeAware=false`, `ExpandEntityReferences=false`) e (3) compilação real via `DMNRuntimeBuilder` (`org.kie:kie-dmn-core:10.2.0`) exigindo modelo compilado sem erros e ao menos 1 `<decision>`.
  - `adapter/out/persistence/`: `KieDmnDraftDocument` na coleção `kie_drafts`, `SpringDataKieDmnDraftRepository`, `KieDmnDraftPersistenceMapper`, `MongoKieDmnDraftRepositoryAdapter`.
  - `adapter/in/web/`: `KieDmnDraftController` (`/api/v1/kie-engines/{engineKey}/draft`), DTOs `record`, `KieDmnDraftWebMapper`, e extensão de `GlobalExceptionHandler` com respostas RFC 9457 `ProblemDetail`.
- **Frontend Angular 22.3 (`features/kie-engines/`):**
  - Pacote oficial `@kie-tools/dmn-editor-standalone@10.2.0` carregado **estritamente sob demanda** via asset estático `/assets/dmn-editor/index.js` na rota *lazy-loaded* `/kie-engines/:engineKey/editor` via `DmnEditorLoaderService` + `DmnVisualEditorHostComponent`, mantendo o bundle inicial inalterado em `< 310 kB`.

### 2.2 Contratos REST (OpenAPI)
Rotas segregadas sob `/api/v1/kie-engines/{engineKey}/draft`:

1. **`GET /api/v1/kie-engines/{engineKey}/draft`** — `200 OK` (`KieDmnDraftResponse`)
   - Retorna o rascunho ativo:
     `{ "id", "engineKey", "dmnXml", "modelSummary": { "modelNamespace", "modelName", "decisionNames": [...], "inputDataNames": [...] }, "xmlSizeBytes", "basedOnVersion", "version", "updatedBy", "createdAt", "updatedAt" }`.
   - Erros: `404 KIE_ENGINE_NOT_FOUND` (motor inexistente) ou `404 KIE_DRAFT_NOT_FOUND` (motor cadastrado ainda sem rascunho salvo).
2. **`PUT /api/v1/kie-engines/{engineKey}/draft`** — `200 OK` (`KieDmnDraftResponse`)
   - Headers opcionais: `X-Actor-Id` (default `"portal-analyst"` se omitido).
   - Request JSON (`SaveKieDmnDraftRequest`):
     `{ "dmnXml": "<definitions ...>", "version": null }` (`version: null` na primeira gravação; `version >= 0` nas atualizações subsequentes para *optimistic locking*).
   - Erros `ProblemDetail` (`application/problem+json`):
     - `400 VALIDATION_ERROR`: `dmnXml` nulo/vazio ou `version < 0`.
     - `400 DMN_PAYLOAD_TOO_LARGE`: `dmnXml` excede `524.288` bytes (`512 KB`) em UTF-8 (`RN-014`).
     - `400 DMN_SECURITY_VIOLATION`: presença de `<!DOCTYPE`, `<!ENTITY` ou tentativa de XXE detectada no XML (`RN-014`).
     - `404 KIE_ENGINE_NOT_FOUND`: motor não encontrado.
     - `409 KIE_DRAFT_CONCURRENCY_CONFLICT`: `version` informada diverge da `@Version` atual em `kie_drafts` (ou tentativa de criar com `version != null` / sobrescrever rascunho existente com `version: null`).
     - `422 INVALID_DMN_MODEL`: XML malformado, modelo DMN sem decisões (`CA-05`) ou erros de compilação KIE/FEEL (expondo lista de diagnósticos estruturados em `errors`).

### 2.3 Mensageria Kafka (KRaft)
- Não aplicável nesta história (`US-012` publicará snapshots `.dmn` imutáveis no Kafka). O salvamento de `DRAFT` permanece isolado em `kie_drafts`.

### 2.4 Modelagem MongoDB
- **Coleção dedicada:** `kie_drafts` (segregada de `rule_drafts` nativa).
- **Documento (`KieDmnDraftDocument`):**
  - `id` (`@Id String`), `engineKey` (`String`, único via `idx_kie_drafts_engine_key_unique`)
  - `dmnXml` (`String`, até `524.288` bytes)
  - `modelSummary` (`ModelSummarySubdocument`: `modelNamespace`, `modelName`, `decisionNames`, `inputDataNames`)
  - `xmlSizeBytes` (`int`), `basedOnVersion` (`Integer`), `updatedBy` (`String`)
  - `version` (`@Version Long`), `createdAt` (`Instant`), `updatedAt` (`Instant`)
- **Índices obrigatórios (`auto-index-creation: true`):**
  - `idx_kie_drafts_engine_key_unique`: `{ engineKey: 1 }`, `unique = true`
  - `idx_kie_drafts_updated_at_desc`: `{ updatedAt: -1 }`

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** Adicionar rota lazy `:engineKey/editor` em `kie-engines.routes.ts` (`KieDmnEditorPageComponent`).
- **Detail Integration (`KieEngineDetailPageComponent`):** Exibir CTA **`Editor DMN (Rascunho)`** e resumo das decisões/entradas (`modelSummary`), versão e tamanho do rascunho caso já exista rascunho persistido (`CA-05`).
- **Camada Reativa & Lazy Isolation (`features/kie-engines/`):**
  - `models/kie-dmn-draft.model.ts`: modelos, helper `buildStarterDmnXml(...)` com `xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"`, cálculo de bytes UTF-8 (`TextEncoder`) e pré-checagem defensiva client-side.
  - `data/kie-dmn-draft-api.service.ts` e `data/kie-dmn-draft.store.ts` (Signals, tratamento `404 KIE_DRAFT_NOT_FOUND` -> estado vazio sem erro visual).
  - `data/dmn-editor-loader.service.ts` + `ui/dmn-visual-editor-host/dmn-visual-editor-host.component.*`: carregamento *lazy* do editor visual isolado em `iframe` com `DestroyRef`, filtragem de notificações `isDirty=false` (ex.: após `markAsSaved()`), timeout defensivo (`1500ms`) na leitura assíncrona do envelope e descarte sem vazamento de memória.
  - `pages/kie-dmn-editor/kie-dmn-editor.page.*`: alternância **Editor Visual DMN** <-> **Código XML (.dmn)** preservando a instância do editor montada (`[hidden]`), iniciar diagrama base DMN em 1 clique, importar `.dmn`, exportar `.dmn`, salvar com controle otimista e preservação total do XML em edição diante de erros `400`/`409`/`422`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança XML (`RN-014`):** Bloqueio prévio de `DOCTYPE`/`ENTITY` + features JAXP anti-XXE + limite máximo `524.288` bytes (`512 KB`) verificado antes do parsing XML/compilação KIE.
- **Performance de Carregamento (`CA-02`):** Editor DMN standalone servido/importado apenas ao abrir `/kie-engines/:engineKey/editor`, mantendo chunk inicial do Portal `< 310 kB`.
- **Observabilidade:** Logs estruturados ao salvar rascunhos DMN (registrando `engineKey`, `xmlSizeBytes`, quantidade de decisões e `version`, sem vazar XML inteiro em logs).

### 2.7 Decomposição em Tarefas Técnicas
1. **Domínio & Aplicação `KieDmnDraft`:** Criar modelos, exceções, portas e `KieDmnDraftManagementService` 100% Java 25 puro.
2. **Validador Anti-XXE + KIE Compiler (`KieDmnModelValidatorAdapter`):** Implementar defesa anti-XXE, limite `512 KB`, compilação `kie-dmn-core` e extração de `KieDmnModelSummary`.
3. **Persistência & REST (`kie_drafts` + `/draft`):** Implementar `KieDmnDraftDocument`, `MongoKieDmnDraftRepositoryAdapter`, `KieDmnDraftController`, `GlobalExceptionHandler` e testes unitários/`@WebMvcTest`/Testcontainers IT (`KieDmnDraftControlPlaneIT`) + PITest `>= 80%`.
4. **Frontend Editor DMN Lazy (`features/kie-engines/`):** Instalar `@kie-tools/dmn-editor-standalone@10.2.0`, construir `DmnEditorLoaderService`, `DmnVisualEditorHostComponent`, `KieDmnDraftStore`, `KieDmnEditorPageComponent`, integrar `KieEngineDetailPageComponent`, testes Vitest, StrykerJS `>= 75%` e Playwright E2E `e2e/kie-dmn-editor.spec.ts`.
5. **Documentação & DoD:** Promover `RN-014` -> `ativa`, atualizar contratos REST, `EP-003`, READMEs, `CHANGELOG.md`, `estado-sessao.md` e mover para `historias/concluidas/`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Editor visual DMN sob demanda e gestão segura de rascunhos (.dmn)

  Cenário: CT-01 — Consultar estado inicial vazio e iniciar diagrama base DMN
    Dado que o motor DMN "credito-dmn" existe sem rascunho salvo
    Quando acesso GET /api/v1/kie-engines/credito-dmn/draft ou abro /kie-engines/credito-dmn/editor
    Então a API retorna 404 KIE_DRAFT_NOT_FOUND e o Portal exibe estado vazio com botão "Iniciar modelo DMN base"
    Quando aciono "Iniciar modelo DMN base"
    Então o editor é inicializado com um XML DMN 1.5 válido contendo ao menos uma decisão padrão

  Cenário: CT-02 — Salvar rascunho DMN válido e extrair metadados do modelo
    Dado que possuo um modelo DMN válido com <= 512 KB e pelo menos uma decisão
    Quando envio PUT /api/v1/kie-engines/credito-dmn/draft com expectedVersion null
    Então a API compila o modelo via kie-dmn-core e responde 200 OK com version 0 e modelSummary preenchido
    E a página de detalhes do motor passa a exibir as decisões, entradas e versão do rascunho salvo

  Cenário: CT-03 — Bloquear payloads com ataques XXE ou DOCTYPE preservando o editor
    Dado que um payload XML contém <!DOCTYPE ...> ou <!ENTITY ...> visando expansão XXE
    Quando tento importar ou salvar via PUT /api/v1/kie-engines/credito-dmn/draft
    Então o backend rejeita antes da compilação com HTTP 400 e código DMN_SECURITY_VIOLATION
    E qualquer rascunho anteriormente salvo no banco permanece inalterado
    E o Portal exibe o alerta ProblemDetail mantendo o conteúdo em edição intacto

  Cenário: CT-04 — Bloquear payload DMN acima de 512 KB (RN-014)
    Dado que um arquivo ou XML .dmn ultrapassa 524.288 bytes em UTF-8
    Quando submeto PUT /api/v1/kie-engines/credito-dmn/draft
    Então a API rejeita imediatamente com HTTP 400 e código DMN_PAYLOAD_TOO_LARGE

  Cenário: CT-05 — Rejeitar XML malformado, modelo sem decisões ou erro semântico DMN/FEEL
    Dado que envio um XML sintaticamente inválido, ou um DMN válido sem elementos <decision>, ou com erro FEEL
    Quando envio PUT /api/v1/kie-engines/credito-dmn/draft
    Então a API retorna 422 Unprocessable Entity com código INVALID_DMN_MODEL e lista de diagnósticos em errors
    E no Portal o analista corrige o modelo sem perder suas alterações em tela

  Cenário: CT-06 — Controle de concorrência otimista na atualização de rascunho
    Dado que o rascunho de "credito-dmn" encontra-se na versão 0
    Quando atualizo enviando version 0 recebo 200 OK com version 1
    E quando reenvio atualização com version desatualizada 0 recebo 409 KIE_DRAFT_CONCURRENCY_CONFLICT

  Cenário: CT-07 — Importar e exportar arquivo .dmn no Portal
    Dado que estou no editor em /kie-engines/credito-dmn/editor
    Quando importo um arquivo .dmn válido do computador local
    Então o conteúdo XML é carregado no editor pronto para edição e salvamento
    E ao clicar em "Exportar .dmn" é disponibilizado o download do arquivo .dmn atual

  Cenário: CT-08 — Isolamento lazy-loading e zero impacto no bundle inicial do Portal
    Dado que construo o bundle de produção Angular
    Quando acesso rotas nativas (/engines, /topology) ou audito os chunks iniciais
    Então nenhum módulo do editor visual DMN integra o chunk inicial main
    E o editor standalone é carregado apenas sob demanda ao navegar para /kie-engines/:engineKey/editor
```

### 3.2 Matriz de Rastreabilidade
| Critério de Aceite | Regra de Negócio | Casos de Teste (`CT`) |
| :---: | :---: | :---: |
| `CA-01` Gestão de rascunho DMN (`DRAFT`) e optimistic lock | `RN-006`, `RN-013` | `CT-01`, `CT-02`, `CT-06` |
| `CA-02` Editor visual DMN isolado e *lazy-loaded* | `RN-013` | `CT-01`, `CT-08` |
| `CA-03` Importação e exportação `.dmn` | `RN-013` | `CT-07` |
| `CA-04` Proteção XXE, limite `512 KB` e preservação em erro | `RN-014` | `CT-03`, `CT-04`, `CT-05` |
| `CA-05` Extração de metadados e mínimo de 1 decisão | `RN-014` | `CT-02`, `CT-05` |

### 3.3 Alvos de Qualidade e Mutação
- **Backend Java 25 (`control-plane`):** cobertura de linha e **mutation score >= 80%** no PITest incluindo os novos componentes `domain.*` e `application.*` de rascunho DMN, além de pureza hexagonal (`0` imports proibidos).
- **Frontend Angular 22.3 (`features/kie-engines/`):** **mutation score >= 75%** no StrykerJS, `ChangeDetectionStrategy.OnPush` em 100% dos componentes, `0` diretivas legadas, e aprovação completa no Playwright E2E sem regressão nos `11` specs existentes.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Backend e editor DMN *lazy-loaded* implementados com proteção anti-XXE e limite `512 KB`
- [x] Testes unitários verdes, mutação (PITest/Stryker) nos alvos e testes de integração/E2E verdes
- [x] Documentação do projeto e contratos REST sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:**
  - Pureza hexagonal (`kiedmn/{domain,application}`): `0` imports proibidos (`org.springframework|org.kie|org.drools|tools.jackson|com.fasterxml.jackson|org.bson|jakarta.validation|javax.xml|org.xml`).
  - `.\mvnw.cmd verify`: **`281/281` testes passando** (`0` falhas, `0` skips) — `decision-core` (`47`), `control-plane` (`176` Surefire + `17` Testcontainers ITs com MongoDB 8, incluindo `KieDmnDraftControlPlaneIT`), `engine-runtime` (`40` + `1` `EngineRuntimeIT`).
  - `.\mvnw.cmd -pl control-plane test-compile org.pitest:pitest-maven:mutationCoverage`: Line Coverage `998/1007 (99%)`, Mutation Score **`389/446 (87%)`**, *test strength* `88%`.
  - Angular 22+ Audit (`features/kie-engines/`): `6/6` componentes `@Component` com `ChangeDetectionStrategy.OnPush` e `LEGACY_MATCHES=0`.
  - `npm.cmd test` (Vitest): **`49/49` arquivos / `122/122` testes passando** (`0` falhas).
  - `npm.cmd run build` (Angular produção): build aprovado, bundle inicial **`295.05 kB`** (`main` `290.99 kB` / `79.95 kB` transfer), chunk *lazy* `kie-dmn-editor-page` em **`20.35 kB`**, bundle standalone `@kie-tools/dmn-editor-standalone@10.2.0` servido sob demanda em `dist/plataforma-decisao-portal/browser/assets/dmn-editor/index.js`.
  - `npx.cmd stryker run` (7 arquivos da `US-010`): **`82.39%`** (*mutation score* total; `248` mortos, `51` sobreviventes, `2` sem cobertura). Reexecução pós-ajuste E2E nos 2 arquivos modificados (`dmn-visual-editor-host.component.ts` e `kie-dmn-editor.page.ts`): **`79.53%`** (`136` mortos, `33` sobreviventes, `2` sem cobertura — `dmn-visual-editor-host.component.ts` **`82.69%`**, `kie-dmn-editor.page.ts` **`78.15%`**).
  - `npx.cmd playwright test`: **`12/12` testes E2E passando** (`27.8s`, `0` falhas), incluindo `e2e/kie-dmn-editor.spec.ts` com inicialização e renderização real do iframe Apache KIE DMN (`Classificacao`), persistência `v0 -> v1`, bloqueio anti-XXE `DMN_SECURITY_VIOLATION`, erro semântico `422 INVALID_DMN_MODEL` preservando XML, importação e download `.dmn`.
- **Arquivos atualizados no Projeto / Cofre:**
  - [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-014` promovida para `ativa`)
  - [EP-003-motor-decisao-apache-kie-dmn.md](../../contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md) (`US-010` marcada como `concluida`)
  - [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md) (rotas `/api/v1/kie-engines/{engineKey}/draft` + códigos RFC 9457 `DMN_PAYLOAD_TOO_LARGE`, `DMN_SECURITY_VIOLATION`, `KIE_DRAFT_NOT_FOUND`, `KIE_DRAFT_CONCURRENCY_CONFLICT`, `INVALID_DMN_MODEL`)
  - [README.md](../../README.md), [apps/backend/README.md](../../apps/backend/README.md), [apps/frontend/README.md](../../apps/frontend/README.md), [CHANGELOG.md](../../CHANGELOG.md), [estado-sessao.md](../../contexto/estado-sessao.md)
