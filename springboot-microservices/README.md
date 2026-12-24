# V DigitaL SpacE — Spring Boot Microservices Backend

Backend microservices suite for the **V DigitaL SpacE** enterprise e-commerce platform, built with **Java 17**, **Spring Boot 3.2.5**, **Spring Cloud 2023.0.1**, **PostgreSQL 16**, **MongoDB 8.2**, **Apache Kafka 3.9 KRaft**, **Razorpay Java SDK 1.4.10**, and optional **Gemini AI** integration.

> For full-stack storefront overview, frontend architecture, and repository tree, see the root [`../README.md`](../README.md).
> For local database backup & non-destructive recovery verification, see [`../docs/BACKUP-AND-RECOVERY.md`](../docs/BACKUP-AND-RECOVERY.md).

---

## Architecture Overview

![Microservices Architecture](./diagrams/micro-services-global-architecture.drawio.png)

### Core Infrastructure Services
- **Config Server (`:8888`)** — Serves shared and per-service YAML configurations from `config-server/src/main/resources/configurations/`.
- **Discovery Server (`:8761`)** — Netflix Eureka registry enabling load-balanced internal service routing.
- **API Gateway (`:8080`)** — Reactive gateway enforcing JWT authentication, RBAC access rules, rate limits (`auth`, `ai`, `general`), explicit CORS, `X-Correlation-Id` propagation, infrastructure lockdown (`/eureka/**`, `/actuator/env`, `/actuator/prometheus`), and `X-Internal-Service-Token` injection.

### Domain Microservices

| Service | Port | Database | Core Responsibilities |
|---|---:|---|---|
| **Customer Service** (`customer`) | `8090` | MongoDB (`customer`) | Customer registration, BCrypt auth, JWT + HttpOnly refresh cookie rotation/reuse detection, email verification tokens, password reset flow, multiple shipping addresses (with GST state codes), admin bootstrap, and audit logging |
| **Product Service** (`product`) | `8050` | PostgreSQL (`product`) | Product catalog & hierarchical categories (`V1–V10` Flyway migrations), PostgreSQL Full-Text Search (FTS), atomic stock decrement & Saga compensation, wishlists, coupons, verified reviews/moderation, bulk pricing rules, back-in-stock subscriptions, and Gemini AI / fallback endpoints |
| **Order Service** (`order`) | `8070` | PostgreSQL (`order`) | Database-backed persistent shopping cart, guest cart sync, idempotent checkout & OpenFeign/Resilience4j orchestration, Saga stock compensation, Cash on Delivery policy checks, GST Tax Invoice & Credit Note PDF generation (`OpenPDF`), Returns/RMA lifecycle, Admin analytics & CSV exports (`V1–V7`) |
| **Payment Service** (`payment`) | `8060` | PostgreSQL (`payment`) | Razorpay Test Mode order creation (`INR`), HMAC-SHA256 payment signature verification, fail-closed webhook verification & persistent event deduplication, multi-attempt audit history, idempotent refunds with merchant balance diagnostics, and COD collection state (`V1–V5`) |
| **Notification Service** (`notification`) | `8040` | MongoDB (`notification`) | Kafka consumers (`order`, `payment`, `auth`, `restock` events) with retry/DLQ support, MongoDB notification feed deduplication, Thymeleaf HTML emails, billing PDF attachments, and strict recipient/sender domain validation |

---

## Event-Driven Messaging (Apache Kafka)

Microservices exchange asynchronous domain events over Kafka (`:9092`):
- **Order Events** → Order confirmations and fulfillment status transition notifications.
- **Payment & Refund Events** → Payment success, payment decline, refund processing, refund confirmation, and refund failure HTML emails + in-app notifications.
- **Auth Events** → Registration email verification and forgot-password recovery emails.
- **Restock Events** → Back-in-stock alerts dispatched when product stock replenishes above threshold.

---

## Environment Configuration (`.env.local`)

Copy `.env.example` to `.env.local` (git-ignored) and set local values. Never commit real credentials or secrets.

### Required Database, Security & Gateway Variables

