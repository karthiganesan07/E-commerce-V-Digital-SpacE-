# V DigitaL SpacE — Full Live Status Report

**Captured:** `2026-12-22 13:12 IST`  
**Stack Daemon:** `task-3623` (Running)

---

## 1. Runtime & Services

| Component | Port | Status | Eureka |
|---|---:|---|---|
| PostgreSQL 16 | `5432` | `LISTENING` | — |
| MongoDB 8.2 (Windows Service) | `27017` | `LISTENING` (`Running`) | — |
| Apache Kafka KRaft | `9092` | `LISTENING` | — |
| Config Server (localhost-only) | `8888` | `HTTP 200` (`UP`) | — |
| Discovery Server (Eureka) | `8761` | `HTTP 200` (`UP`) | — |
| API Gateway | `8080` | `HTTP 200` (`UP`) | `UP` |
| Customer Service | `8090` | `HTTP 200` (`UP`) | `UP` |
| Product Service (+AI) | `8050` | `HTTP 200` (`UP`) | `UP` |
| Order Service | `8070` | `HTTP 200` (`UP`) | `UP` |
| Payment Service | `8060` | `HTTP 200` (`UP`) | `UP` |
| Notification Service | `8040` | `HTTP 200` (`UP`) | `UP` |
| Vite Frontend | `5174` | `HTTP 200` (`SERVING`) | — |

- **Storefront & Admin UI:** http://localhost:5174
- **API Gateway:** http://localhost:8080
- **Eureka Dashboard (localhost-only):** http://127.0.0.1:8761
- **Logs Directory:** `E:\ecommerce-jars\logs`
- **System Resources:** `534 MB` free / `7413 MB` RAM · `C:` `7.28 GB` free · `E:` `21.34 GB` free

> Note: RAM and `C:` drive headroom are tight while the full stack is running. Avoid launching additional heavy apps or parallel Maven builds alongside it.

---

## 2. Logs & Kafka Health

- `config-server.out.log`: `0` ERROR/FATAL lines
- `discovery.out.log`: `0` ERROR/FATAL lines
- `customer.out.log`: `0` ERROR/FATAL lines
- `order.out.log`: `0` ERROR/FATAL lines
- `payment.out.log`: `0` ERROR/FATAL lines
- `gateway.out.log`: `0` ERROR/FATAL lines
- `product.out.log`: `4` benign `AsyncRequestNotUsableException` lines (`client aborted connection` during page refresh/wake at `11:03` and `13:10`)
- `notification.out.log`: `5` `INFO`-level Kafka fetch/coordinator reconnect lines around laptop sleep/wake (`11:45`, `12:14`, `13:09`); `0` ERROR/FATAL lines
- Kafka consumer group CLI check was skipped in that shell because `JAVA_HOME` was not set locally (broker itself is listening on `:9092`).

---

## 3. PostgreSQL Data Snapshot (Read-Only)

- **Catalog:** `370` products · `82` categories · `2` coupons · `4` wishlist items · `0` reviews · `40` stock movement ledger rows
- **Transactions:** `39` orders · `43` order lines · `42` payments · `1` webhook event

### Key Orders & Payments

| Order | Reference | Order Status | Payment / Refund Status | Active Payment / Refund ID |
|---|---|---|---|---|
| `#404` | `ORD-261221114832-3986` | `CANCELLED` | `REFUNDED` (`PROCESSED`) | `#506` (`pay_UEy7EhMgAV7KXd`) · `rfnd_UEyjZhklsaYYeA` |
| `#405` | `ORD-261221115545-B94F` | `CANCELLED` | `REFUNDED` (`PROCESSED`) | `#457` (`pay_UEb93xCok5ArUZ`) · `rfnd_UEbQoXE34nJ9pA` |
| `#406` | `ORD-261221120329-0481` | `CANCELLED` | `REFUNDED` (`PROCESSED`) | `#458` (`pay_UEbDhfL1KA2jCx`) · `rfnd_UEy6TJumFNGLCe` |
| `#407` | `ORD-261221120502-F206` | `CANCELLED` | `REFUNDED` (`PROCESSED`) | `#459` (`pay_UEbFSAuNKqIXsH`) · `rfnd_UEvH0O5ttkD8ez` |
| `#453` | `ORD-261222094305-10BC` | `PENDING` | `NONE` | *(unpaid)* |
| `#454` | `ORD-261222100230-FA83` | `CANCELLED` | `REFUNDED` (`PROCESSED`) | `#505` (`pay_UEy0wyPpcfRyBz`) · `rfnd_UEyNSWyf5YxPSA` *(prior `#504` `FAILED` preserved for audit)* |

