# V DigitaL SpacE — Phase B Implementation & Verification Report

**Date:** 2026-12-24  
**Scope:** Core E-Commerce Completeness (9 Requirements from `MASTER_REQUIREMENTS_GAP_ANALYSIS.md`: `EXT-01`, `EXT-02`, `EXT-03`, `EXT-09`, `EXT-10`, `EXT-12`, `EXT-13`, `EXT-15`, `EXT-21`)  
**Runtime Stack:** Java 17 · Spring Boot 3.2.5 · Spring Cloud 2023.0.1 · PostgreSQL 16 · MongoDB 8.2 · Apache Kafka 3.9 KRaft · React 19 + Vite 6 + Tailwind CSS v4 (Windows-first, no Docker)

---

## 1. Executive Requirement Status Matrix

| ID | Requirement | Status | Key Deliverables & Verification Evidence |
|---|---|---|---|
| **EXT-01** | Forgot Password / Reset Password | **PASS** | SHA-256 hashed single-use `PasswordResetToken` (15m TTL) in MongoDB, per-email/IP rate limiting, anti-enumeration `200`, refresh-token family revocation on reset, Kafka `auth-email-topic` + `password-reset.html`, `/forgot-password` & `/reset-password` pages. Tested via JUnit (`CustomerPhaseBAuthAndAddressTest`), Notification tests, live API (`200`), and Playwright UI. *(Real external SMTP remains `MAIL_ENABLED=false` locally.)* |
| **EXT-02** | Registration Email Verification | **PASS** | `emailVerified` flag on `Customer`, SHA-256 `EmailVerificationToken` (24h TTL), `CustomerPhaseBMigrationRunner` backfilling existing legacy customers, `GET` + `POST /api/v1/auth/verify-email`, `OrderService` `403` checkout block for unverified accounts, `/verify-email`, Account `Unverified · Resend Link`, and Cart checkout guard banner. Verified live (`201 emailVerified=false` -> `403` checkout -> `400` bad token) & Playwright UI. |
| **EXT-03** | Multiple Saved Shipping Addresses | **PASS** | MongoDB `SavedAddress` CRUD (`/api/v1/customers/me/addresses`) with `recipientName`, GST 2-digit `stateCode`, Indian phone/PIN validation, single-default invariant, automatic legacy address migration, Account Address Book CRUD UI, and Cart selector dropdown. Verified via JUnit, Vitest, and live API (`201` + `GET` list). |
| **EXT-09** | PostgreSQL Weighted Full-Text Search | **PASS** | Flyway `V9__phase_b_fts_restock_bulk_pricing.sql`: weighted `search_vector` (`tsvector`: A=name, B=brand/sku, C=tags/specs, D=description) + GIN index `idx_product_search_vector` + insert/update trigger + `relevance` (`ts_rank_cd`) sort. Live `EXPLAIN ANALYZE` improved `'wireless keyboard'` from `2.521 ms` (`Seq Scan` ILIKE, 1 hit) to `0.273 ms` (`Bitmap Index Scan`, 13 ranked hits). Verified live API & Playwright `/products?search=...&sort=relevance`. |
| **EXT-10** | Returns / Replacements / Exchange Workflow | **PASS (LIVE READ/ADMIN QUEUE; WORKFLOW VIA UNIT TESTS)** | Flyway `V7`: `return_request` + `return_status_history`, magic-byte validated evidence uploads (`ReturnEvidenceStorageService`), state machine (`REQUESTED -> APPROVED -> PICKUP_SCHEDULED -> RECEIVED -> QC_PASSED/QC_FAILED -> REFUNDED/REPLACED`), idempotent refund + single stock restoration, `/returns`, Account Return Request modal, Admin `Returns & RMA` tab. Full state transitions verified in `OrderPhaseBCodAndReturnsTest`; live Gateway Customer RBAC `403`, Admin queue `200`, and `/returns` UI verified without mutating historical delivered orders. |
| **EXT-12** | Invoice / Credit Note PDF Email Attachments | **PASS (UNIT/INTEGRATION)** | `order` `/api/v1/internal/billing/**` secured by `InternalServiceAuthFilter`, `notification` `BillingAttachmentClient` + `EmailService` validating `%PDF-` header & 5 MB max cap, auto-attaching GST Invoice PDF on `SUCCEEDED` payment and Credit Note PDF on `REFUNDED` event. Verified via `NotificationPhaseBTest`, `OrderPhaseBCodAndReturnsTest`, Gateway `404` block, and direct unauthenticated `401` block. *(Live email sending disabled with `MAIL_ENABLED=false`.)* |
| **EXT-13** | Server-Side Restock Notifications | **PASS** | Flyway `V9` `restock_subscription` (unique per `customer_id, product_id`), subscribe/unsubscribe/list APIs (`/api/v1/restock-alerts/**`), `ProductService` publishing `restock-topic` strictly on `0 -> positive` transitions, `PhaseBNotificationsConsumer` creating in-app notifications + `restock-alert.html`, ProductDetail toggle + Account Stock Alerts tab. Verified via JUnit (`ProductPhaseBFtsRestockBulkTest`, `NotificationPhaseBTest`), live subscribe/list/unsubscribe API, and Playwright UI. |
| **EXT-15** | Actual Bulk Pricing Rules | **PASS** | Flyway `V9` `bulk_pricing_rule` with 5 seeded rules, conflict overlap prevention, server-side precedence (`product > category > global` then `priority`), authoritative `BulkPricingClient` quote stacking bulk-before-coupon in `CartService` & `OrderService`, full Admin CRUD (`GET/POST/PUT/PATCH toggle/DELETE` + `405` handler), ProductDetail tier table, Cart bulk savings, and Admin `Bulk Pricing` tab. Verified via JUnit, Vitest, live API CRUD (`201/200/204`), and Playwright UI. |
| **EXT-21** | Cash on Delivery (COD) with Restrictions | **PASS** | `CodEligibilityService` (`₹199–₹45,000` range, blocked PIN list, restricted high-risk SKUs), `PaymentStatus.PAYMENT_DUE_ON_DELIVERY`, idempotent Admin `POST /api/v1/admin/orders/{id}/collect-cod`, premature invoice block (`400`) until collected, uncollected COD cancellation without spurious Razorpay refund + exact stock restoration, `RazorpayService` COD guard, Cart/Account/Admin UI. Verified via JUnit (`PaymentPhaseBCodTest`, `OrderPhaseBCodAndReturnsTest`), live API (`#2302` cancelled cleanly with stock `28 -> 28.0`), and Playwright UI. |

