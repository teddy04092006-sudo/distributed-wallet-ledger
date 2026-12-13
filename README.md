# Distributed Wallet & Payment Ledger (Hệ thống Ví điện tử & Đối soát Giao dịch Phân tán)

A production-inspired Fintech core banking & digital wallet engine built with **Java 21**, **Spring Boot 3.4**, **PostgreSQL**, **Redis**, and a **Bootstrap 5** operations dashboard. Designed around strict financial invariants: **Zero Double-Spending**, **Deadlock-Free Concurrency**, **Double-Entry Bookkeeping**, and **Automated Bank Reconciliation**.

---

## 1. Problem Statement & Fintech Guarantees

In distributed payment systems, network retries, concurrent P2P transfers, and asynchronous bank settlements create critical failure modes:
1. **Duplicate Charges on Network Retry:** Solved via `X-Idempotency-Key` guarded by a **Redis distributed lock + 24h response cache** backed by a PostgreSQL unique constraint.
2. **Race Conditions & Negative Balances:** Solved via `@Transactional(isolation = Isolation.REPEATABLE_READ)`, pessimistic row locking (`SELECT ... FOR UPDATE`), and optimistic `@Version` tracking.
3. **AB-BA Cyclic Deadlocks:** When Alice transfers to Bob while Bob simultaneously transfers to Alice, naive locking deadlocks. `TransferService` enforces **deterministic ascending `walletId` lock ordering** (`min(id) -> max(id)`).
4. **Silent Balance Drift:** Solved via an immutable **Double-Entry Ledger** (`DEBIT` + `CREDIT` pairs for every P2P transfer) and an automated **Reconciliation Engine** that detects `MATCHED`, `AMOUNT_MISMATCH`, and `MISSING_RECORD` discrepancies against external bank statements.

---

## 2. Idempotency & Double-Entry Transfer Flow

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant API as WalletController
    participant Idemp as IdempotencyService
    participant Redis as Redis Cache (TTL 24h)
    participant Transfer as TransferService (@Transactional REPEATABLE_READ)
    participant DB as PostgreSQL (Wallets, Transactions, LedgerEntries)

    Client->>API: POST /api/wallets/transfer (Header: X-Idempotency-Key)
    API->>Idemp: executeIdempotently(key, transferAction)
    Idemp->>Redis: GET idempotency:tx:{key}

    alt Cache HIT (Duplicate Request / Network Retry)
        Redis-->>Idemp: Cached TransactionResponse
        Idemp-->>API: Return cached result (idempotentReplay = true)
        API-->>Client: 200 OK (Zero double charge!)
    else Cache MISS (First Execution)
        Idemp->>Redis: SETNX idempotency:lock:{key} (TTL 30s)
        Idemp->>DB: Fallback check Transactions.idempotency_key
        Idemp->>Transfer: transfer(request, key)
        Note over Transfer,DB: Lock wallets in ascending walletId order (minId -> maxId)
        Transfer->>DB: SELECT ... FOR UPDATE (Wallet minId, then Wallet maxId)
        Transfer->>DB: Validate ACTIVE status & balance >= amount
        Transfer->>DB: Debit sourceWallet, Credit targetWallet
        Transfer->>DB: INSERT Transaction (status = SUCCESS)
        Transfer->>DB: INSERT LedgerEntry (DEBIT on sender) + LedgerEntry (CREDIT on receiver)
        DB-->>Transfer: COMMIT
        Transfer-->>Idemp: TransactionResponse (idempotentReplay = false)
        Idemp->>Redis: SET idempotency:tx:{key} (TTL 24h) & DEL lock
        Idemp-->>API: Return TransactionResponse
        API-->>Client: 200 OK
    end
