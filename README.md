# V DigitaL SpacE — Enterprise E-Commerce Microservices Platform

**V DigitaL SpacE** is a full-stack enterprise electronics, hardware, and smart gadgets e-commerce platform powered by **Java 17**, **Spring Boot 3.2.5** microservices, **Spring Cloud 2023.0.1** (Config Server, Eureka Discovery, API Gateway), **React 18 + Vite 6 + Tailwind CSS v4**, **PostgreSQL 16**, **MongoDB 8.2**, **Apache Kafka 3.9 (KRaft)**, **Razorpay Test Mode** payments, and optional **Gemini AI** integration.

---

## System Architecture

```text
React 18 + Vite UI (:5174)
        │
        ▼
Spring Cloud API Gateway (:8080)  ── JWT Auth + RBAC + Rate Limiting + CORS + Header Sanitization
        │
        ├──► Customer Service (:8090)      ──► MongoDB (customer)
        ├──► Product Service  (:8050)      ──► PostgreSQL (product) + Optional Gemini AI
        ├──► Order Service    (:8070)      ──► PostgreSQL (order) + PDF GST Invoices / RMA
        ├──► Payment Service  (:8060)      ──► PostgreSQL (payment) + Razorpay Java SDK
        └──► Notification Service (:8040)  ──► MongoDB (notification) + Async SMTP Email
                    ▲
                    └── Apache Kafka (:9092) ── Order, Payment, Auth & Restock Events
```

Supporting Spring Cloud infrastructure:
- **Config Server (`:8888`)** — Centralized YAML configuration for all services (`springboot-microservices/config-server/src/main/resources/configurations/`).
- **Discovery Server (`:8761`)** — Netflix Eureka service registry for internal service lookup (`lb://...`).

---

## Services & Data Stores

| Service / Component | Port | Runtime / Stack | Data Store | Primary Responsibilities |
|---|---:|---|---|---|
| **Frontend Storefront & Admin** | `5174` | React 18, Vite 6, Tailwind v4, Recharts | Browser memory + DB cart sync | Storefront catalog, AI search/assistant, Razorpay checkout, Account, RMA, Admin console |
| **API Gateway** | `8080` | Spring Cloud Gateway (Reactive) | — | JWT signature verification, RBAC guardrails, per-route rate limits, CORS, `X-Internal-Service-Token` injection |
| **Config Server** | `8888` | Spring Cloud Config Server | Native classpath YAML | Shared and per-service configuration profiles |
| **Discovery Server** | `8761` | Netflix Eureka Server | — | Service registration and discovery |
| **Customer Service** | `8090` | Spring Boot Web + Security | MongoDB (`customer`) | Registration, email verification, BCrypt login, refresh token rotation, password reset, saved addresses, audit logs |
| **Product Service** | `8050` | Spring Boot Web + JPA + Flyway | PostgreSQL (`product`) | Catalog CRUD (`V1–V10`), PostgreSQL FTS search, categories/subcategories, stock reservation/restoration, wishlists, coupons, reviews, bulk pricing rules, restock alerts, Gemini AI integration |
| **Order Service** | `8070` | Spring Boot Web + OpenFeign + Resilience4j + Flyway | PostgreSQL (`order`) | Persistent cart, checkout orchestration, Saga stock compensation, COD eligibility, GST PDF invoices & Credit Notes (`OpenPDF`), Returns / RMA workflow, Admin analytics & CSV exports |
| **Payment Service** | `8060` | Spring Boot Web + JPA + Flyway + Razorpay SDK `1.4.10` | PostgreSQL (`payment`) | Razorpay Test Mode order creation, HMAC-SHA256 verification, webhook deduplication, failed/retry attempt tracking, idempotent refunds & merchant balance diagnostics |
| **Notification Service** | `8040` | Spring Boot Kafka + JavaMail + Thymeleaf | MongoDB (`notification`) | Kafka consumers (with retries & DLQ), in-app notification feed, branded HTML emails & PDF billing attachments |

---

## Core Capabilities

