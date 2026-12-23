# V DigitaL SpacE — Master Requirements Gap Analysis

> **Audit Date:** 2026-12-23  
> **Scope:** Read-only gap analysis comparing (1) Approved Phase 3 SRS (`requirements_document.md`), (2) Live repository code & PostgreSQL metadata (read-only), (3) Latest verified `ITEM_5_AND_6_STATUS.txt` report, and (4) All 37 additional system-wide requirements supplied in this audit prompt.  
> **Safety Confirmation:** Zero application code modified, zero DB writes/SQL mutations, zero commits/pushes, zero deployments, zero secret values disclosed.  
> **Code Evidence vs. Live Verification:** Statuses marked `PASS` have **both** implementation evidence **and** automated/live verification evidence in the repository/reports. Items with code but incomplete live verification or missing sub-features are strictly marked `PARTIAL` or `NOT VERIFIED`.

---

## 1. Executive Summary

- **Core Approved SRS (`FR-AUTH`, `FR-CAT`, `FR-ENG`, `FR-CART`, `FR-ORD`, `FR-PAY`, `FR-NOTIF`, `FR-AI`, `FR-ADM`, plus persistent DB cart Item 6):** Strongly implemented and verified across `181` backend unit tests (`47` test files), `41/41` frontend Vitest tests (`13` files), `25/25` live API security checks, `6/6` live Cart API checks, `12/12` + `11/11` real headless Google Chrome E2E checks, and SHA-256 verified PostgreSQL backups (`product=697`, `customer_order=49`, `payment=54`, `invoice=3`, `credit_note=3`, `shopping_cart=6`).
- **Additional System-Wide Requirements (`37` enterprise/production bullets):** **Majority are genuinely `MISSING` or `PARTIAL`** because they go beyond the original local-Windows MVP/enterprise showcase SRS (`requirements_document.md`). That is expected — the project is **portfolio/staging-ready**, **not yet real-money production-ready**.
- **Top 3 Structural Findings Discovered by Direct Code Inspection:**
  1. **Media Gap:** Although all **12/12 top-level "Shop by Category" banners** are real local `16:10` JPEGs, **288 of 696 active product rows (41.4%)** in PostgreSQL still point to `.svg` placeholders across 10 categories (`Accessories: 48`, `Computer Components: 42`, `Storage & Backup: 33`, `Networking: 28`, `Gaming: 27`, `Printers & Office Equipment: 25`, `Cables & Connectivity: 25`, `Displays: 25`, `Computers: 18`, `Mobile & Tablets: 17`).
  2. **CI Path Mismatch:** `ci.yml` lives at `springboot-microservices\.github\workflows\ci.yml` rather than the monorepo root `.github\workflows\ci.yml`, so GitHub Actions will **not** trigger automatically on a monorepo push.
  3. **Production Compliance Gaps:** Missing Forgot/Reset Password, Email Verification, real seller GSTIN/HSN + dynamic inter-state GST detection, Razorpay Live onboarding + IPv4 allowlist fix (`Order #2254` `Access Denied`), `@Scheduled` pending-payment reconciliation job, HTTPS security headers (`HSTS`, `CSP`, `X-Frame-Options`, `X-Content-Type-Options`), Legal/Policy pages, and off-machine MongoDB/PostgreSQL backups.

---

## 2. Exact Status Counts (Matrix Totals — 60 Tracked Requirements)

*Counts verified programmatically directly from Section 3 (`SRS`: 23 rows, `Extra`: 37 rows).*

| Status | Approved SRS (`23`) | Extra Requirements (`37`) | Total (`60`) |
| :--- | :---: | :---: | :---: |
| **PASS** | 16 | 0 | **16** |
| **PARTIAL** | 5 | 12 | **17** |
| **MISSING** | 0 | 23 | **23** |
| **NOT VERIFIED** | 1 | 1 | **2** |
| **DEFERRED** | 1 | 1 | **2** |
| **Total** | **23** | **37** | **60** |

> *Note:* Exact counts are cross-checked against the table rows below (`16 + 17 + 23 + 2 + 2 = 60`).

---

## 3. Master Requirements Matrix

*Legend:* `SRS` = Approved `requirements_document.md` (+ approved Roadmap Items 1–6) | `Extra` = Additional system-wide requirement supplied in this audit.

### A. Original Approved SRS & Baseline Items (`23` rows)

