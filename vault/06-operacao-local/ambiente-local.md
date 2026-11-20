---
tipo: operacao-local
camada: 06-operacao-local
status: ativo
atualizado_em: 2026-11-20
tags: [ambiente-local, portas, docker, variaveis, pre-requisitos]
---

# Especificação do Ambiente Local

Configuração oficial para execução local em máquina de desenvolvimento (Windows / PowerShell + Docker).

---

## 1. Pré-Requisitos Recomendados

| Ferramenta | Versão Mínima | Finalidade |
| :--- | :--- | :--- |
| **Git** | `2.40+` | Controle de versão e raiz do workspace |
| **Java JDK** | **25 LTS** | Compilação e execução do backend Spring Boot 4 |
| **Maven** | `3.9+` *(ou `./mvnw` no backend)* | Build, testes JUnit 6 e mutação PITest |
| **Node.js & npm** | Node `22 LTS+` / `24 LTS+` | Build, testes Vitest, StrykerJS e Playwright |
| **Angular CLI** | `22+` *(ou via `npx @angular/cli`)* | Scaffold e dev server Angular |
| **Docker & Compose v2** | Docker Desktop / Engine ativo | Infra local (MongoDB 8, Kafka 4 KRaft, UIs) e Testcontainers |

---

## 2. Mapa Oficial de Portas (Sem Conflitos)

| Serviço | Porta Host | Porta Container | URL / Endereço Local | Observação |
| :--- | :--- | :--- | :--- | :--- |
| **Backend Spring Boot** | `8080` | `—` | `http://localhost:8080` | `/actuator/health` |
| **Frontend Angular** | `4200` | `—` | `http://localhost:4200` | Proxy `/api` -> `:8080` |
| **MongoDB 8** | `27017` | `27017` | `mongodb://dev:dev123@localhost:27017/appdb?authSource=admin` | Banco local `appdb` |
| **Apache Kafka 4.2 (KRaft)** | `9092` | `9092` (`EXTERNAL`) | `localhost:9092` | Interno Docker: `kafka:29092` |
| **Kafbat Kafka UI** | `8085` | `8080` | `http://localhost:8085` | Porta `8085` para não colidir com backend `8080` |
| **Mongo Express** | `8086` | `8081` | `http://localhost:8086` | Acesso local dev (`admin` / `pass` padrão ou via `.env`) |

---

## 3. Variáveis de Ambiente (`infra/local/.env.example`)

Consulte [infra/local/.env.example](../../infra/local/.env.example) e [infra/local/docker-compose.yml](../../infra/local/docker-compose.yml) para a lista completa de variáveis com valores default exclusivos para desenvolvimento local.

---

## 4. Topologia Docker Compose Local

```mermaid
flowchart LR
    BE["Backend Host (:8080)"] -->|"localhost:27017"| MG["MongoDB 8 (:27017)"]
    BE -->|"localhost:9092 (EXTERNAL)"| KF["Kafka 4.2 KRaft (:9092)"]
    ME["Mongo Express (:8086)"] -->|"mongodb:27017"| MG
    KUI["Kafbat Kafka UI (:8085)"] -->|"kafka:29092 (INTERNAL)"| KF
```
