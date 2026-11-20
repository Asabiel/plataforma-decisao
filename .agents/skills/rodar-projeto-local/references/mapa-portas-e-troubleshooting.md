# Mapa de Portas e Comandos Úteis Locais

Referência rápida para operar `infra/local/docker-compose.yml` e diagnosticar serviços locais.

---

## Portas e URLs Locais

| Componente | Endereço | Porta Host |
| :--- | :--- | :--- |
| MongoDB 8 | `localhost:27017` | `27017` |
| Apache Kafka 4.2.2 (KRaft) | `localhost:9092` | `9092` |
| Kafbat Kafka UI | `http://localhost:8085` | `8085` |
| Mongo Express | `http://localhost:8086` | `8086` |
| Backend Spring Boot 4 | `http://localhost:8080/actuator/health` | `8080` |
| Frontend Angular 22+ | `http://localhost:4200` | `4200` |

---

## Comandos Úteis do Dia a Dia

### Logs dos containers
```powershell
docker compose -f infra/local/docker-compose.yml logs -f kafka mongodb
```

### Listar tópicos no Kafka 4 KRaft
```powershell
docker exec local-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
```

### Abrir shell no MongoDB (`mongosh`)
```powershell
docker exec -it local-mongodb mongosh "mongodb://dev:dev123@localhost:27017/appdb?authSource=admin"
```

### Reiniciar do zero (apaga volumes locais)
```powershell
docker compose -f infra/local/docker-compose.yml down -v
docker compose -f infra/local/docker-compose.yml up -d
```