### Storefront, Catalog & AI Discovery
- **Multi-Category Hardware Catalog:** Curated electronics, computers, PC components, displays, networking, storage, printers, gaming gear, mobile accessories, and smart gadgets stored in PostgreSQL with hierarchical categories/subcategories and SKU-specific product photography under `frontend/public/images/products/`.
- **Search, Filtering & Bulk Pricing:** Server-side pagination, category/subcategory filters, brand/price/stock filters, **PostgreSQL Full-Text Search (FTS)** relevance ranking, popularity/price sorting, quantity-based **bulk discount tiers**, quick-view modal, side-by-side product spec comparison, wishlists, verified customer reviews, and **back-in-stock alerts**.
- **AI Commerce Suite:** Smart Shopping Assistant chat drawer, Natural-Language search, personalized/trending product recommendations, executive sales & inventory summary, and admin product description generator. Integrates with Google Gemini when `GEMINI_API_KEY` is configured and degrades automatically to deterministic local heuristics when absent or rate-limited.

### Security, Identity & RBAC
- **Authentication & Token Hygiene:** Short-lived JWT access tokens kept strictly in frontend memory (`AuthContext`), paired with an `HttpOnly` refresh cookie (`deskforge_refresh`) featuring SHA-256 hash persistence and reuse detection. Passwords use BCrypt (`PasswordPolicy` enforced).
- **Account Lifecycle:** Self-service registration with email verification links (`/verify-email`), forgot/reset password tokens (`/forgot-password`, `/reset-password`), and multi-address shipping management with Indian GST 2-digit state codes.
- **Zero-Trust Microservice Boundaries:** Gateway strips any client-supplied `X-User-*` and `X-Internal-Service-Token` headers, injects a shared HMAC/Base64 internal token on valid routes, blocks public access to `/eureka/**` and sensitive `/actuator/*` endpoints, and enforces per-endpoint rate limits and explicit CORS origins. Business ports reject unauthenticated direct calls (`401`).

### Cart, Checkout, Payments & Refunds
- **Database-Backed Persistent Cart & Checkout:** Guest local cart merges automatically on sign-in, validates live stock server-side, applies bulk pricing and coupons authoritatively, and guards against duplicate submissions using `Idempotency-Key` headers.
- **Saga Stock Integrity:** Product stock is decremented atomically at order placement; failed payments, expired checkouts, or confirmed refunds/returns restore reserved stock safely without double-counting.
- **Razorpay Test Mode (`INR`) & Cash on Delivery:**
  - Server creates Razorpay orders using trusted backend amounts, verifies `razorpay_signature` via HMAC-SHA256, and logs every payment/refund attempt separately so failed retries never overwrite an already succeeded order payment.
  - Webhooks (`POST /api/v1/payments/razorpay/webhook`) verify `X-Razorpay-Signature` fail-closed with a dedicated `RAZORPAY_WEBHOOK_SECRET` and deduplicate events persistently.
  - Refund processing queries live Razorpay payment status before issuing refunds, avoids duplicate refund calls, falls back on minimal payloads if optional attributes are rejected, and diagnoses insufficient Razorpay merchant balances via `/v1/balance`.
  - Cash on Delivery evaluates configurable order total bounds, PIN validation, and max concurrent unpaid COD order limits per customer.

### GST Billing, Credit Notes & Returns (RMA)
- **PDF GST Tax Invoices & Credit Notes:** Paid orders generate persistent tax invoices calculating CGST + SGST (intra-state) or IGST (inter-state), downloadable as PDFs with optional seller GSTIN configuration (never fabricated when unconfigured). Confirmed refunds generate linked **Credit Notes** and optionally attach billing PDFs to notification emails.
- **Returns, Replacements & Exchanges:** Customers can submit RMA requests within the configured return window (`/returns`), track carrier pickup labels, and follow QC inspection outcomes, triggering automated restocking and refund/credit-note settlement upon approval.

### Admin Operations Console
- Role-restricted `/admin` console powered by **Recharts** analytics (`Net Revenue`, `Orders by Status`, revenue trend area charts, top products), full catalog/category/bulk-rule/coupon management, order fulfillment transitions, COD collection recording, payment reconciliation & manual refunds, RMA QC workflow, review moderation, CSV exports (`orders.csv`, `inventory.csv`), invoice/credit-note search, and audit logging.

### Legal, Accessibility & Frontend Engineering
- Lazy-loaded secondary routes (`AdminDashboardPage`, `ForgotPasswordPage`, `ResetPasswordPage`, `VerifyEmailPage`, `ReturnsPage`) with vendor chunk splitting (`vendor-react`, `vendor-recharts`, `vendor-icons`), dark/light theme persistence, keyboard command bar (`Ctrl+K`), accessible focus management, and dedicated trust pages (`/terms`, `/privacy`, `/refund-policy`, `/shipping-policy`, `/contact`).

---