| Variable | Services | Purpose |
|---|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | `product`, `order`, `payment` | PostgreSQL credentials (`ddl-auto: validate` + Flyway) |
| `PRODUCT_DB_URL`, `ORDER_DB_URL`, `PAYMENT_DB_URL` | `product`, `order`, `payment` | JDBC PostgreSQL connection URLs |
| `CUSTOMER_MONGODB_URI`, `NOTIFICATION_MONGODB_URI` | `customer`, `notification` | MongoDB connection URIs |
| `KAFKA_BOOTSTRAP_SERVERS` | `customer`, `product`, `order`, `payment`, `notification` | Kafka KRaft broker (`localhost:9092`) |
| `JWT_SECRET` | `gateway`, `customer` | Base64-encoded >= 256-bit HMAC signing secret |
| `INTERNAL_SERVICE_TOKEN` | All microservices | Base64-encoded >= 256-bit shared token checked by internal endpoints |
| `CORS_ALLOWED_ORIGINS` | `gateway` | Comma-separated allowed browser origins (default `http://localhost:5174`) |
| `COOKIE_SECURE` | `customer` | `false` for local HTTP `localhost`; `true` under HTTPS |
| `ADMIN_BOOTSTRAP_EMAIL`, `ADMIN_BOOTSTRAP_PASSWORD` | `customer` | Initial administrator bootstrap account |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | `product` | Optional Gemini API credentials (leave key empty for local deterministic fallback) |

### Razorpay Payment, Refund & Webhook Variables

| Variable | Default | Purpose |
|---|---|---|
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` | *(from `.env.local`)* | Razorpay Test Mode API key pair (`rzp_test_*`) |
| `RAZORPAY_WEBHOOK_SECRET` | *(empty — fails closed)* | Dedicated HMAC-SHA256 webhook signing secret (**never** falls back to `RAZORPAY_KEY_SECRET`) |
| `RAZORPAY_CURRENCY` | `INR` | Authoritative Razorpay currency |
| `RAZORPAY_MODE` | `TEST` | Enforces Test Mode in non-production environments |

### GST Billing & Returns Configuration (`order`)

| Variable | Default | Purpose |
|---|---|---|
| `BILLING_SELLER_NAME` | `V DigitaL SpacE` | Seller name printed on generated GST invoices & Credit Notes |
| `BILLING_SELLER_GSTIN` | *(empty — omitted if unset)* | Optional seller GSTIN (never auto-fabricated) |
| `BILLING_SELLER_ADDRESS`, `BILLING_SELLER_STATE`, `BILLING_SELLER_STATE_CODE`, `BILLING_SELLER_EMAIL` | *(empty)* | Optional seller registered state & tax jurisdiction metadata |
| `BILLING_CURRENCY`, `BILLING_DEFAULT_GST_RATE`, `BILLING_TAX_INCLUSIVE`, `BILLING_DEFAULT_SUPPLY_TYPE` | `INR`, `18.00`, `true`, `INTRA_STATE` | Default tax calculation settings |
| `COD_ENABLED`, `COD_MIN_AMOUNT`, `COD_MAX_AMOUNT`, `COD_MAX_ACTIVE_ORDERS` | `true`, `199.00`, `50000.00`, `2` | Cash on Delivery eligibility constraints |
| `RETURNS_WINDOW_DAYS`, `RETURNS_RESTOCK_ON_QC_PASS` | `14`, `true` | Return / exchange window and automated QC stock restock toggle |

### SMTP & Notification Delivery Variables (`notification`)

| Variable | Default | Purpose |
|---|---|---|
| `MAIL_ENABLED` | `false` | Enables SMTP transport; keep `false` unless using MailDev/Mailpit locally or valid production SMTP |
| `MAIL_HOST`, `MAIL_PORT` | `localhost`, `1025` (local) | SMTP relay host and port |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | *(empty)* | SMTP credentials when `MAIL_SMTP_AUTH=true` |
| `MAIL_FROM` | `no-reply@localhost` (local sink fallback) | Verified sender email address |
| `MAIL_ALLOW_LOCAL_TEST_DOMAINS` | `true` | Permits `.test`/`.local` recipients **only** when `MAIL_HOST` is `localhost`, `maildev`, or `mailpit`; external SMTP relays always reject non-routable/test domains |
| `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS` | `false`, `false` | Enable both (`true`) in production TLS/STARTTLS deployments |
| `CUSTOMER_SERVICE_URL` | `http://localhost:8090/api/v1/customers` | Internal customer email lookup for payment/webhook/refund events |

---

## Razorpay Webhooks & Refund Safeguards

- **Webhook Endpoint:** `POST /api/v1/payments/razorpay/webhook` (via API Gateway `:8080`)
  - Validates `X-Razorpay-Signature` via HMAC-SHA256 using `RAZORPAY_WEBHOOK_SECRET` (returns `401` if missing/invalid or secret unconfigured).
  - Persists event IDs in `razorpay_webhook_event.event_key` to ensure duplicate deliveries are safely ignored.
