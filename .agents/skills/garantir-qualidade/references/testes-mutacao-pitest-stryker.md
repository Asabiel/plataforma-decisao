# Testes de Mutação (PITest para Java 25 & StrykerJS para Angular/Vitest)

Testes de mutação injetam pequenas alterações sintáticas (mutantes — ex.: `>` vira `>=`, `+` vira `-`, remoção de chamada `void`, inversão de condicional) no código de produção e verificam se a suíte unitária falha (**KILLED**) ou passa (**SURVIVED**).

---

## 1. Backend Java 25: Configuração PITest (`pom.xml`)

Utilize `pitest-maven` **1.30.0+** com `pitest-junit5-plugin` **1.2.3+** (compatíveis com bytecode Java 25 e JUnit 6):

```xml
<plugin>
    <groupId>org.pitest</groupId>
    <artifactId>pitest-maven</artifactId>
    <version>1.30.0</version>
    <dependencies>
        <dependency>
            <groupId>org.pitest</groupId>
            <artifactId>pitest-junit5-plugin</artifactId>
            <version>1.2.3</version>
        </dependency>
    </dependencies>
    <configuration>
        <targetClasses>
            <param>com.suaorg.suaapp.*.domain.*</param>
            <param>com.suaorg.suaapp.*.application.*</param>
        </targetClasses>
        <targetTests>
            <param>com.suaorg.suaapp.*Test</param>
        </targetTests>
        <excludedClasses>
            <param>*Config</param>
            <param>*Application</param>
        </excludedClasses>
        <mutators>
            <mutator>DEFAULTS</mutator>
        </mutators>
        <threads>4</threads>
        <outputFormats>
            <outputFormat>HTML</outputFormat>
            <outputFormat>XML</outputFormat>
        </outputFormats>
        <timestampedReports>false</timestampedReports>
        <mutationThreshold>80</mutationThreshold>
        <coverageThreshold>80</coverageThreshold>
    </configuration>
</plugin>
```

**Comando de execução (em `Produtos/<slug>/apps/backend/`):**
```powershell
./mvnw test-compile org.pitest:pitest-maven:mutationCoverage
```
Relatório HTML: `Produtos/<slug>/apps/backend/target/pit-reports/index.html`.

---

## 2. Frontend Angular 22+ (Vitest): Configuração StrykerJS

**Instalação de dependências dev (em `Produtos/<slug>/apps/frontend/`):**
```powershell
npm install --save-dev @stryker-mutator/core @stryker-mutator/vitest-runner @stryker-mutator/typescript-checker
```

**Arquivo `Produtos/<slug>/apps/frontend/stryker.config.json`:**
```json
{
  "$schema": "./node_modules/@stryker-mutator/core/schema/stryker-schema.json",
  "packageManager": "npm",
  "testRunner": "vitest",
  "coverageAnalysis": "perTest",
  "checkers": ["typescript"],
  "tsconfigFile": "tsconfig.spec.json",
  "mutate": [
    "src/app/**/*.ts",
    "!src/app/**/*.spec.ts",
    "!src/app/**/*.routes.ts",
    "!src/app/app.config.ts"
  ],
  "vitest": {
    "related": true
  },
  "reporters": ["progress", "clear-text", "html"],
  "thresholds": {
    "high": 85,
    "low": 75,
    "break": 75
  },
  "concurrency": 4
}
```
*(Se o projeto utilizar arquivo customizado do Vite/Vitest como `vitest.config.ts`, configure `"vitest": { "configFile": "vitest.config.ts", "related": true }`.)*

**Script no `package.json`:**
```json
"test:mutation": "stryker run"
```

---

## 3. Protocolo de Análise de Mutantes Sobreviventes

1. **Inspecione o relatório HTML/XML:** filtre por `SURVIVED` e `NO_COVERAGE`.
2. **Classifique a causa:**
   - **Falta cenário de borda:** ex.: mutante trocou `>=` por `>` e nenhum teste usou o valor exato da fronteira -> **adicione teste de fronteira**.
   - **Asserção incompleta:** ex.: mutante alterou campo de retorno ou removeu chamada a porta de saída e o teste só checou status `!= null` -> **reforce a asserção**.
   - **Código morto / redundante:** se a linha mutada nunca muda comportamento observável, remova a complexidade desnecessária do código de produção.
   - **Mutante equivalente real:** documente brevemente (não altere thresholds para baixo!).
3. **Regra de integridade:** **NUNCA** exclua classes de `domain`, `application`, `stores` ou `services` de negócio dos alvos de mutação para elevar artificialmente o score.