## Repository Structure

```text
├── .github/workflows/ci.yml        # GitHub Actions CI (JDK 17 matrix + Node 20 Vitest/Vite)
├── docs/                           # Operational runbooks (backup & restore verification)
├── frontend/                       # React 18 + Vite 6 + Tailwind v4 storefront & Admin UI
│   ├── public/images/products/     # Catalog product imagery (.jpg)
│   └── src/
│       ├── components/             # Navbar, Footer, ProductCard, Drawers, QuickView, Legal layout
│       ├── context/                # AuthContext, StoreContext, ThemeContext
│       ├── lib/                    # API client, Razorpay Checkout loader, constants, legal config
│       ├── pages/                  # Storefront, Account, Cart, Returns, Legal & Admin pages
│       └── test/                   # Vitest + React Testing Library test suite
├── scripts/                        # Windows-first PowerShell build, start, stop, backup & API test scripts
│   ├── setup-env.ps1
│   ├── backup-db.ps1
│   ├── build-all.ps1
│   ├── start-all.ps1
│   ├── status.ps1
│   ├── stop-all.ps1
│   └── run-api-tests.mjs
└── springboot-microservices/       # Maven Java 17 microservices monorepo
    ├── config-server/
    ├── discovery/
    ├── gateway/
    ├── customer/
    ├── product/
    ├── order/
    ├── payment/
    ├── notification/
    ├── deployment/                 # Optional Docker Compose & Kubernetes manifests
    ├── diagrams/                   # System architecture diagrams
    ├── postman/                    # Postman collection & environment templates
    └── .env.example                # Safe environment variable reference template
```

---

## Environment Configuration

Copy the backend template and configure local secrets in git-ignored `.env.local` files before starting services:

- **Backend (`springboot-microservices/.env.local`)** — see [`springboot-microservices/.env.example`](springboot-microservices/.env.example) for the complete list:
  - **Databases & Messaging:** `DB_USERNAME`, `DB_PASSWORD`, `PRODUCT_DB_URL`, `ORDER_DB_URL`, `PAYMENT_DB_URL`, `CUSTOMER_MONGODB_URI`, `NOTIFICATION_MONGODB_URI`, `KAFKA_BOOTSTRAP_SERVERS`
  - **Security:** `JWT_SECRET` (Base64 >= 256-bit), `INTERNAL_SERVICE_TOKEN` (Base64 >= 256-bit), `CORS_ALLOWED_ORIGINS` (default `http://localhost:5174`), `COOKIE_SECURE`, `ADMIN_BOOTSTRAP_EMAIL`, `ADMIN_BOOTSTRAP_PASSWORD`
  - **Payments (Test Mode):** `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `RAZORPAY_CURRENCY=INR`, `RAZORPAY_MODE=TEST`
  - **SMTP / Notifications:** `MAIL_ENABLED` (`false` locally unless MailDev/Mailpit is running), `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_ALLOW_LOCAL_TEST_DOMAINS`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS`, `CUSTOMER_SERVICE_URL`
  - **Optional Features:** `GEMINI_API_KEY`, `GEMINI_MODEL`, `BILLING_SELLER_*` (seller name/GSTIN/state metadata)
- **Frontend (`frontend/.env.local`)** — see [`frontend/.env.example`](frontend/.env.example):
  - `VITE_API_BASE_URL=http://localhost:8080`
  - `VITE_RAZORPAY_KEY_ID=<public rzp_test_* key only>` *(never place secrets or `GEMINI_API_KEY` in frontend env vars)*

---

## Running Locally on Windows

> Prerequisite tools expected on Windows: **Eclipse Temurin JDK 17**, **Apache Maven 3.9+**, **Node.js 20+**, **PostgreSQL 16**, **MongoDB 8.2** (Windows Service), and **Apache Kafka 3.9 (KRaft)**. Always back up PostgreSQL databases before schema migrations.

1. **Validate prerequisites & initialize `.env.local`:**
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\setup-env.ps1
   ```
2. **Back up PostgreSQL databases (non-destructive dump + SHA-256 checksums):**
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\backup-db.ps1
   ```
   See [`docs/BACKUP-AND-RECOVERY.md`](docs/BACKUP-AND-RECOVERY.md) for restore procedures.