- **Supported Webhook Events:**
  - `payment.captured` / `order.paid` — Validates INR amount & currency, confirms order & restores no extra stock, ignores duplicate captures cleanly.
  - `payment.failed` — Records failure on attempt history without downgrading an already succeeded/confirmed payment.
  - `refund.created` — Updates `SUCCEEDED` / `REFUND_PENDING` -> `REFUND_PROCESSING`; ignores late events after `REFUNDED` or `REFUND_FAILED`.
  - `refund.processed` — Marks payment & order `REFUNDED`, generates Credit Note, restores reserved stock once, and triggers deduplicated refund email + in-app notification.
  - `refund.failed` — Marks payment `REFUND_FAILED` (never downgrading `REFUNDED`) and records actionable diagnostics.
- **Refund Balance Diagnostics & Compatibility:** On `BAD_REQUEST_ERROR:invalid request sent`, `RazorpayRefundSupport` inspects Razorpay `/v1/balance` (`balance + refund_credits`), clearly reports insufficient merchant balance if settled out, and otherwise retries once with minimal payload (`amount`-only) before failing cleanly.

### Local Razorpay Test Mode & Webhook Check

1. To test webhook callbacks from Razorpay externally, forward `http://localhost:8080` through an HTTPS tunnel and register `https://<tunnel>/api/v1/payments/razorpay/webhook` in Razorpay Dashboard (Test Mode) with `RAZORPAY_WEBHOOK_SECRET`.
2. Or test signed webhook verification locally from PowerShell:
   ```powershell
   $secret = "<your-local-webhook-secret>"
   $payload = '{"event":"refund.processed","created_at":1700000000,"payload":{"refund":{"entity":{"id":"rfnd_test_local","payment_id":"pay_test_local","amount":9999,"currency":"INR","status":"processed"}}}}'
   $hmac = [System.Security.Cryptography.HMACSHA256]::new([System.Text.Encoding]::UTF8.GetBytes($secret))
   $sig = ([System.BitConverter]::ToString($hmac.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($payload)))).Replace('-','').ToLower()
   Invoke-WebRequest -Uri "http://localhost:8080/api/v1/payments/razorpay/webhook" -Method POST `
     -ContentType "application/json" -Headers @{ "X-Razorpay-Signature" = $sig; "X-Razorpay-Event-Id" = "evt_local_test_1" } -Body $payload
   ```

---

## Running & Building

### Option 1: Windows-First Local Stack (PowerShell)

Run from the repository root (`..\`):

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\setup-env.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\backup-db.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\build-all.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\start-all.ps1 -WithFrontend
powershell -ExecutionPolicy Bypass -File .\scripts\status.ps1
```

Stop services cleanly with:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\stop-all.ps1
```

### Option 2: Running Individual Service Tests

```powershell
cd springboot-microservices\<service>
mvn -o test "-Dtest=!*ApplicationTests"
```

### Option 3: Docker Compose / Kubernetes (Optional Containerized Environments)

Container manifests are available under [`deployment/`](deployment/):

```powershell
cd deployment
docker-compose -f docker-compose.infra.yml up -d
docker-compose -f docker-compose.services.yml up -d
```

See [`deployment/README-deployment.md`](deployment/README-deployment.md) and [`KUBERNETES.md`](KUBERNETES.md) for Kubernetes Minikube/cluster instructions.

---

## Postman & API Verification

- **Postman Collection & Environment:** [`postman/E-commerce-Microservices.postman_collection.json`](postman/E-commerce-Microservices.postman_collection.json) and [`postman/E-commerce-Environment.postman_environment.json`](postman/E-commerce-Environment.postman_environment.json)
- **Quick Start Flows:** [`postman/QUICK_START_FLOWS.md`](postman/QUICK_START_FLOWS.md)
- **Automated Live Regression Script (from repo root):** `node scripts\run-api-tests.mjs`

---

## Monitoring & Endpoints Summary

- **API Gateway:** `http://localhost:8080`
- **Eureka Registry Dashboard:** `http://localhost:8761` *(local access)*
- **Health Endpoints (per service):** `http://127.0.0.1:<port>/actuator/health`
- **Storefront & Admin UI:** `http://localhost:5174`
- **Mailpit / MailDev (when enabled with `-WithMailDev`):** `http://localhost:8025` / `http://localhost:1080`