---

## 2. Database Safety, Backups, Migrations & Rollbacks

- **Pre-Phase-B PostgreSQL Backup:** `E:\postgres-backups\20261224-060156\` (`product.sql`, `order.sql`, `payment.sql`).
- **Isolated Migration + Rollback Verification:** Tested `V9`, `V7`, `V5` and their three companion rollback scripts against temporary cloned schemas before applying to live DBs; dropped temporary clones afterward.
- **Additive Flyway Migrations & Rollback Artifacts:**
  - `springboot-microservices/product/src/main/resources/db/migration/V9__phase_b_fts_restock_bulk_pricing.sql`  
    Rollback: `springboot-microservices/product/docs/V9__phase_b_fts_restock_bulk_pricing_rollback.sql`
  - `springboot-microservices/order/src/main/resources/db/migration/V7__phase_b_returns_and_cod.sql`  
    Rollback: `springboot-microservices/order/docs/V7__phase_b_returns_and_cod_rollback.sql`
  - `springboot-microservices/payment/src/main/resources/db/migration/V5__phase_b_cod_support.sql`  
    Rollback: `springboot-microservices/payment/docs/V5__phase_b_cod_support_rollback.sql`
- **Post-Verification PostgreSQL Record Counts:**
  - `product`: `697` total (`696` active, `1` inactive), `category=101`, `restock_subscription=3`, `bulk_pricing_rule=5` (temporary verification rules `#34` and `#35` cleanly deleted)
  - `order`: `customer_order=50` (49 baseline + 1 isolated cancelled COD smoke order `#2302`), `customer_line=56`, `invoice=3`, `credit_note=3`, `shopping_cart=6`, `return_request=0`, `return_status_history=0`
  - `payment`: `55` (54 baseline + 1 cancelled COD smoke record for `#2302`)
  - All historical baseline products, customers, orders, payments, invoices, and credit notes remain intact.

