# Padrões Spring Data MongoDB (MongoDB 8)

Diretrizes para modelagem, índices, auditoria e concorrência no MongoDB sem vazar detalhes de banco para o domínio.

---

## 1. Separação Domain Model vs Document

- Nunca coloque `@Document` ou `@Id` nas entidades do pacote `domain/`.
- Crie classes/records `@Document(collection = "...")` em `adapter/out/persistence/` com um Mapper dedicado (`OrderPersistenceMapper`).

---

## 2. Boas Práticas de Modelagem e Tipos

- **Identificadores:** prefira `String` (UUIDv7/UUID) gerado de forma determinística/explícita no domínio ou `ObjectId` convertido na camada de persistência.
- **Valores monetários:** utilize `BigDecimal` com `@Field(targetType = FieldType.DECIMAL128)` para preservar precisão exata no BSON.
- **Datas e horas:** sempre armazene `Instant` em UTC; nunca dependa de timezone local da máquina.
- **Concorrência otimista:** adicione `@Version private Long version;` em documentos sujeitos a atualizações concorrentes para prevenir *lost updates*.
- **Auditoria:** habilite `@EnableMongoAuditing` em uma `@Configuration` de persistência e use `@CreatedDate` / `@LastModifiedDate`.

---

## 3. Índices e Performance

- Configure `spring.data.mongodb.auto-index-creation: true` em ambiente local/testes (em produção, gerencie migrações de índice de forma controlada).
- Declare índices necessários explicitamente no `@Document` usando `@Indexed(unique = true)` ou `@CompoundIndex(name = "...", def = "{'customerId': 1, 'createdAt': -1}")`.
- Sempre use **paginação** (`Pageable` / `Slice` / `Page`) em consultas de listagem, evitando `findAll()` sem limite.
- Em documentos com coleções embutidas, evite arrays ilimitados (se crescer indefinidamente, modele como coleção própria referenciada).
