# Money transfer service

[Version française](README.md)

A backend where users send (fake) money to each other. It answers four questions that every payment system has to answer:

| Question | Answer in this project |
|---|---|
| What if the user clicks "Send" twice? | Each transfer carries an `Idempotency-Key`. A repeated request returns the first transfer and moves nothing. |
| What if two transfers use the same balance at the same moment? | Both accounts are locked in PostgreSQL, always in the same order, so the balance is right and transfers cannot deadlock. |
| What if Kafka is down? | The message is saved in the same transaction as the money (outbox pattern) and sent when Kafka is back. |
| What if a message arrives twice? | A unique constraint makes the second copy harmless. |

## How it works

```
Angular ──> Spring Boot ──> PostgreSQL: balances, ledger, outbox   (one transaction)
                                              │
                                     outbox publisher
                                              │
                                            Kafka ──> notifications
```

Redis counts failed logins and blocks password guessing. Every balance change is also written in a ledger, so the sum of an account's entries is always its balance.

**Built with:** Java 21, Spring Boot 4, Spring Security (JWT), PostgreSQL, Flyway, Apache Kafka, Redis, Angular, JUnit 5, Testcontainers.

## Run it

You need Java 21, Node.js 22 and Docker.

```bash
docker compose up -d
export JWT_SECRET=$(openssl rand -hex 32)
export ADMIN_EMAIL=admin@example.com ADMIN_PASSWORD=choose-a-password
./mvnw spring-boot:run
```

In a second terminal:

```bash
cd frontend
npm install
npm start
```

Open http://localhost:4200, create a user and open an account. Only the administrator can add money, so log in as the administrator in another window and deposit some with the account number.

## API

| Request | What it does |
|---|---|
| `POST /api/auth/register`, `POST /api/auth/login` | Create a user, get a token |
| `POST /api/accounts`, `GET /api/accounts` | Open an account, list your accounts |
| `GET /api/accounts/{id}/entries` | Last 50 changes of an account |
| `POST /api/transfers` | Send money (needs the `Idempotency-Key` header) |
| `GET /api/notifications` | Messages created from Kafka |
| `POST /api/admin/accounts/{id}/deposits` | Add money (administrator only) |

## Tests

```bash
./mvnw test
```

The tests call the application over HTTP with a real PostgreSQL, Kafka and Redis, started by Testcontainers. They cover ten identical requests at once, twenty transfers competing for the same balance, transfers in opposite directions, a paused Kafka and a repeated message.

## Limits

- One currency per transfer: there is no exchange.
- Deposits have no idempotency key.
- A message that can never be processed is logged after several attempts, not stored for later.