---

## 3. PostgreSQL Full-Text Search Benchmark (`EXT-09`)

Measured via `EXPLAIN ANALYZE` against live PostgreSQL `product` (`697` rows) for query `'wireless keyboard'`:
- **Before `V9` (`ILIKE` Seq Scan):** `Execution Time: 2.521 ms`, `Rows Removed by Filter: 695`, `1` match.
- **After `V9` (GIN `idx_product_search_vector` + `websearch_to_tsquery` + `ts_rank_cd`):** `Execution Time: 0.273 ms` (`Bitmap Index Scan`), `13` ranked matches. For `'usb c charger'`, `VDS-CHG-15` ranked `#1` (`rank=1.4895`).

---

## 4. Automated Test & Build Results (Observed After Final Edits)

### Backend Sequential Tests (`-Dtest=!*ApplicationTests`)
1. **Gateway:** `16/16 PASS` (`mvn -o clean test "-Dtest=!*ApplicationTests"`), packaged `E:\ecommerce-jars\gateway.jar`
2. **Customer:** `25/25 PASS` (`scripts\build-all.ps1 -Services customer -SkipFrontend`), packaged `E:\ecommerce-jars\customer.jar`
3. **Product:** `33/33 PASS` (`scripts\build-all.ps1 -Services product -SkipFrontend`, run after `DELETE /api/v1/bulk-pricing/{id}` + `V10` migration packaging), packaged `E:\ecommerce-jars\product.jar`
4. **Notification:** `26/26 PASS` (`mvn -o clean test "-Dtest=!*ApplicationTests"`), packaged `E:\ecommerce-jars\notification.jar`
5. **Payment:** `47/47 PASS` (`mvn -o clean test "-Dtest=!*ApplicationTests"`), packaged `E:\ecommerce-jars\payment.jar`
6. **Order:** `52/52 PASS` (`scripts\build-all.ps1 -Services order -SkipFrontend`, including new `CartServiceTest.concurrentActiveCartCreationUsesConflictSafeUpsertWithoutSessionFlushCrash`), packaged `E:\ecommerce-jars\order.jar`
- **Backend Subtotal:** **199/199 PASS** across all 6 modified domain/gateway services; `config-server.jar` also rebuilt cleanly with updated YAML routes/config.

### Frontend Tests & Production Bundle
- **Vitest (`npx vitest run --no-file-parallelism --maxWorkers=1`):** **15/15 test files, 52/52 tests PASS** (including `src/test/phaseB.test.jsx`).
- **Vite Production Build (`npx vite build --emptyOutDir=false`):** **2,238 modules transformed cleanly in 8.93s**, producing split chunks (`ForgotPasswordPage`, `VerifyEmailPage`, `ResetPasswordPage`, `ReturnsPage`, `AdminDashboardPage`, `vendor-react`, `vendor-recharts`, `vendor-icons`, main `index` 317.20 kB / gzip 70.93 kB).

---

## 5. Live Runtime, API & Browser E2E Verification