---

## 4. Configuration & Backups (Secrets Redacted)

- `RAZORPAY_MODE=TEST`
- `RAZORPAY_CURRENCY=INR`
- `RAZORPAY_KEY_ID` / `RAZORPAY_KEY_SECRET`: `SET`
- `RAZORPAY_WEBHOOK_SECRET`: `SET` (dedicated secret, fail-closed)
- `GEMINI_API_KEY`: `SET`
- `INTERNAL_SERVICE_TOKEN`: `SET`
- `MAIL_ENABLED`: `false`
- **Latest PostgreSQL Backup:** `E:\postgres-backups\20261222-085535` (SHA-256 + cloned-DB restore verified with `0` mismatches)
- **MongoDB Backup Note:** `mongodump.exe` is not installed; cold snapshot procedure is documented in `docs/BACKUP-AND-RECOVERY.md`.

---

## 5. Completed Work, Tests & Remaining Roadmap

### Completed
- **Branding Rename:** `V DigitaL SpacE` (exact capitalization and spacing across UI, emails, scripts, docs, CI, Postman)
- **P0 Item 1 — Refund Reconciliation:** Orders `#404`–`#407` and `#454` are all cleanly reconciled/refunded with exact single stock restoration
- **P0 Item 2 — Security Hardening:** `InternalServiceAuthFilter` (`401` on direct `:8040`–`:8090` access), Gateway header stripping + `/eureka/**` & sensitive actuator blocks, Config Server & Discovery loopback binding (`127.0.0.1`), `show-details: never`, `ADMIN` check on `POST /api/v1/admin/audit-logs`, `415` media-type handler on `order-service`
- **Global Payment Status Logic Fix:** Derived order-level `paymentStatus`, settled-payment guards across retries and out-of-order webhooks, separated `Payment Failed` vs. `Refund Failed` badges, preserved audit attempt history
- **Responsive UI Fixes:** Updated 12 frontend components/pages for mobile (`320–375px`), tablet, and desktop layouts

### Latest Verified Test Totals
- **Backend Unit/MockMvc Tests:** `143/143` passed *(prior full P0 run `137/137` + `4` new payment tests + `2` new order tests; `*ApplicationTests` excluded per standalone Maven script policy)*
  - `config-server`: `3/3`
  - `discovery`: `1/1`
  - `gateway`: `15/15`
  - `customer`: `18/18`
  - `product`: `29/29`
  - `order`: `28/28`
  - `payment`: `39/39`
  - `notification`: `10/10`
- **Frontend Vitest:** `19/19` passed (`8/8` test files)
- **Frontend Build (`vite build`):** `PASS` (`2224` modules)

### Remaining 7-Item Roadmap (Not Implemented)
1. **Item 3 (P1):** Invoice & Billing Module (GST & PDF invoices, Credit Notes, customer/admin access)
2. **Item 4 (P1):** Refund Email + Webhooks delivery verification & retries *(dedicated `RAZORPAY_WEBHOOK_SECRET` fail-closed check already pre-hardened in P0)*
3. **Item 5 (P1):** Full P1 Testing sweep (Postman, browser E2E, full regression report)
4. **Item 6 (P2):** Catalog & DB-backed Persistent Cart (server-side pagination, cart sync)
5. **Item 7 (P3):** Docker & Deployment (Dockerfiles, Compose, HTTPS, Redis where justified)

---

## 6. Git Status (Pending Push)

- **Local Branch / Commit:** `main` → `3cb6a54` (`555` files, `0` secrets, clean working tree prior to writing this report)
- **Remote (`origin`):** `https://github.com/karthiganesan07/E-commerce-V-Digital-SpacE-.git`
- **Remote State:** Empty (not pushed yet)
- **Blocker:** Git Credential Manager currently lists only `theworldofkabi`

### Push Commands (Run in PowerShell Terminal)

```powershell
git credential-manager github login --username karthiganesan07 --browser
cd "c:\Users\ELCOT\OneDrive\Desktop\projcet full stack"
git push -u origin main
```