| ID | Requirement | Source | Status | Evidence (Code / Tests / Reports) | Gap | Priority | Dependencies | Recommended Phase |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| SRS-01 | Registration, login, logout, BCrypt, JWT in-memory + rotating `HttpOnly` refresh cookie + Origin check | SRS `FR-AUTH-01..03`, `Sec 19.1` | **PASS** | `customer/.../auth/AuthController.java`, `AuthService.java`, `JwtService.java`, `RefreshToken.java`; `frontend/src/context/AuthContext.jsx`; `authAndApi.test.jsx`; `run-api-tests.mjs` (`401` on missing/invalid/expired JWT) | No email verification or password reset (tracked as `EXT-01`, `EXT-02`) | P0 | None | Complete |
| SRS-02 | Configurable Admin bootstrap (no hardcoded `admin/admin`), RBAC & customer profile update (`lastname`, unique email) | SRS `FR-AUTH-04..06` | **PASS** | `customer/.../auth/AdminBootstrapRunner.java`, `Customer.java` (`@Indexed(unique=true)`), `CustomerController.java` (`/me`); `gateway/.../JwtAuthRbacGlobalFilter.java`; `run-api-tests.mjs` (`401/403`) | Only 2 roles (`CUSTOMER`, `ADMIN`); sub-roles tracked in `EXT-32` | P0 | None | Complete |
| SRS-03 | Public catalog search, category/subcategory hierarchy, brand, price, stock filter, sort, server-side pagination & low-stock alerts | SRS `FR-CAT-01..04` | **PASS** | `product/.../ProductController.java`, `ProductService.java` (`Specification`), `CategoryController.java`; `V4`–`V7` Flyway; `catalogV5.test.jsx`; `run-api-tests.mjs` (`696` active, `101` categories) | Legacy `.svg` product rows tracked in `EXT-06` | P0 | None | Complete |
| SRS-04 | Wishlist, product reviews (1–5 stars, moderation), coupons (`PERCENTAGE`/`FIXED`, server-side validation) | SRS `FR-ENG-01..05` | **PASS** | `product/.../wishlist/*`, `review/*`, `coupon/*`; `V3__catalog_engagement.sql`; `run-api-tests.mjs` (coupons `404` invalid, reviews `200`, admin reviews `200`); `WishlistPage.jsx` | None in SRS scope | P1 | None | Complete |
| SRS-05 | Persistent DB-backed cart (PostgreSQL) + guest `localStorage` cart + login merge + logout isolation + Save for Later | SRS `FR-CART-01..04` + Item 6 | **PASS** | `order/.../cart/*`, `V6__persistent_cart.sql`, `gateway-service.yml` (`/api/v1/cart/**`); `StoreContext.jsx`, `CartDrawer.jsx`, `CartPage.jsx`; `CartServiceTest` (`8/8`), `CartControllerMockMvcTest` (`4/4`), `persistentCart.test.jsx` (`4/4`), live Cart API (`6/6`), Chrome E2E (`12/12`) | Mid-cart JVM restart test not executed separately (DB persistence verified via `psql` + wiped `localStorage` reload) | P0 | `order-service`, `product-service`, Gateway | Complete |
| SRS-06 | Authoritative server-side checkout totals, `Idempotency-Key`, order lifecycle & cancellation with stock restore | SRS `FR-ORD-01..03, 05..06` | **PASS** | `order/.../order/OrderService.java`, `OrderController.java`, `OrderStatus.java`, `V1`–`V4`; `OrderServiceM4Test`, `OrderControllerMockMvcTest`, `OrderRazorpayRefundTest` (`48/48` order tests) | Live mutating order E2E skipped to protect live records | P0 | `product-service`, `payment-service` | Complete |
| SRS-07 | Saga stock-restore compensation on payment decline/timeout & Resilience4j + OpenFeign unification | SRS `FR-ORD-04`, `Sec 4` | **PASS** | `order/.../order/DownstreamOrderGateway.java`, `OrderService.java`; `product/.../StockMovementLedger.java`; `order-service.yml` (`resilience4j`); `OrderServiceM4Test` | No live fault-injection chaos test (`EXT-27`) | P0 | OpenFeign, Resilience4j | Complete |
| SRS-08 | Pluggable `PaymentProvider` + Razorpay Test Mode SDK + HMAC verify + webhook secret + idempotent refunds + global status fix | SRS `FR-PAY-01..04` + Items 1 & 4 | **PARTIAL** | `payment/.../PaymentService.java`, `RazorpayService.java`, `OfficialRazorpayGateway.java`, `RazorpayWebhookEvent.java`, `V1`–`V4`; `Payment` unit (`45/45`); `run-api-tests.mjs` (config INR/TEST, webhook `400/401`, Order `#454` consistent) | Earlier live Order `#2254` hit Razorpay `BAD_REQUEST_ERROR: Access Denied` (IPv4/IP allowlist); live mutating Razorpay payment/refund E2E not re-run | P0 | Razorpay Dashboard IP allowlist | Immediate Ops Check |
| SRS-09 | GST Invoice & Credit Note generation + PDF downloads (customer & admin) | Roadmap Item 3 (SRS `Could Have` promoted) | **PASS** | `order/.../invoice/*`, `V5__invoice_and_credit_note.sql`; `InvoiceBillingTest` (`8/8`); `run-api-tests.mjs` (`#406` PDFs `200`, unpaid `#453` `400`); `invoices.test.jsx` | Seller GSTIN/HSN blank & static `defaultSupplyType` tracked in `EXT-19`, `EXT-20` | P1 | `order-service`, `BillingProperties` | Complete (config pending for prod) |
| SRS-10 | In-app Notification Center, `@EnableAsync`, Kafka retries + DLQ, recipient `.test`/`.example` guard | SRS `FR-NOTIF-01..05` | **PASS** | `notification/.../NotificationController.java`, `KafkaNotificationConfig.java`, `EmailService.java`, `EmailAddressValidator.java`; `Notification` unit (`22/22`) + `NotificationApplicationTests` (`1/1`); `60` live notifications | Live SMTP via MailDev/Mailpit unverified (`MAIL_ENABLED=false` safe default) | P1 | Kafka KRaft, MongoDB | Complete (optional SMTP) |
| SRS-11 | Full AI Suite (Assistant, NL Search, Recommendations, Admin Summary, Description Generator) w/ Gemini + deterministic fallback | SRS `FR-AI-01..06` | **PASS** | `product/.../ai/*` (`GeminiAiProvider.java`, `DeterministicAiProvider.java`); `run-api-tests.mjs` (`mode=gemini`, matched `7`); Chrome Admin screenshot (`Mode: gemini` live summary) | No automated chaos test simulating Gemini `429`/timeout live | P1 | `GEMINI_API_KEY` env var | Complete |
| SRS-12 | Admin Dashboard KPIs, Recharts graphs, CRUD tabs, review moderation, CSV exports & immutable Audit Log | SRS `FR-ADM-01..05` | **PASS** | `frontend/src/pages/AdminDashboardPage.jsx`; `order/.../admin/AdminOpsController.java`; `customer/.../audit/*`; `run-api-tests.mjs` (`orders.csv`, `inventory.csv`); Chrome E2E `06-admin-dashboard.png` (`2` Recharts, AI summary, Invoices, Audit) | Bundle chunk `518.90 kB` tracked in `EXT-35` | P1 | `order-service`, `customer-service`, `product-service` | Complete |
| SRS-13 | Light/Dark mode + responsive Desktop (`1440px`), Tablet (`768px`), Mobile (`390px`) storefront (Gadget Hub/Setup Builder removed) | SRS `Q9-B`, UI updates | **PASS** | `frontend/src/components/Navbar.jsx` (fixed overlap), `HomePage.jsx`, `ProductCard.jsx`, `CartPage.jsx`, `AccountPage.jsx`; Chrome E2E (`01`/`02`/`06`/`07`/`08`, `0` overflow, `0` console/page errors) | No formal WCAG AA audit (`EXT-33`) | P1 | None | Complete |
| SRS-14 | Env-only secrets, explicit CORS (no `*`), Gateway rate limiting (`429`), direct port lockdown (`401`), blocked infra/internal routes | SRS `Sec 19.1` | **PASS** | `gateway/.../JwtAuthRbacGlobalFilter.java`, `RateLimitGlobalFilter.java`; `InternalServiceAuthFilter.java`; `.env.local` (git-ignored); `run-api-tests.mjs` (`401/403/404` checks) | Rate limiter is in-memory (`EXT-25`), no HSTS/CSP (`EXT-23`), no JWT key rotation (`EXT-24`) | P0 | None | Complete (hardening in prod) |
| SRS-15 | Unified error JSON + `X-Correlation-Id` propagation + `404` on missing product | SRS `Sec 19.2` | **PASS** | `GlobalExceptionHandler.java` in all services; `CorrelationIdFilter.java`; `run-api-tests.mjs` (`404` + echoed `X-Correlation-Id`) | None | P0 | None | Complete |
| SRS-16 | Flyway `ddl-auto: validate` + non-destructive pre-migration PostgreSQL backups (`E:\postgres-backups\`) | SRS `Sec 4, 18` | **PASS** | `scripts/backup-db.ps1`; `E:\postgres-backups\20261223-180451\` (before) & `20261223-182429\` (after) w/ SHA-256; `order` `V1–V6`, `product` `V1–V7`, `payment` `V1–V4` | Local disk only; no automated off-machine schedule (`EXT-29`) | P0 | PostgreSQL 16 | Complete (off-machine in prod) |
| SRS-17 | Prometheus metrics & Zipkin tracing toggles + structured logs | SRS `Sec 4, 17` | **PARTIAL** | `config-server/.../application.yml` (`PROMETHEUS_ENABLED=true`, `ZIPKIN_ENABLED=false`) + all 5 service YMLs expose `prometheus` (blocked at Gateway `404`) | No running Prometheus server, Grafana dashboards, Zipkin server, or centralized log aggregation (`EXT-30`) | P2 | Observability stack | Ops Phase |
| SRS-18 | Windows-first PowerShell scripts (`setup-env`, `backup-db`, `build-all`, `start-all`, `stop-all`, `status`) | SRS `Sec 15` | **PASS** | `scripts/*.ps1` (6 scripts), verified live `start-all.ps1 -WithFrontend`, `status.ps1`, `stop-all.ps1`, `backup-db.ps1`, `build-all.ps1 -Services config-server,order` | None | P0 | Windows PowerShell, `E:\` layout | Complete |
| SRS-19 | Automated JUnit 5/Mockito (`!ApplicationTests`) + Vitest/RTL + Vite build + Live API runner + Chrome E2E | SRS `Sec 14, 19.8` + Item 5 | **PARTIAL** | `47` backend test files (`181` tests passed across 8 services); `13` frontend test files (`41/41` Vitest); `vite build --emptyOutDir=false` (`2227` modules); `25/25` API + `6/6` Cart API + `12/12` & `11/11` Chrome E2E | Plain `npm run build` hits OneDrive `EPERM` deleting `dist/images`; `7/8` standalone `*ApplicationTests` not run against live DBs | P1 | Host RAM / OneDrive | Minor cleanup |
| SRS-20 | Standalone `*ApplicationTests` (`7/8` remaining services) | SRS `Sec 14` | **NOT VERIFIED** | `NotificationApplicationTests` passed `1/1`; remaining 7 excluded via `-Dtest=!*ApplicationTests` to protect live DBs and `7.4 GB` RAM (all 8 JARs booted live `HTTP 200`) | Needs isolated test DB / H2 / staging env to run all 8 cleanly | P2 | Dedicated test DBs / RAM | Stabilization |
| SRS-21 | Postman regression suite (`DeskForge-ECommerce.postman_collection.json`) | SRS `Sec 14` | **PARTIAL** | `postman/DeskForge-ECommerce.postman_collection.json` & `DeskForge-Local.postman_environment.json` exist | `newman` CLI not executed; live regression ran via `scripts/run-api-tests.mjs` (`25/25`) instead; Item 6 `/api/v1/cart` requests not yet added to Postman | P2 | `newman` (optional) | Stabilization |
| SRS-22 | GitHub Actions CI workflow | SRS `Sec 14, 19.8` | **PARTIAL** | `springboot-microservices\.github\workflows\ci.yml` (`69` lines, JDK 17 matrix + Node 20 frontend job) | Located under `springboot-microservices/` instead of repo root `.github/workflows/ci.yml`; latest `49` modified / `356` untracked files not pushed, so hosted CI has NOT executed | P1 | GitHub push & path move | Immediate CI Fix |
| SRS-23 | Docker & Cloud Deployment (Dockerfiles, Compose, K8s/cloud) | SRS `Q11-A` / Item 7 | **DEFERRED** | `8` backend `Dockerfile`s + `deployment/docker-compose.infra.yml` & `docker-compose.services.yml` exist (legacy); no `frontend/Dockerfile` | Intentionally deferred; compose files not updated/tested for V DigitaL SpacE env vars, `INTERNAL_SERVICE_TOKEN`, Razorpay, or HTTPS | P2 | Explicit approval | Phase D (Deployment) |

---

### B. Additional System-Wide Requirements (`37` rows)

#### Customer Account & Identity (`5` rows)
| ID | Requirement | Source | Status | Evidence | Gap | Priority | Dependencies | Recommended Phase |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EXT-01 | Forgot Password / Reset Password | Extra | **MISSING** | Keyword scan across `customer/` & `frontend/src/` found zero reset endpoints, tokens, or UI pages | Need reset-token collection (hashed, expiring), rate-limited request/confirm APIs, email template, and React UI | P1 | SMTP (`EXT-28` / `MAIL_ENABLED`), `customer-service`, `notification-service` | Phase A (Core UX & Auth) |
| EXT-02 | Registration Email Verification | Extra | **MISSING** | `Customer.java` has no `emailVerified` field; `AuthController.java` issues active JWT immediately on `/register` | Need verification token, `emailVerified` flag (default existing users `true`!), resend endpoint, and gating rules | P1 | SMTP sender domain (`EXT-17`), `customer-service` | Phase A (Core UX & Auth) |
| EXT-03 | Multiple Saved Shipping Addresses | Extra | **MISSING** | `Customer.java` stores single `private Address address;`; checkout allows only single inline override | Need `addresses[]` list with default flag, label (`Home`/`Work`), CRUD endpoints, and checkout selector | P2 | `customer-service`, `AccountPage.jsx`, `CartPage.jsx` | Phase B (Commerce Depth) |
| EXT-04 | Optional Google OAuth2 Sign-In | Extra (SRS `Could Have`) | **MISSING** | Zero OAuth2 client config/dependencies in `customer` or `frontend` | Need Google Cloud OAuth client ID/secret, ID-token verification endpoint, account-linking rules, and UI button | P3 | Google Cloud credentials, HTTPS redirect URI | Phase E (Optional Growth) |
| EXT-05 | Account Deletion / Data Export (GDPR/DPDP) | Extra | **MISSING** | `CustomerController.java` only has Admin `DELETE /customers/{id}`; no `/customers/me` delete or export | Need self-service JSON/ZIP export (profile, orders, invoices, cart, reviews) and anonymize/soft-delete flow preserving legal tax invoices | P2 | `customer`, `order`, `product`, `notification` | Phase C (Compliance & Hardening) |

#### Catalog & Media (`4` rows)
| ID | Requirement | Source | Status | Evidence | Gap | Priority | Dependencies | Recommended Phase |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EXT-06 | Real photos for remaining legacy SKUs | Extra | **PARTIAL** | All `12/12` top-level category banners are real `800×500` JPEGs (`LOCAL_RASTER=399`, `OTHER=9`); **live `psql` shows `288` active products still use `.svg` placeholders** across 10 categories (`Accessories: 48`, `Computer Components: 42`, `Storage & Backup: 33`, `Networking: 28`, etc.) | Replace remaining `288` `.svg` product rows with verified real local JPEGs + update DB via additive migration | P1 | Image sourcing / quota reset | Phase A (Visual Quality) |
| EXT-07 | Product variants (size/color/storage/capacity) | Extra | **MISSING** | `Product.java` is flat (1 SKU per product row; no parent-child `product_variant` table) | Need `product_variant` entity, SKU/price/stock per variant, selector UI, cart/order line `variantId` support | P3 | `product-service`, `order-service` (`cart`, `order_line`) | Phase E (Optional Growth) |
| EXT-08 | S3 / Cloudflare R2 / Cloudinary media storage | Extra | **MISSING** | Images served statically from `frontend/public/images/` (`399` product JPGs + `12` category JPGs + `69` SVGs) | Need object-storage upload adapter, Admin upload UI, CDN URLs, signed upload security, and fallback handling | P2 | Cloud account & credentials | Phase D (Deployment) |
| EXT-09 | PostgreSQL Full-Text Search tuning or Meilisearch/OpenSearch | Extra | **MISSING** | `ProductService.java` lines 343–350 use JPA `Specification` with `LOWER(col) LIKE '%term%'` (no `tsvector`/GIN index, no Meilisearch/OpenSearch) | Add PostgreSQL `tsvector` + GIN index + ranking (zero new RAM cost!) before considering Meilisearch/OpenSearch | P2 | Additive Flyway `V8` on `product` DB | Phase B (Commerce Depth) |

#### Checkout & Fulfillment (`6` rows)
| ID | Requirement | Source | Status | Evidence | Gap | Priority | Dependencies | Recommended Phase |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EXT-10 | Returns / Replacements / Exchange workflow | Extra | **MISSING** | `OrderStatus.java` covers pre-shipment `CANCELLED` only; no `return_request` table, RMA states, or post-delivery return UI | Need `return_request` entity (reason, photos, pickup, QC, refund/exchange choice), Admin approval workflow, and restock/credit-note hooks | P1 | `order-service`, `payment-service`, `invoice` | Phase B (Commerce Depth) |
| EXT-11 | Live courier integration, dynamic rates, labels & tracking | Extra | **PARTIAL** | `ProductDetailPage.jsx` has a 6-digit Indian PIN estimator (local zone heuristic, `vds_pincode_v1`, clearly labeled "estimated dispatch schedule") | No Shiprocket/Delhivery/BlueDart API, live serviceability, shipping fee calculation, AWB label PDF, or tracking webhook | P2 | Courier API account, `order-service` | Phase D (Operations) |
| EXT-12 | Invoice / Credit Note PDF email attachments | Extra | **MISSING** | `EmailService.java` has `0` `addAttachment`/`ByteArrayResource` calls; HTML templates only | Need `order-service` PDF bytes or signed download link passed/fetched for confirmation & refund emails | P2 | `notification-service`, `order-service` (`InvoicePdfRenderer`), SMTP | Phase B (Commerce Depth) |
| EXT-13 | Server-side restock notification | Extra | **PARTIAL** | `StoreContext.jsx` has `restockWatchIds` (`localStorage` `vds_restock_alerts_v1`) + `ProductDetailPage.jsx` Stock Alert toggle | Watchlist is browser-only; no DB table, no Kafka `product.restocked` event, and no email/in-app alert when stock rises above `0` | P2 | `product-service`, Kafka, `notification-service` | Phase B (Commerce Depth) |
| EXT-14 | Gift cards / wallet / store credit | Extra | **MISSING** | Zero wallet/gift-card entities, endpoints, or checkout tender options | Need immutable double-entry ledger, expiry/redemption rules, partial-payment split with Razorpay, and refund-to-wallet option | P3 | `payment-service`, `order-service`, accounting rules | Phase E (Optional Growth) |
| EXT-15 | Actual bulk pricing rules | Extra | **PARTIAL** | `ProductDetailPage.jsx` offers quick quantity selector pills (`1x`, `5x`, `10x`, `25x` labeled "Bulk / Office Order Quote") | Pure UI quantity preset — **no** server-side tier discount pricing table or automatic bulk discount calculation at checkout | P2 | `product-service`, `order-service` (`CartService`, `OrderService`) | Phase B (Commerce Depth) |

#### Payments & Compliance (`7` rows)
| ID | Requirement | Source | Status | Evidence | Gap | Priority | Dependencies | Recommended Phase |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EXT-16 | Razorpay Live onboarding | Extra | **MISSING** | `.env.local` runs `RAZORPAY_MODE=TEST` (`INR`) only; no live KYC keys or live smoke verification | Complete Razorpay KYC/live keys in secret manager, set `RAZORPAY_MODE=LIVE` only in prod, test ₹1 live settlement + refund | P0 (for prod) | Business entity, KYC, HTTPS domain | Phase D (Prod Launch) |
| EXT-17 | HTTPS webhook + IP allowlist correction | Extra | **PARTIAL** | Webhook HMAC endpoint (`RAZORPAY_WEBHOOK_SECRET`, fail-closed) verified locally (`400/401`); **no public HTTPS tunnel/URL configured**; earlier Order `#2254` hit `BAD_REQUEST_ERROR: Access Denied` (IPv4/IP allowlist) | Fix Razorpay Dashboard IP allowlist / IPv4 egress, deploy public HTTPS webhook URL, and verify live delivery receipt | P0 | Razorpay Dashboard + public HTTPS | Immediate / Phase D |
| EXT-18 | Pending-payment reconciliation job | Extra | **PARTIAL** | `PaymentService.java` implements **on-demand refund reconciliation** (`reconcileVanishedPendingRefund`, lines 258–415); **`@Scheduled` scan found 0 automated jobs** | Add scheduled, locked idempotent job checking stale `PENDING`/`REFUND_PENDING` orders against Razorpay Orders/Payments/Refunds APIs | P1 | `payment-service`, `order-service`, ShedLock/DB lock | Phase C (Compliance & Hardening) |
| EXT-19 | Verified GST seller configuration & per-product HSN | Extra | **MISSING** | `BillingProperties.java` intentionally defaults `sellerGstin`, `sellerAddress`, `sellerState`, `sellerStateCode`, `sellerEmail` to `""`; `invoice_line.hsn_code` exists nullable, no HSN on `Product` | Supply real registered GSTIN, legal address, state code, and HSN code mapping per product/category (never fabricate) | P0 (for India prod) | Business tax registration | Phase D (Prod Launch) |
| EXT-20 | Dynamic CGST/SGST vs. IGST resolution | Extra | **PARTIAL** | `GstCalculator.java` accurately computes both `INTRA_STATE` (`CGST+SGST`) and `INTER_STATE` (`IGST`) with zero rounding drift | Currently driven by static `app.billing.default-supply-type` (`INTRA_STATE`) instead of comparing verified customer billing/shipping state code against `sellerStateCode` | P1 (for India prod) | `EXT-19`, structured Indian `stateCode` on address | Phase C (Compliance & Hardening) |
| EXT-21 | Cash on Delivery (COD) with restrictions | Extra | **MISSING** | `PaymentMethod.java` (`order` & `payment`) only has `PAYPAL`, `CREDIT_CARD`, `VISA`, `MASTER_CARD`, `BITCOIN`, `RAZORPAY` | Add `COD` enum, PIN-code eligibility, min/max cart value cap, OTP/confirmation, and courier remittance tracking | P2 | `EXT-11` (courier), `order-service`, `payment-service` | Phase B (Commerce Depth) |
| EXT-22 | Legal & Trust pages (Terms, Privacy, Refund, Shipping, Support) | Extra | **MISSING** | `App.jsx` has zero routes for `/privacy`, `/terms`, `/refund-policy`, `/shipping-policy`, `/contact` | Add responsive legal/policy routes linked in `Footer.jsx` and checkout (required for Razorpay Live KYC approval!) | P0 (for prod) | Business-approved legal copy | Phase A (Quick Win) / Prod Gate |

#### Security & Reliability (`5` rows)
| ID | Requirement | Source | Status | Evidence | Gap | Priority | Dependencies | Recommended Phase |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EXT-23 | HTTPS/TLS, HSTS, CSP & security response headers | Extra | **MISSING** | Keyword check on `gateway/.../*.java` and `AuthController.java` found **zero** `Strict-Transport-Security`, `Content-Security-Policy`, `X-Frame-Options`, `X-Content-Type-Options`; `COOKIE_SECURE` defaults false locally | Terminate TLS at reverse proxy/load balancer, enforce `COOKIE_SECURE=true`, inject HSTS/CSP/X-Content-Type-Options/X-Frame-Options/Referrer-Policy at Gateway | P0 (for prod) | Domain + TLS cert (Phase D) | Phase C / Phase D |
| EXT-24 | JWT key rotation & secrets manager | Extra | **MISSING** | Single static `JWT_SECRET` loaded from local `.env.local` (git-ignored); no `kid` header / JWKS rotation / Vault / AWS Secrets Manager | Add `kid`-keyed multi-secret verification (zero-downtime rotation) + cloud secret manager integration | P1 (for prod) | Cloud hosting / Vault | Phase C (Compliance & Hardening) |
| EXT-25 | Redis-backed distributed rate limiting | Extra | **MISSING** | `RateLimitGlobalFilter.java` uses in-memory `ConcurrentHashMap<String, Bucket>` (works cleanly on 1 instance, resets on restart) | Replace with Spring Cloud Gateway Redis `RequestRateLimiter` when scaling to `>= 2` gateway replicas | P2 | Redis cluster (Docker/Cloud) | Phase D (Deployment) |
| EXT-26 | OWASP / dependency vulnerability scanning | Extra | **MISSING** | No `dependency-check-maven`, Trivy, CodeQL, Snyk, or `npm audit` step in `ci.yml` or `pom.xml` | Add `npm audit --audit-level=high`, OWASP Dependency-Check/Trivy, and secret-scanning (Gitleaks) to root CI | P1 | Root `.github/workflows/ci.yml` (`SRS-22`) | Phase C (Compliance & Hardening) |
| EXT-27 | Load, stress & chaos testing | Extra | **MISSING** | Zero `k6`, `JMeter`, `Gatling`, or Toxiproxy scripts in repository | Write `k6` scripts for catalog browsing, cart contention, and checkout stock overselling (`50–200` VUs) against staging | P2 | Staging env (never run against live prod DB) | Phase D (Prod Readiness) |

#### Operations (`5` rows)
| ID | Requirement | Source | Status | Evidence | Gap | Priority | Dependencies | Recommended Phase |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EXT-28 | Docker & cloud deployment | Extra (Duplicate of `SRS-23` / Item 7) | **DEFERRED** | `8` backend `Dockerfile`s + `deployment/docker-compose.*.yml` exist; no `frontend/Dockerfile` | Explicitly deferred by user; update compose files for V DigitaL SpacE env wiring, add `frontend/Dockerfile` + Nginx reverse proxy | P2 | Cloud account & explicit approval | Phase D (Deployment) |
| EXT-29 | Off-machine PostgreSQL + MongoDB backups & restore drills | Extra | **PARTIAL** | `scripts/backup-db.ps1` creates local SHA-256 `pg_dump` backups on `E:\postgres-backups\` (optional `-IncludeMongo` if `mongodump` installed) | No `mongodump` installed, no automated daily Task Scheduler/cron, no off-machine S3/encrypted copy, and **no documented/tested restore drill** | P1 (for prod) | MongoDB Database Tools + cloud bucket | Phase C / Phase D |
| EXT-30 | Prometheus, Grafana, Zipkin & centralized logs | Extra (Extends `SRS-17`) | **PARTIAL** | Actuator `prometheus` endpoints + Zipkin toggle (`ZIPKIN_ENABLED=false`) + structured `correlationId` logs configured across services | No Prometheus scraper, Grafana dashboards/alerting, running Zipkin server, or Loki/ELK centralized log shipper | P2 | Docker/Cloud RAM headroom | Phase D (Deployment) |
| EXT-31 | CI/CD & staging environment | Extra (Extends `SRS-22`) | **PARTIAL** | `springboot-microservices\.github\workflows\ci.yml` covers JDK 17 matrix + Node 20 frontend tests/build | Move workflow to monorepo root `.github/workflows/ci.yml`, add CD deploy stage, and create isolated staging env/DBs | P1 | GitHub repo push + hosting | Phase C / Phase D |
| EXT-32 | Support tickets, bulk CSV import & `SUPPORT`/`WAREHOUSE`/`SUPER_ADMIN` RBAC | Extra | **MISSING** | `Role.java` only has `CUSTOMER`, `ADMIN`; Admin supports CSV **export** (`orders.csv`, `inventory.csv`), **not** bulk import or support ticketing | Add granular RBAC roles + gateway matrix, bulk CSV product import w/ dry-run validation, and support ticket entity/UI | P3 | `customer-service`, `gateway`, `product-service`, `AdminDashboardPage.jsx` | Phase E (Optional Growth) |

#### Frontend (`5` rows)
| ID | Requirement | Source | Status | Evidence | Gap | Priority | Dependencies | Recommended Phase |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EXT-33 | WCAG AA accessibility audit | Extra | **NOT VERIFIED** | Focus rings (`:focus-visible`), `aria-label`s, and `prefers-reduced-motion` exist in `index.css` / components | No automated `axe-core` / Lighthouse accessibility audit, screen-reader verification, or modal focus-trap verification | P2 | Chrome/Playwright + `axe-core` | Phase A (Quick Win) |
| EXT-34 | SEO & social sharing (dynamic meta, sitemap, robots, Open Graph, JSON-LD) | Extra | **MISSING** | `frontend/index.html` has static `<title>` and `<meta name="description">`; `frontend/public/` has no `robots.txt` or `sitemap.xml`; no Open Graph / `application/ld+json` Product schema | Add `robots.txt`, dynamic sitemap, per-product `<title>`/OG meta tags, and JSON-LD `Product` structured data (or SSR/prerender for crawlers) | P2 | Public domain URL | Phase D / Phase E |
| EXT-35 | Bundle code splitting (`< 500 kB` chunks) | Extra | **PARTIAL** | `AdminDashboardPage` is lazy-loaded via `React.lazy`, yet Vite warns `AdminDashboardPage` chunk is `518.90 kB` (main bundle `480.47 kB`) | Add `build.rollupOptions.output.manualChunks` in `vite.config.js` to split `recharts`, `react-router`, and `lucide-react` cleanly | P3 | `frontend/vite.config.js` | Phase A (Quick Win) |
| EXT-36 | Multi-language / multi-currency (i18n) | Extra | **MISSING** | UI strings hardcoded English; currency hardcoded `INR` (`₹`) across storefront and Razorpay config | Only needed if expanding outside India — would require `i18next` message catalogs, locale formatting, and FX pricing rules | P3 | Business expansion decision | Phase E (If Needed) |
| EXT-37 | React `act(...)` test warning cleanup | Extra | **PARTIAL** | All `41/41` Vitest tests pass cleanly | `HomePage` (`stockSpecialFeatures.test.jsx`) and `CartPage` (`razorpayCheckout.test.jsx`) emit non-fatal React `act(...)` warnings during async mock resolves | P3 | Test mocks / `waitFor` | Phase A (Quick Win) |

---

## 4. Duplicate / Overlapping Requirements Identified

| Extra Requirement | Overlaps With Existing SRS / Code | Clarification |
| :--- | :--- | :--- |
| `EXT-28` Docker & Cloud Deployment | `SRS-23` / Roadmap Item 7 (`Q11-A`) | Exact duplicate of deferred Item 7 (`8` legacy `Dockerfile`s + compose YAML already present on disk). |
| `EXT-31` CI/CD | `SRS-22` (M8 `ci.yml`) | CI already drafted at `springboot-microservices\.github\workflows\ci.yml`; only root path move + CD + staging remain new. |
| `EXT-30` Prometheus/Zipkin/Logs | `SRS-17` (M1 Observability) | Service-side metrics/tracing endpoints & `correlationId` already exist; only collector servers & Grafana UI are new. |
| `EXT-17` HTTPS Webhook + IP Allowlist | `SRS-08` (Items 1 & 4) | Local HMAC signature validation & dedup already pass; only public HTTPS ingress + Razorpay IPv4 allowlist remain open. |
| `EXT-18` Pending-Payment Reconciliation | `SRS-08` (refund reconciliation) | Refund reconciliation exists on-demand; **scheduled** pending-payment reconciliation is the missing delta. |
| `EXT-20` Dynamic CGST/SGST vs. IGST | `SRS-09` (Item 3 `GstCalculator`) | Math for both `INTRA_STATE` and `INTER_STATE` already passes unit tests; only **automatic state-code comparison** is missing. |
| `EXT-06` Real Photos for Legacy SKUs | `SRS-03` (V6/V7 Image QA) | All `327` V7 products and all `12` category banners are real JPEGs; `288` older non-V7 active rows remain `.svg`. |
| `EXT-08` S3 / R2 / Cloudinary | `SRS-03` (`imageUrl` field) | DB already stores flexible `imageUrl` strings, so switching to CDN URLs needs no breaking schema change. |
| `EXT-13` Restock Alerts | `StoreContext.jsx` `restockWatchIds` | UI toggle & `localStorage` persistence already exist; backend DB table + Kafka email dispatch are the delta. |
| `EXT-15` Bulk Pricing | `ProductDetailPage.jsx` `1x/5x/10x/25x` | Quantity preset buttons exist; actual backend tiered discount math is missing. |
| `EXT-11` Live Courier & PIN Check | `ProductDetailPage.jsx` PIN estimator | Zone-based estimate exists; live courier API integration is missing. |

---

## 5. Critical Security & Compliance Gaps (Must Close Before Real-Money Production)

1. **Razorpay Live Access & IP Allowlist (`EXT-16`, `EXT-17`):** Order `#2254` hit `BAD_REQUEST_ERROR: Access Denied` in Test Mode; live keys, IPv4 egress allowlisting, and public HTTPS webhook URLs must be resolved and smoke-tested before accepting real payments.
2. **Seller GSTIN, HSN & Dynamic Tax Split (`EXT-19`, `EXT-20`):** Currently blank/static (`INTRA_STATE`). Issuing real Indian GST invoices without registered GSTIN/state/HSN is non-compliant.
3. **Legal & Trust Pages (`EXT-22`):** Razorpay Live KYC requires publicly reachable Terms, Privacy, Refund/Cancellation, Shipping, and Contact pages.
4. **TLS, Security Headers & Secret Management (`EXT-23`, `EXT-24`):** Local HTTP + `COOKIE_SECURE=false` + static `.env.local` `JWT_SECRET` are safe for localhost only; production requires HTTPS, HSTS, CSP, `X-Frame-Options`, `X-Content-Type-Options`, `COOKIE_SECURE=true`, and key rotation (`kid`).
5. **Automated Pending-Payment Reconciliation (`EXT-18`):** Prevents silent drift if a customer pays inside Razorpay Checkout and closes the tab before `/verify` completes and the webhook retries exhaust.
6. **CI/CD Path & Supply-Chain Scanning (`SRS-22`, `EXT-26`):** `ci.yml` will not run automatically until moved to monorepo root `.github/workflows/ci.yml`, and no OWASP/`npm audit`/secret-scan gate is wired yet.
7. **Backup Resilience (`EXT-29`):** Local `E:\postgres-backups\` backups are great, but single-disk backups with no MongoDB `mongodump` or restore drill expose data to drive failure.
8. **Auth Lifecycle (`EXT-01`, `EXT-02`):** No Forgot/Reset Password or Email Verification leaves real customers locked out if they forget credentials.

---

## 6. Recommended Implementation Roadmap

| Phase | Goal | Included Requirements | Rationale |
| :--- | :--- | :--- | :--- |
| **Phase A — Quick Wins & Storefront Quality** *(Low risk, high impact, zero new infra)* | Make the existing app crisp, compliant in UI, and CI-active | `SRS-22` (move `ci.yml` to root), `EXT-06` (replace remaining `288` `.svg` SKUs — start w/ `Networking`), `EXT-22` (Legal/Policy pages), `EXT-35` (chunk splitting), `EXT-37` (`act` warnings), `EXT-33` (automated `axe-core` check) | Zero DB risk, immediately visible polish + enables GitHub CI |
| **Phase B — Core E-Commerce Completeness** | Close missing customer-facing workflows | `EXT-01` (Forgot/Reset Password), `EXT-02` (Email Verification), `EXT-03` (Multiple Addresses), `EXT-09` (PostgreSQL `tsvector` + GIN FTS), `EXT-10` (Returns/Exchange), `EXT-12` (PDF email attachments), `EXT-13` (DB restock alerts), `EXT-15` (Bulk discount tiers), `EXT-21` (COD optional) | Turns the showcase into a complete real-world retail platform |
| **Phase C — Production Security & Tax Hardening** | Prepare for live money & compliance | `EXT-18` (Scheduled payment reconciliation), `EXT-20` (Dynamic CGST/SGST vs. IGST), `EXT-23` (Gateway security headers), `EXT-24` (`kid` JWT rotation), `EXT-26` (OWASP/`npm audit`/Gitleaks), `EXT-05` (Account delete/export), `SRS-20` (isolated `*ApplicationTests`), `SRS-21` (update Postman w/ Item 6 `/cart`) | Eliminates every blocker before public internet exposure |
| **Phase D — Deployment & Live Operations** *(Item 7)* | Ship to staging & production | `SRS-23`/`EXT-28` (Docker Compose + `frontend/Dockerfile` + cloud), `EXT-08` (S3/R2/Cloudinary), `EXT-11` (live courier API), `EXT-16`/`EXT-17` (Razorpay Live + HTTPS webhook + IP allowlist), `EXT-19` (real GSTIN/HSN), `EXT-25` (Redis rate limit), `EXT-27` (`k6` load tests), `EXT-29` (off-machine PG+Mongo backups + restore drill), `EXT-30` (Prometheus/Grafana/Zipkin/Loki) | Keeps `7.4 GB` dev machine light while deploying cleanly |
| **Phase E — Optional Growth** *(Only if business needs it)* | Scale & expand | `EXT-04` (Google OAuth2), `EXT-07` (Product variants), `EXT-14` (Gift cards/wallet), `EXT-32` (Support tickets, bulk CSV import, granular RBAC), `EXT-34` (SSR/full SEO), `EXT-36` (i18n/multi-currency) | Build only when user/revenue demand justifies complexity |

---

## 7. Recommended Next Feature (With Justification)

**Primary Recommendation: Phase A Kickoff — Fix Root CI Path (`SRS-22`) + Replace the `28` `Networking` `.svg` Product Icons (`EXT-06`) + Legal/Trust Pages (`EXT-22`).**
- **Why first:** Zero risk to existing PostgreSQL/MongoDB data, zero new infrastructure/RAM pressure on your `7.4 GB` machine, resolves the most visible remaining storefront gap (`Networking` and other legacy `.svg` icons), unlocks real automated GitHub CI on push, and satisfies a hard Razorpay Live KYC prerequisite (`Terms`/`Privacy`/`Refund`/`Shipping`).

**If choosing a single functional backend feature next:** **Forgot Password / Reset Password (`EXT-01`)** — highest real-user value among the `MISSING` features, uses existing `customer-service` + `notification-service` + MongoDB with zero schema risk to PostgreSQL order/payment/product tables.

---

*Report generated read-only. No source files, databases, or Git commits were modified.*