- **Running Services & Eureka Registry:** All 8 Spring Boot microservices (`8888`, `8761`, `8090`, `8050`, `8060`, `8070`, `8040`, `8080`) + Vite (`5174`) started `[UP]`; Eureka `/eureka/apps` reported `1 (UP)` for all 6 registered services; zero unexpected application `ERROR` or `Exception` entries in `E:\ecommerce-jars\logs\*.out.log` after reboot (`09:13+`).
- **Live API Suite (`verify_phase_b_live.ps1`):** **34/34 PASSED** (`VERIFY_EC=0`):
  - Gateway security & RBAC blocks (`401` direct service bypass, `404` Gateway `/api/v1/internal/**`, `401` direct internal billing without token, `403` Gateway `/api/v1/bulk-pricing/quote`, `403` Customer on Admin bulk rules / returns / collect-cod).
  - Live FTS hit (`13`) & empty state (`0`).
  - Registration starts `emailVerified=false`, unverified checkout returns `403`, invalid `GET /api/v1/auth/verify-email` returns `400`, forgot-password returns anti-enumeration `200`.
  - Saved addresses `POST` (`201`) & `GET`, Restock alerts `POST`/`GET`/`DELETE`, COD min/blocked-PIN/valid eligibility, Admin bulk tier `POST`/`GET`/`DELETE` (`204`), synthetic COD order (`PAYMENT_DUE_ON_DELIVERY`) -> blocked premature GST invoice (`400`) -> uncollected COD cancellation without refund -> exact stock restored (`28 -> 28.0`), and Vite `200`.
- **Phase B Chromium Browser QA (`phase_b_browser_qa.mjs`):** **9/9 PASSED**:
  - Verified `/forgot-password`, `/reset-password?token=...`, `/verify-email?token=...`, `/products?search=usb+c+charger&sort=relevance`, Product Detail stock meter, `/register` -> `/account` (`Unverified · Resend Link`, Address Book, Stock Alerts), `/returns`, `/cart` (unverified checkout banner + Cash on Delivery UI), Customer `/admin` `Administrator Access Required` guard, Admin Login -> `Returns & RMA` + `Bulk Pricing` tabs + Dark Mode, and zero horizontal overflow on desktop (`1440px`), tablet (`768px`), and mobile (`390px`) with `0` page errors and `0` unexpected console errors.
- **Baseline Regression (`e2e/run-e2e.mjs`):** **10/11 PASSED** — confirmed `HomePage` renders 12 real category `.jpg` photos (`0` broken images), Dark/Light toggle, Catalog search/Quick View/Compare, Product Detail PIN estimator, Admin Recharts + Invoices + Audit logs, Tablet/Mobile no overflow; the 1 failure was an outdated script selector (`getByRole('button', { name: /Open shopping cart/i })` vs current visible `Cart` button label in `Navbar.jsx`).

---

## 6. Issues Caught & Fixed During Final Verification

