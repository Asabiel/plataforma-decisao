# Padrões Spring for Apache Kafka 4.x (KRaft)

Boas práticas para mensageria resiliente, idempotente e livre de componentes legados do ZooKeeper.

---

## 1. Configuração Base (Local vs Testes)

- **Bootstrap servers local:** `localhost:9092` (configurado em `application-local.yml` ou via `KAFKA_BOOTSTRAP_SERVERS`).
- **Serialização JSON:** configure o serializer/deserializer compatível com Spring Kafka 4 + Jackson 3 (ou envelope serializado explicitamente via `JsonMapper`), definindo `spring.kafka.consumer.auto-offset-reset: earliest` apenas quando apropriado para novos grupos de desenvolvimento/testes.
- **Proibido ZooKeeper:** nunca referencie `EmbeddedKafkaZKBroker` ou propriedades de ZooKeeper removidas no Kafka 4.x.

---

## 2. Produtor Confiável

- Use o identificador do agregado (`aggregateId`) como **Kafka Message Key** para garantir ordenação por entidade.
- Propague headers padrão (`eventId`, `eventType`, `correlationId`) via `ProducerRecord` / `MessageBuilder`.
- Avalie `acks: all` e `enable.idempotence: true` no produtor.
- Para fluxos onde a perda do evento após salvar no MongoDB gera inconsistência de negócio, implemente **Outbox Pattern** (`outbox_events` no MongoDB publicada por job/poller idempotente).

---

## 3. Consumidor Idempotente, Retry Não-Bloqueante e DLT

- Utilize `@RetryableTopic` com backoff exponencial para falhas transientes e encaminhamento automático para Dead Letter Topic (`*-dlt`):
  ```java
  @RetryableTopic(
      attempts = "4",
      backOff = @BackOff(delay = 1000, multiplier = 2.0),
      dltTopicSuffix = "-dlt",
      exclude = { IllegalArgumentException.class, DeserializationException.class }
  )
  @KafkaListener(topics = "${app.kafka.topics.order-created}", groupId = "${spring.kafka.consumer.group-id}")
  public void onOrderCreated(OrderCreatedEventEnvelope event) {
      // 1. Verificar idempotência por eventId + consumerGroup no MongoDB
      // 2. Executar porta de entrada (UseCase)
      // 3. Registrar eventId processado
  }

  @DltHandler
  public void handleDlt(String payload, @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
      // Log estruturado com correlationId + alerta/auditoria
  }
  ```
- Garanta tratamento explícito de `DuplicateKeyException` na coleção `processed_events` do MongoDB para tornar a checagem de idempotência atômica sob concorrência.