3. **Run unit tests and build service JARs & frontend bundle:**
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\build-all.ps1
   ```
4. **Start infrastructure, all 8 microservices, and Vite dev server (`http://localhost:5174`):**
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\start-all.ps1 -WithFrontend
   ```
   *(Add `-WithMailDev` to capture local emails in Mailpit `:8025` or MailDev `:1080`.)*
5. **Check live service health, ports & system resources:**
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\status.ps1
   ```
6. **Safely stop microservices, Kafka, PostgreSQL & Vite (preserves MongoDB Windows service):**
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\stop-all.ps1
   ```

For container or cluster deployment manifests, see [`springboot-microservices/deployment/README-deployment.md`](springboot-microservices/deployment/README-deployment.md) and [`springboot-microservices/KUBERNETES.md`](springboot-microservices/KUBERNETES.md).

---

## Key API Gateway Routes (`http://localhost:8080`)

| Area | Endpoint Prefixes | Access |
|---|---|---|
| **Auth & Security** | `/api/v1/auth/register`, `/login`, `/refresh`, `/logout`, `/verify-email`, `/forgot-password`, `/reset-password` | Public / Cookie-validated |
| **Customer & Addresses** | `/api/v1/customers/me`, `/api/v1/customers/me/addresses/**` | Authenticated `CUSTOMER` / `ADMIN` |
| **Catalog & Engagement** | `/api/v1/products/**`, `/api/v1/categories/**`, `/api/v1/bulk-pricing/**`, `/api/v1/wishlist/**`, `/api/v1/coupons/**`, `/api/v1/restock-alerts/**` | Public read / Auth write / Admin CRUD |
| **AI Discovery & Ops** | `/api/v1/ai/search`, `/recommendations`, `/assistant`, `/admin/summary`, `/admin/generate-description` | Public search / Auth / Admin |
| **Cart, Orders & COD** | `/api/v1/cart/**`, `/api/v1/orders/**`, `/api/v1/order-lines/**`, `/api/v1/orders/cod-eligibility` | Authenticated owner / `ADMIN` |
| **Payments & Webhooks** | `/api/v1/payments/**`, `/api/v1/payments/razorpay/config`, `/order`, `/verify`, `/webhook` | Auth owner / Webhook HMAC |
| **Invoices & Returns** | `/api/v1/invoices/**`, `/api/v1/returns/**`, `/api/v1/admin/invoices/**`, `/api/v1/admin/returns/**` | Authenticated owner / `ADMIN` |
| **Admin & Notifications** | `/api/v1/notifications/**`, `/api/v1/admin/analytics`, `/export/**`, `/orders/**`, `/reviews/**`, `/audit-logs/**` | Auth owner / `ADMIN` only |

*(All internal `/actuator/env`, `/actuator/prometheus`, `/eureka/**`, stock-restoration, coupon-redemption, and internal billing endpoints are restricted behind `X-Internal-Service-Token`.)*

---

## Testing & CI Verification

- **Backend Service Unit & MockMvc Tests (run per service to keep RAM usage low):**
  ```powershell
  cd springboot-microservices\<service>
  mvn -o test "-Dtest=!*ApplicationTests"
  ```
- **Frontend Unit Tests & Production Build:**
  ```powershell
  cd frontend
  npx vitest run --no-file-parallelism
  npm run build
  ```
- **Live End-to-End API & Security Suite (against running Gateway `:8080`):**
  ```powershell
  node scripts\run-api-tests.mjs
  ```
- **Postman Collections:** Import [`springboot-microservices/postman/E-commerce-Microservices.postman_collection.json`](springboot-microservices/postman/E-commerce-Microservices.postman_collection.json) and follow [`springboot-microservices/postman/QUICK_START_FLOWS.md`](springboot-microservices/postman/QUICK_START_FLOWS.md).
- **CI Pipeline:** Automated JDK 17 Maven matrix + Node.js 20 Vitest/Vite verification configured in [`.github/workflows/ci.yml`](.github/workflows/ci.yml).

---

## Preserved Compatibility Identifiers

To protect existing database schemas, Flyway checksums, sessions, and inter-service bindings, low-level internal identifiers remain stable across upgrades:
- Java base packages (`in.pandac.*`), Maven coordinates, and Eureka service IDs (`customer-service`, `product-service`, `order-service`, `payment-service`, `notification-service`)
- PostgreSQL database names (`product`, `order`, `payment`) and MongoDB databases (`customer`, `notification`)
- Browser/cookie keys (`deskforge_refresh`, `deskforge_cart_v1`, `deskforge_theme_v1`, `deskforge_failed_images`) and seed admin alias (`admin@deskforge.local`)