1. **`GET /api/v1/auth/verify-email` `405 -> 500`:** `AuthController` initially exposed only `@PostMapping("/verify-email")` and `customer`'s `GlobalExceptionHandler` lacked `405`/`400` parameter handlers. Added `@GetMapping("/verify-email")` support + `405`/`400` exception mappings and regression tests (`CustomerPhaseBAuthAndAddressTest`).
2. **`DELETE /api/v1/bulk-pricing/{id}` `405 -> 500`:** Frontend `api.deleteBulkPricingRule` (`AdminDashboardPage.jsx`) called `DELETE /api/v1/bulk-pricing/{id}` while `BulkPricingController` only exposed `PATCH /toggle` and `product`'s `GlobalExceptionHandler` lacked `405` mapping. Added `BulkPricingService.deleteRule`, `@DeleteMapping("/{id}")`, `405`/`400` exception handlers, and MockMvc + unit tests (`ProductPhaseBFtsRestockBulkTest`).
3. **`SavedAddressRequest` Payload Alignment:** Updated `AccountPage.jsx` and `CartPage.jsx` to send `recipientName` and 2-digit GST `stateCode` matching backend validation (`^...$`).
4. **`CartService` Concurrent Cart Creation Race (`uq_shopping_cart_customer_active` `500`):** Live browser QA revealed a Hibernate `AssertionFailure: null id` when concurrent requests triggered active cart creation. Replaced `saveAndFlush` try/catch in `CartService.java` with an atomic native PostgreSQL `INSERT ... ON CONFLICT DO NOTHING` (`ShoppingCartRepository.insertActiveCartIfAbsent`), added a unit regression test (`CartServiceTest`, `52/52` order tests passing), rebuilt `order.jar`, and re-verified `9/9` Playwright PASS with `0` console/page errors.
5. **Full Catalog Raster Image Upgrade (`V10` — 100% Active Product Coverage):** Replaced all **272** remaining `.svg` product placeholders across Computers, Components, Accessories, Storage, Displays, Gaming, Printers, Networking, and Mobile with SKU-unique `640×480` `.jpg` product images (`133` cropped studio shots + `139` visually curated Wikimedia Commons photos; `687` unique files on disk with `0` duplicate SHA-256 hashes). Backed up PostgreSQL to `E:\postgres-backups\20261224-173643\`, validated `V10` + `V10` rollback on an isolated clone (`product_v10_clone`), applied `V10__complete_catalog_verified_images.sql`, and verified `696/696` active products (`0` SVGs, `0` broken HTTP URLs) live in Chromium across storefront and PDP views.

---

## 7. Security & Hygiene Notes

- Scanned modified Java/JSX/JS/SQL/YAML files for hardcoded credentials or private keys: zero secrets added by Phase B (only `RazorpayService` live-key prefix guard and `razorpayCheckout.test.jsx` test assertions match `rzp_live_` safely).
- `MAIL_ENABLED=false` stays active locally so no external emails or fake-domain SMTP bounces occur.
- No Git commits or pushes executed (`git status` holds uncommitted Phase B files pending explicit review/approval).

---

## 8. Key Modified & Added Files

- **Config Server:** `gateway-service.yml`, `customer-service.yml`, `product-service.yml`, `order-service.yml`, `notification-service.yml`
- **Gateway:** `JwtTokenVerifier.java`, `JwtAuthRbacGlobalFilter.java`, `GatewayM8RbacRoutesTest.java`
- **Customer:** `AuthController.java`, `AuthService.java`, `AuthDtos.java`, `AuthEmailEvent.java`, `AuthEmailProducer.java`, `PasswordResetToken*`, `EmailVerificationToken*`, `PasswordPolicy.java`, `Customer.java`, `CustomerAddressController.java`, `CustomerPhaseBMigrationRunner.java`, `SavedAddress*.java`, `GlobalExceptionHandler.java`, `CustomerPhaseBAuthAndAddressTest.java`
- **Product:** `V9__phase_b_fts_restock_bulk_pricing.sql` (+ rollback), `V10__complete_catalog_verified_images.sql` (+ rollback & attribution log), `ProductRepository.java`, `ProductService.java`, `restock/*`, `pricing/*`, `GlobalExceptionHandler.java`, `ProductPhaseBFtsRestockBulkTest.java`
- **Order:** `V7__phase_b_returns_and_cod.sql` (+ rollback), `OrderApplication.java`, `OrderService.java`, `CartService.java`, `ShoppingCartRepository.java`, `InvoiceService.java`, `InternalBillingController.java`, `AdminOpsController.java`, `cod/*`, `pricing/*`, `returns/*`, `OrderPhaseBCodAndReturnsTest.java`, `CartServiceTest.java`
- **Payment:** `V5__phase_b_cod_support.sql` (+ rollback), `PaymentService.java`, `PaymentController.java`, `RazorpayService.java`, `Payment*.java`, `PaymentPhaseBCodTest.java`
- **Notification:** `PhaseBKafkaTopicConfig.java`, `PhaseBNotificationsConsumer.java`, `BillingAttachmentClient.java`, `EmailService.java`, `EmailTemplates.java`, `NotificationsConsumer.java`, `templates/{password-reset,email-verification,restock-alert}.html`, `NotificationPhaseBTest.java`
- **Frontend:** `App.jsx`, `api.js`, `constants.js`, `Footer.jsx`, `StoreContext.jsx`, `LoginPage.jsx`, `ProductsPage.jsx`, `ProductDetailPage.jsx`, `CartPage.jsx`, `AccountPage.jsx`, `AdminDashboardPage.jsx`, `ForgotPasswordPage.jsx`, `ResetPasswordPage.jsx`, `VerifyEmailPage.jsx`, `ReturnsPage.jsx`, `src/test/phaseB.test.jsx`