```

---

## 3. Entity Relationship Diagram (ERD)

```mermaid
erDiagram
    WALLETS ||--o{ LEDGER_ENTRIES : "records balance changes"
    WALLETS ||--o{ TRANSACTIONS : "participates as source/target"
    TRANSACTIONS ||--|{ LEDGER_ENTRIES : "produces balanced DEBIT/CREDIT"
    TRANSACTIONS ||--o| BANK_STATEMENTS : "reconciled by referenceCode = bankRefCode"

    WALLETS {
        bigint id PK
        varchar user_id
        varchar owner_name
        varchar account_number UK
        decimal balance "NUMERIC(19,4)"
        varchar currency "VND"
        varchar status "ACTIVE | FROZEN"
        bigint version "Optimistic Lock"
        timestamp created_at
        timestamp updated_at
    }

    TRANSACTIONS {
        bigint id PK
        varchar reference_code UK
        varchar idempotency_key UK
        varchar type "DEPOSIT | WITHDRAW | TRANSFER"
        decimal amount "NUMERIC(19,4)"
        varchar status "PENDING | SUCCESS | FAILED"
        bigint source_wallet_id FK
        bigint target_wallet_id FK
        varchar description
        timestamp created_at
    }

    LEDGER_ENTRIES {
        bigint id PK
        bigint transaction_id FK
        bigint wallet_id FK
        varchar entry_type "DEBIT | CREDIT"
        decimal amount "NUMERIC(19,4)"
        decimal balance_after "NUMERIC(19,4)"
        timestamp created_at
    }

    BANK_STATEMENTS {
        bigint id PK
        varchar bank_ref_code UK
        varchar account_number
        decimal amount "NUMERIC(19,4)"
        timestamp transaction_time
        varchar status "SETTLED | PENDING | REVERSED"
    }

    RECONCILIATION_REPORTS {
        bigint id PK
        date reconcile_date
        int total_matched
        int total_mismatched
        text details_json
        timestamp created_at
    }
```

---

## 4. Tech Stack & Project Structure

- **Backend:** Java 21, Spring Boot 3.4.3, Spring Data JPA, Spring Validation, SpringDoc OpenAPI (Swagger)
- **Databases:** PostgreSQL 16 (ACID persistence), Redis 7 (Idempotency locks & 24h cache)
- **Frontend:** Bootstrap 5 + Vanilla JavaScript (`src/main/resources/static/index.html`)
- **Containerization:** Multi-stage `Dockerfile` + `docker-compose.yml`

```text
src/main/java/com/fintech/walletledger/
├── config/          # RedisConfig, OpenApiConfig, DataSeeder (5 wallets @ 10M VND + mock discrepancies)
├── controller/      # WalletController, ReconciliationController, StressTestController
├── dto/             # ApiResponse<T>, Request/Response Java Records
├── entity/          # Wallet, Transaction, LedgerEntry, BankStatement, ReconciliationReport
├── exception/       # GlobalExceptionHandler (@RestControllerAdvice) & domain exceptions
├── repository/      # Spring Data JPA repositories with PESSIMISTIC_WRITE locks
├── scheduler/       # ReconciliationScheduler (@Scheduled daily cron)
└── service/         # IdempotencyService, WalletService, TransferService, ReconciliationService, StressTestService
```

---

## 5. Quickstart with Docker (Recommended)

Start **PostgreSQL**, **Redis**, and the **Spring Boot Application** with one command:

```bash
docker-compose up -d --build
```

Once healthy:
- **Web Dashboard:** http://localhost:8080
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **Actuator Health:** http://localhost:8080/actuator/health

To stop and remove containers:

```bash
docker-compose down
```

### Running Locally Without Docker
Ensure PostgreSQL (`localhost:5432/wallet_db`, user `wallet_user`, password `wallet_pass`) and Redis (`localhost:6379`) are running (or override via environment variables `SPRING_DATASOURCE_URL`, `SPRING_DATA_REDIS_HOST`, etc.), then run:

```bash
./mvnw spring-boot:run
```

---

## 6. Key API Endpoints & Demo Verification

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/wallets` | List all wallets with current balances & `@Version` |
| `POST` | `/api/wallets` | Create a new wallet |
| `POST` | `/api/wallets/deposit` | Deposit funds (requires `X-Idempotency-Key` header) |
| `POST` | `/api/wallets/transfer` | Atomic P2P transfer (requires `X-Idempotency-Key` header) |
| `GET` | `/api/ledger` | View double-entry `DEBIT`/`CREDIT` ledger entries |
| `POST` | `/api/reconcile/run` | Run bank statement reconciliation and persist report |
| `POST` | `/api/test/concurrent-transfer` | Fire 10 simultaneous transfer threads to verify balance integrity |

### Built-in Seeded Discrepancies (DataSeeder)
On first startup, `DataSeeder` creates **5 wallets (10,000,000 VND each)**, sample double-entry transfers, and mock bank statements including intentional discrepancies for Tab 3 reconciliation testing:
- `REF-DEP-001`, `REF-DEP-002`, `REF-DEP-003`: `MATCHED`
- `REF-DEP-004`: `AMOUNT_MISMATCH` (Ledger `10,000,000 VND` vs Bank `9,850,000 VND`)
- `REF-DEP-005`: `MISSING_RECORD` (Present in Ledger, missing in Bank Statement)
- `BANK-ORPHAN-006`: `MISSING_RECORD` (Present in Bank Statement, missing in Ledger)

## Architecture Overview

Built on **Java 21** and **Spring Boot 3.4** with **PostgreSQL** and **Redis**:
- **Idempotency Layer**: `X-Idempotency-Key` enforced via Redis distributed locks and PostgreSQL unique constraints.
- **Concurrency & Deadlock Prevention**: `@Transactional(isolation = Isolation.REPEATABLE_READ)` with pessimistic row locks (`SELECT ... FOR UPDATE`) acquired in deterministic ascending `walletId` order.
- **Double-Entry Ledger & Reconciliation**: Immutable `DEBIT`/`CREDIT` entries paired with an automated bank statement reconciliation engine.

## Local Setup & Verification

```bash
# 1. Start PostgreSQL & Redis via Docker Compose
docker-compose up -d

# 2. Run tests and package with Maven Wrapper
./mvnw test

# 3. Run the Spring Boot application
./mvnw spring-boot:run
```

[![CI](https://github.com/teddy04092006-sudo/distributed-wallet-ledger/actions/workflows/ci.yml/badge.svg)](https://github.com/teddy04092006-sudo/distributed-wallet-ledger/actions/workflows/ci.yml)
