# Checklist de Revisão de Negócio (Camada 1)

Use este checklist antes de finalizar a criação da história e encaminhá-la para `refinar-historia-tecnica`:

- [ ] A história está salva dentro da pasta do projeto em `Produtos/<slug>/historias/backlog/` (e o projeto consta em `Produtos/README.md`)?
- [ ] A persona referenciada existe em `Produtos/<slug>/contexto/personas.md`?
- [ ] A narrativa (`Como / Quero / Para que`) deixa explícito o valor de negócio (não apenas uma ação mecânica)?
- [ ] Todos os critérios de aceite (`CA-01`, `CA-02`...) são objetivos e testáveis (sem palavras vagas como "rápido", "bonito", "intuitivo")?
- [ ] Todas as regras de negócio mencionadas possuem ID `RN-XXX` registrado em `Produtos/<slug>/contexto/regras-negocio.md`?
- [ ] Novos termos do domínio foram adicionados ao `Produtos/<slug>/contexto/glossario-dominio.md`?
- [ ] A seção **Não inclui (fora de escopo)** delimita claramente o que foi deixado para histórias futuras?
- [ ] A história representa uma **fatia vertical** (INVEST) sem invadir decisões de implementação técnica (que pertencem à Camada 2)?
