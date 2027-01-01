# Spring Boot Clean Architecture & Enterprise Design Patterns

[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3+-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![CI](https://github.com/davhernandezgo/spring-boot-clean-patterns/actions/workflows/ci.yml/badge.svg)](https://github.com/davhernandezgo/spring-boot-clean-patterns/actions/workflows/ci.yml)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg?style=for-the-badge)](https://opensource.org/licenses/MIT)

> A production-grade enterprise microservice blueprint illustrating **Hexagonal Architecture (Ports and Adapters)**, **Domain-Driven Design (DDD)**, and modern **Distributed System Design Patterns** (Transactional Outbox, CQRS, Dynamic Strategy) on **Java 21** and **Spring Boot 3**.

---

## 📑 Table of Contents

- [Architectural Philosophy](#-architectural-philosophy)
- [Visual Architecture Diagrams](#-visual-architecture-diagrams)
  - [Hexagonal Architecture (Ports & Adapters)](#hexagonal-architecture-ports--adapters)
  - [Transactional Outbox Pattern](#transactional-outbox-pattern)
- [Enterprise Design Patterns Implemented](#-enterprise-design-patterns-implemented)
- [Package Structure](#-package-structure)
- [Tech Stack](#-tech-stack)
- [Getting Started](#-getting-started)
- [API Documentation (OpenAPI / Swagger)](#-api-documentation-openapi--swagger)
- [Author & Contact](#-author--contact)

---

## 🏛 Architectural Philosophy

Many Spring Boot applications suffer from an "anemic domain model" where business logic leaks into service classes and controller layers, tightly coupling core business rules with Spring framework annotations (`@Entity`, `@Table`, `@RestController`).

This project demonstrates **Clean / Hexagonal Architecture**:
1. **Framework Independence**: The `domain` layer has **zero framework dependencies**. Pure Java 21 records and classes enforce business invariants.
2. **Ports & Adapters**: Inbound use cases (`CreateOrderUseCase`, `GetOrderQuery`) and outbound ports (`OrderRepositoryPort`, `OutboxRepositoryPort`) decouple application core from databases, message brokers, and web frameworks.
3. **Dual-Write Safety**: Utilizes the **Transactional Outbox Pattern** to ensure domain events are persisted in the same ACID database transaction as the entity, preventing inconsistent state between PostgreSQL and Kafka/RabbitMQ.

---

## 📐 Visual Architecture Diagrams

### Hexagonal Architecture (Ports & Adapters)
```mermaid
graph TD
    subgraph Driving Adapters ["Inbound / Driving Adapters (Web / CLI)"]
        REST[OrderController - Spring REST]
    end

    subgraph Application Core ["Application Core & Ports"]
        subgraph Inbound Ports ["Inbound Ports"]
            U1[CreateOrderUseCase]
            U2[GetOrderQuery]
        end

        Service[OrderApplicationService]

        subgraph Outbound Ports ["Outbound Ports (SPI)"]
            P1[OrderRepositoryPort]
            P2[OutboxRepositoryPort]
            P3[PaymentGatewayPort]
        end

        subgraph Domain Model ["Pure Domain Layer"]
            Order[Order Aggregate Root]
            Item[OrderItem Entity]
            Money[Money Value Object]
            Event[OrderCreatedEvent]
        end
    end

    subgraph Driven Adapters ["Outbound / Driven Adapters (Infrastructure)"]
        DB[(OrderPersistenceAdapter / JPA)]
        Outbox[(OutboxPublisher / Scheduler)]
        Stripe[PaymentGatewayAdapter / Stripe]
    end

    REST -->|Commands / DTOs| U1
    REST -->|Queries| U2
    U1 --> Service
    U2 --> Service
    Service --> Order
    Order --> Item
    Order --> Money
    Order --> Event
    Service -->|saves entity| P1
    Service -->|saves events| P2
    Service -->|charges| P3
    P1 --> DB
    P2 --> DB
    P3 --> Stripe
    Outbox -.->|polls pending events| DB
```

### Transactional Outbox Pattern
```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Controller as OrderController
    participant Service as OrderApplicationService
    participant DB as PostgreSQL Transaction
    participant Scheduler as OutboxPublisherScheduler
    participant Broker as Kafka / Message Broker

    Client->>Controller: POST /api/v1/orders
    Controller->>Service: createOrder(command)
    activate Service
    Note over Service,DB: Begin Database Transaction
    Service->>DB: INSERT INTO orders
    Service->>DB: INSERT INTO outbox_events (Status = 'PENDING')
    Note over Service,DB: Commit Transaction (Atomicity Guaranteed)
    deactivate Service
    Controller-->>Client: 201 Created (Location: /orders/{id})

    loop Every 5 Seconds (Async Poller)
        Scheduler->>DB: SELECT * FROM outbox_events WHERE status = 'PENDING'
        Scheduler->>Broker: Publish event payload to Kafka topic
        Scheduler->>DB: UPDATE outbox_events SET status = 'PROCESSED'
    end
```

---

## 💡 Enterprise Design Patterns Implemented

| Pattern | Location | Purpose & Implementation |
| :--- | :--- | :--- |
| **Hexagonal (Ports & Adapters)** | `domain`, `application`, `infrastructure` | Strict separation of concerns. Domain contains zero framework dependencies. |
| **Transactional Outbox & DLQ Replay** | `application.service`, `infrastructure.adapter` | Solves dual-write problems by persisting domain events in the same DB transaction, dispatching via `EventPublisherPort` with exponential backoff retries, Dead-Letter Queue (`DEAD_LETTER`) isolation, and operational DLQ inspection/replay endpoints (`/api/v1/outbox/dlq`, `/api/v1/outbox/stats`). |
| **Optimistic Locking (`@Version`)** | `Order`, `OrderJpaEntity`, `GlobalExceptionHandler` | Prevents lost updates under concurrent state transitions (`pay` vs `cancel`) via Flyway-backed `@Version` and RFC 7807 `409 Conflict` ProblemDetail responses. |
| **CQRS Separation** | `application.port.in` | Explicit separation between write use cases (`CreateOrderUseCase`, `PayOrderUseCase`, `CancelOrderUseCase`, `ShipOrderUseCase`) and read-only queries (`GetOrderQuery`, `SearchOrdersQuery` via `GET /api/v1/orders`). |
| **Observability (Micrometer)** | `OrderMetricsPort`, `OutboxPublisherScheduler` | Domain-clean `OrderMetricsPort` backed by `MicrometerOrderMetricsAdapter` + Outbox counters (`cleanpatterns.orders.*`, `cleanpatterns.outbox.*`) exposed via `/actuator/prometheus`. |
| **Domain-Driven Design (DDD)** | `domain.model.Order` | Aggregate Root guarding business invariants, calculating totals, enforcing state machines, and generating domain events. |
| **Strategy & Factory** | `infrastructure.adapter.out.payment` | Dynamic multi-provider payment engine (`STRIPE`, `PAYPAL`) with `PaymentStrategy` interface and case-insensitive runtime routing. |
| **Value Objects** | `domain.model.OrderId`, `Money` | Immutable Java 21 Records with self-contained validation and zero primitive obsession. |

---

## 🗂 Package Structure

```text
com.davhernandezgo.cleanpatterns/
├── CleanPatternsApplication.java
├── domain/                                  <-- PURE DOMAIN (No frameworks!)
│   ├── event/
│   │   ├── DomainEvent.java
│   │   └── OrderCreatedEvent.java
│   ├── exception/
│   │   └── DomainException.java
│   └── model/
│       ├── Money.java                       <-- Value Object (Java 21 Record)
│       ├── Order.java                       <-- Aggregate Root
│       ├── OrderId.java                     <-- Value Object (Java 21 Record)
│       ├── OrderItem.java                   <-- Entity
│       └── OrderStatus.java                 <-- Enum with state machine
├── application/                             <-- USE CASES & PORTS
│   ├── port/
│   │   ├── in/                              <-- Inbound Ports (Driving)
│   │   │   ├── CreateOrderUseCase.java
│   │   │   ├── GetOrderQuery.java
│   │   │   └── SearchOrdersQuery.java
│   │   └── out/                             <-- Outbound Ports (Driven)
│   │       ├── OrderMetricsPort.java
│   │       ├── OrderRepositoryPort.java
│   │       ├── OutboxRepositoryPort.java
│   │       └── PaymentGatewayPort.java
│   └── service/
│       └── OrderApplicationService.java
└── infrastructure/                          <-- FRAMEWORK & ADAPTERS
    ├── adapter/
    │   ├── in/web/                          <-- REST Web Adapter
    │   │   ├── OrderController.java
    │   │   ├── GlobalExceptionHandler.java  <-- RFC 7807 ProblemDetail
    │   │   └── dto/
    │   └── out/                             <-- Persistence & External
    │       ├── messaging/
    │       │   └── OutboxPublisherScheduler.java
    │       ├── payment/
    │       │   ├── PaymentGatewayAdapter.java
    │       │   └── strategy/
    │       └── persistence/
    │           ├── OrderPersistenceAdapter.java
    │           ├── entity/
    │           └── repository/
    └── config/
        └── OpenApiConfig.java
```

---

## 🛠 Tech Stack

- **Language**: Java 21 (Records, Pattern Matching, Virtual Threads via Project Loom).
- **Framework**: Spring Boot 3.3.x (Spring Data JPA, Spring Web, Spring Validation, Actuator).
- **Database**: PostgreSQL 16 with Flyway migrations.
- **Cache & Messaging**: Redis & simulated Outbox Kafka integration.
- **Documentation**: SpringDoc OpenAPI 3 / Swagger UI.
- **Testing**: JUnit 5, Mockito, Testcontainers.

---

## 🚀 Getting Started

### Option 1: Run with Docker Compose (Recommended)
Spawns PostgreSQL, Redis, and the Spring Boot application container:
```bash
docker-compose up --build
```

### Option 2: Run Locally
Ensure PostgreSQL is running locally on port 5432:
```bash
# Run unit and application tests
mvn clean test

# Run application locally
mvn spring-boot:run
```

---

## 📖 API Documentation (OpenAPI / Swagger)

Once the application is running:
- **Swagger UI**: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- **OpenAPI JSON Spec**: [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)
- **Actuator Health**: [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health)
- **Prometheus Metrics**: [http://localhost:8080/actuator/prometheus](http://localhost:8080/actuator/prometheus)

---

## 👨‍💻 Author & Contact

**David E. Hernandez G**
- **GitHub**: [@davhernandezgo](https://github.com/davhernandezgo)
- **LinkedIn**: [David Hernandez](https://www.linkedin.com/in/davhernandezgo/)
- **Specialization**: Backend Distributed Systems · Go (Golang) · Java 21 / Spring Boot 3
