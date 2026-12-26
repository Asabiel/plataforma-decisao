# Checklist de Revisão Documental

Antes de finalizar qualquer tarefa de documentação ou sincronização do Cofre:

- [ ] O documento segue o quadrante Diátaxis apropriado sem misturar tutorial, referência e explicação sem separação?
- [ ] Todos os caminhos de arquivos, portas, nomes de classes, tópicos Kafka e scripts citados foram verificados nos arquivos reais?
- [ ] Todos os links Markdown relativos apontam para arquivos existentes?
- [ ] Os diagramas Mermaid usam aspas em rótulos com parênteses/colchetes e renderizam sem erros de sintaxe?
- [ ] A seção `[Unreleased]` do `CHANGELOG.md` foi atualizada seguindo Keep a Changelog?
- [ ] A Camada 4 da história (`US-XXX`) foi preenchida e o arquivo movido para a pasta correta (`concluidas/` quando todo o DoD estiver satisfeito)?
- [ ] Se houve mudança em `engine-runtime`, `kie-engine-runtime`, `decision-gateway`, tópicos Kafka, variáveis de ambiente, probes/HA (`RN-018`) ou `infra/k8s/`, os repositórios satélites `Asabiel/motor-exemplo` e `Asabiel/motor-exemplo-dm` foram revisados/atualizados conforme `docs/repositorios-exemplo-producao.md`?
