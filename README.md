# Real-Time Trading Platform

A production-style stock trading simulation built with Spring Boot — featuring a real order matching engine, JWT auth, WebSocket price streaming, Kafka events, Redis caching, and trade settlement.

![Java](https://img.shields.io/badge/Java-17-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.4-green)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue)
![Kafka](https://img.shields.io/badge/Kafka-7.5-black)
![Redis](https://img.shields.io/badge/Redis-7-red)
![License](https://img.shields.io/badge/License-MIT-yellow)

---

## Features

### Core Trading
- **Order Management** — BUY/SELL with LIMIT and MARKET orders
- **Matching Engine** — Price-time priority with in-memory order book (`ConcurrentSkipListMap`)
- **Trade Settlement** — Cash + weighted-average position updates
- **Trade History API** — `GET /api/trades`
- **Portfolio P&L** — Mark-to-market via `GET /api/portfolio/pnl`

### Real-Time & Market Data
- **WebSocket price streaming** — `ws://localhost:8081/api/ws/prices`
- **Yahoo Finance integration** — NSE prices with Redis cache + circuit breaker fallback
- **10 Indian stocks** — RELIANCE, TCS, INFY, HDFC, ICICI, SBIN, WIPRO, BHARTIARTL, ITC, LT

### Infrastructure
- **Kafka** — `orders.placed`, `orders.matched`, `trades.executed` event pipeline
- **Redis** — Write-through price cache + portfolio caching
- **Resilience4j** — Circuit breaker on Yahoo Finance API
- **Smart Order Router** — Latency arbitrage detection (configurable rejection)
- **Prometheus + Grafana** — Metrics via Docker Compose
- **GitHub Actions CI** — `mvn verify` on every push

### Security
- JWT authentication (stateless)
- BCrypt password hashing
- Role-based access — `CUSTOMER` and `ADMIN` roles
- Admin endpoints protected with `@PreAuthorize("hasRole('ADMIN')")`

---

## Architecture

```
Client (Dashboard / REST / WebSocket)
        │
        ▼
┌───────────────────────────────────────────────────────┐
│              Spring Boot Application                   │
│  Controllers → Services → MatchingEngine → OrderBook  │
│       │              │                                 │
│       │         TradeSettlement                        │
│       │              │                                 │
│  Kafka Producer   Redis Cache   SmartOrderRouter       │
└───────┬──────────────┬────────────────────────────────┘
        │              │
   PostgreSQL        Kafka / Redis
```

See [PROJECT_EXPLANATION.md](PROJECT_EXPLANATION.md) for full flow diagrams and interview prep.

---

## Quick Start

### Prerequisites
- Java 17+, Maven 3.8+
- Docker & Docker Compose

### Option 1: Local development

```bash
# Start infrastructure
docker-compose up -d postgres redis kafka

# Run app
mvn spring-boot:run
```

### Option 2: Full Docker stack

```bash
docker-compose up -d --build
```

### Access Points

| Service | URL |
|---------|-----|
| API | http://localhost:8081/api |
| Dashboard | http://localhost:8081/api/index.html |
| Swagger UI | http://localhost:8081/api/swagger-ui.html |
| WebSocket | ws://localhost:8081/api/ws/prices |
| Actuator / Prometheus | http://localhost:8082/actuator/prometheus |
| Prometheus UI | http://localhost:9090 |
| Grafana | http://localhost:3000 (admin/admin) |

---

## API Endpoints

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/auth/register` | Public | Register + create portfolio (₹1,00,000) |
| POST | `/api/auth/login` | Public | Login → JWT |
| POST | `/api/orders` | JWT | Place order |
| GET | `/api/orders` | JWT | List orders |
| GET | `/api/orders/{id}` | JWT | Get order |
| DELETE | `/api/orders/{id}` | JWT | Cancel order (removes from order book) |
| GET | `/api/trades` | JWT | Trade history |
| GET | `/api/portfolio` | JWT | Cash balance |
| GET | `/api/portfolio/positions` | JWT | Stock holdings |
| GET | `/api/portfolio/pnl` | JWT | Mark-to-market P&L |
| POST | `/api/admin/deposit-shares` | ADMIN | Deposit test shares |
| WS | `/api/ws/prices` | Public | Live price stream |

---

## Testing

```bash
mvn test          # Unit + integration tests
mvn verify        # Full build with tests (same as CI)
```

---

## Project Structure

```
src/main/java/com/trading/platform/
├── config/         Security, Kafka, Redis, WebSocket
├── controller/     Auth, Order, Trade, Portfolio, Admin
├── engine/         MatchingEngine, OrderBook
├── event/          Kafka events, producer, consumer
├── router/         SmartOrderRouter
├── service/        Business logic
└── websocket/      Price streaming
```

---

## Built With

Spring Boot 3.4 · PostgreSQL · Redis · Kafka · Resilience4j · JWT · WebSocket · Prometheus · Docker

---

## Author

**Harsh** — [GitHub](https://github.com/saiharshith2311)

Licensed under [MIT](LICENSE).
