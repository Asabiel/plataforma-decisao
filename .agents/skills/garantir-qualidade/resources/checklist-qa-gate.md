# Checklist do Quality Gate (QA)

Valide os itens pertinentes ao modo executado antes de aprovar a etapa:

## Para Modo BDD (DoR — História em `backlog/` -> `refinadas/`)
- [ ] Todos os `CA-XX` e `RN-XXX` da história possuem cenários Gherkin (`CT-XX`) correspondentes?
- [ ] Cenários cobrem caminho feliz, regras, valores limite, erros e idempotência/DLT (se Kafka)?
- [ ] Matriz de rastreabilidade (`RN <-> CA <-> CT <-> Camada de Teste`) preenchida na Camada 3?

## Para Modos Unitário, Mutação e Automação (DoD Técnico)
- [ ] Todos os testes unitários passam 100% sem `@Disabled` / `skip` injustificado e sem `Thread.sleep`?
- [ ] Testes focam em comportamento/invariantes (sem over-mocking de domínio nem tautologias)?
- [ ] PITest executado no backend com Mutation Score `>= 80%` em `domain` e `application`?
- [ ] StrykerJS executado no frontend com Mutation Score `>= 75%`?
- [ ] Testes de integração (`*IT.java` com Testcontainers MongoDB + Kafka KRaft + Awaitility) passando?
- [ ] Fluxo crítico E2E (Playwright) passando quando a história entrega jornada de UI?
- [ ] Evidências reais (comandos e resultados) registradas para inclusão na Camada 4 da história?
