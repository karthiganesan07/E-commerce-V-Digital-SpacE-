# V DigitaL SpacE — Enterprise E-Commerce System

**V DigitaL SpacE** is a full-stack enterprise e-commerce platform powered by Java 17 Spring Boot microservices, Spring Cloud (Config Server, Eureka Discovery, API Gateway), React 18 + Vite + Tailwind CSS, PostgreSQL 16, MongoDB 8.2, Apache Kafka KRaft, Razorpay Test Mode payments, and optional Gemini AI integration.

## Local Windows-First Operations

All operational scripts live in [`scripts/`](scripts/):

| Script | Purpose |
|---|---|
| `scripts\setup-env.ps1` | Verify local JDK 17 / Maven / PostgreSQL / Kafka / MongoDB and initialize `.env.local` (never overwrites secrets) |
| `scripts\build-all.ps1` | Run unit tests and package JARs to `E:\ecommerce-jars\` (plus frontend Vitest + Vite build) |
| `scripts\start-all.ps1` | Start PostgreSQL, Kafka, all 8 microservices, and optionally `-WithFrontend` (`:5174`) / `-WithMailDev` |
| `scripts\status.ps1` | Check live TCP/Actuator health, RAM, and disk space |
| `scripts\backup-db.ps1` | Create verified PostgreSQL (and optional MongoDB) backups in `E:\postgres-backups\` with SHA-256 checksums |
| `scripts\stop-all.ps1` | Safely stop V DigitaL SpacE processes without stopping the Windows `MongoDB` service |

See [`docs/BACKUP-AND-RECOVERY.md`](docs/BACKUP-AND-RECOVERY.md) for backup, restore, and non-destructive restore-verification commands.

## Complete 7-Item Roadmap

| # | Priority | Item | Scope Summary | Status |
|---:|---|---|---|---|
| **1** | **P0** | **Refund Reconciliation** | Reconcile Orders `#405` & `#406`, verify Razorpay Test Mode refund status, prevent duplicate refunds & stock restores, idempotent reconciliation | **Current Execution** (`#405` reconciled; `#406` blocked externally by Razorpay Test Mode) |
| **2** | **P0** | **Security Hardening** | Gateway route lockdown, internal service auth (`X-Internal-Service-Token`), JWT/RBAC, rate limiting, CORS, Eureka/Actuator/Config hardening, secret protection | **Current Execution (Complete)** |
| **3** | **P1** | **Invoice & Billing Module** | GST & PDF invoice generation, Credit Notes for refunds, customer history/download, admin access, DB migrations & tests | Planned — Not Implemented |
| **4** | **P1** | **Refund Email + Webhooks** | Refund email template & confirmation emails, Notification Service event integration, webhook delivery verification & retries *(note: dedicated `RAZORPAY_WEBHOOK_SECRET` & fail-closed HMAC check pre-hardened in P0)* | Planned — Not Implemented |
| **5** | **P1** | **Testing** | Full payment/refund Postman suite, browser E2E workflows (checkout, fail, cancel/refund, invoice, admin), full regression suite & report | Planned — Not Implemented |
| **6** | **P2** | **Catalog & Cart** | Server-side product pagination, DB-backed persistent cart, session sync, checkout/stock validation & query optimization | Planned — Not Implemented |
| **7** | **P3** | **Docker & Deployment** | Dockerfiles, Docker Compose env wiring, HTTPS, Redis where justified, health checks, production deployment readiness & docs | Planned — Not Implemented |

> Only **P0 Items 1 and 2** are executed in this phase. Items **3–7** remain planned and unimplemented.

## Technical Identifiers Preserved

To preserve existing data, Flyway migration checksums, session cookies, and microservice wiring, the following internal identifiers intentionally remain unchanged:
- Java package roots (`in.pandac.*`), Maven artifacts, and Spring Cloud service IDs
- PostgreSQL (`product`, `order`, `payment`) and MongoDB (`customer`, `notification`) database names
- Historical applied Flyway migration SQL scripts (`V1`–`V6`)
- Refresh cookie (`deskforge_refresh`), browser storage keys (`deskforge_cart_v1`, `deskforge_theme_v1`, `deskforge_failed_images`), and existing bootstrap admin email (`admin@deskforge.local`)
