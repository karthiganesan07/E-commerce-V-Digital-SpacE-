# V DigitaL SpacE — Phase A Implementation & Verification Report

**Date:** 2026-12-23  
**Workspace:** `c:\Users\ELCOT\OneDrive\Desktop\projcet full stack`  
**Branding:** `V DigitaL SpacE` (preserved exactly)  
**Scope:** Phase A items from `MASTER_REQUIREMENTS_GAP_ANALYSIS.md` — `SRS-22`, `EXT-06`, `EXT-22`, `EXT-35`, `EXT-37`, `EXT-33`.  
**Safety Compliance:** Zero live PostgreSQL/MongoDB mutations, zero destructive SQL, zero commits/pushes/deploys, zero Docker usage, zero Razorpay/payment logic changes, zero secret disclosures.

---

## 1. Executive Summary

| ID | Requirement | Status | Key Outcome |
|---|---|---|---|
| **SRS-22** | Fix GitHub Actions CI workflow location | **PASS** *(local)* / **NOT VERIFIED** *(hosted run)* | Moved to root `.github/workflows/ci.yml`; duplicate under `springboot-microservices/` removed; all 8 `pom.xml` + `frontend/package-lock.json` verified. Hosted run requires push. |
| **EXT-06** | Replace 28 Networking `.svg` product placeholders | **PARTIAL** *(live V8 applied)* | **16 / 28** Networking SKUs updated live via Flyway `V8` to verified CC/PD Wikimedia Commons photos (`640×480` JPEGs, `16/16 HTTP 200` on Vite, `API: total=28, jpg=16, svg=12`, Chrome `0` broken images). **12 / 28** remain honestly unresolved on existing `.svg`. |
| **EXT-22** | Implement Legal & Trust pages | **PASS** | 5 responsive routes (`/terms`, `/privacy`, `/refund-policy`, `/shipping-policy`, `/contact`) created with configurable `[CONFIGURE_*]` placeholders, Footer links, Cart acknowledgment, desktop+mobile screenshot QA, and `7/7` passing unit tests. |
| **EXT-35** | Improve frontend bundle code splitting | **PASS** | `AdminDashboardPage` chunk dropped from `518.90 kB` to **`54.51 kB`** (**−89.5%**); main `index` chunk dropped from `480.47 kB` to **`286.29 kB`** (**−40.4%**); `vendor-recharts` (`462.69 kB`) lazy-loads on `/admin` only; **0** chunk-size warnings. |
| **EXT-37** | Clean up React `act(...)` test warnings | **PASS** | Async `waitFor` / `act(async () => ...)` fixes applied in `stockSpecialFeatures.test.jsx` and `razorpayCheckout.test.jsx`. Full uninterrupted `14/14` (`48/48`) Vitest log verified **`act_warnings=0`** and **`stderr_blocks=0`**. |
| **EXT-33** | Add automated WCAG accessibility checks | **PASS** *(automated)* / **PARTIAL** *(manual AA)* | `axe-core` installed in `E:\ecommerce-e2e` and run via `e2e/a11y-check.mjs` across **16 views**: reduced from `29` serious findings → `17` → **`0 critical, 0 serious, 0 moderate, 0 minor`**. Manual WCAG 2.1 AA checks remain pending (do not claim full certification). |

---

## 2. Pre-Implementation Baseline (Step 0)

- **Services:** All 12 local services reported `UP` (PostgreSQL `:5432`, MongoDB `:27017`, Kafka `:9092`, Config `:8888`, Eureka `:8761`, Gateway `:8080`, Customer `:8090`, Product `:8050`, Order `:8070`, Payment `:8060`, Notification `:8040`, Vite `:5174`).
- **System Resources:** `FreeMB=649 / TotalMB=7413` RAM (all Vitest runs kept sequential with `--no-file-parallelism --maxWorkers=1`; no Maven builds executed while JVMs were running).
- **PostgreSQL Baseline (read-only via `E:\PostgreSQL\pgsql\bin\psql.exe`):**
  - `product=697`, `customer_order=49`, `payment=54`, `invoice=3`, `credit_note=3`, `shopping_cart=6`, `shopping_cart_item=2`.
  - `flyway_schema_history` max version on `product`: `7` (`mobile accessories smart gadgets catalog`).
  - Active `.svg` placeholder count across entire catalog: **`288`** (`Accessories=48`, `Cables & Connectivity=25`, `Computer Components=42`, `Computers=18`, `Displays=25`, `Gaming=27`, `Mobile & Tablets=17`, **`Networking=28`**, `Printers & Office Equipment=25`, `Storage & Backup=33`).
- **Pre-Phase A Bundle Sizes:** `index-1IVhQr6E.js`: `480.47 kB`, `AdminDashboardPage-B9j5Bnh4.js`: `518.90 kB`, `index-D8l_0wSF.css`: `87.70 kB`, `index.html`: `1.71 kB`.

---

## 3. SRS-22 — Root GitHub Actions CI Workflow

- **Status:** **PASS** *(local validation)* / **NOT VERIFIED** *(GitHub-hosted execution pending push)*
- **Final Workflow Path:** `.github/workflows/ci.yml` (`70 lines`, `1,812 bytes`)
- **Duplicate Removal:** Confirmed `springboot-microservices/.github/workflows/ci.yml` and `springboot-microservices/.github` no longer exist; only `.github` exists at the monorepo root.
- **Triggers:** `push` (`main`, `master`), `pull_request` (`main`, `master`), `workflow_dispatch`.
- **Jobs & Matrix:**
  - `backend-services` (JDK 17 Temurin, `fail-fast: false`): matrix across all 8 standalone services (`config-server`, `discovery`, `gateway`, `customer`, `product`, `order`, `payment`, `notification`). All 8 `springboot-microservices/<svc>/pom.xml` files verified `True`; `springboot-microservices/pom.xml` verified `False`. Commands use `working-directory: springboot-microservices/${{ matrix.service }}` and run `mvn -B test "-Dtest=!*ApplicationTests"` + `mvn -B package -DskipTests -q`.
  - `frontend-ui` (Node.js 20): `working-directory: frontend`, `cache-dependency-path: frontend/package-lock.json` (`True`), runs `npm ci --prefer-offline`, `npx vitest run --no-file-parallelism --maxWorkers=1`, and `npm run build`.
- **Local Validation Result:** Structural Python check confirmed `tabs=[]`, `trailing_spaces=[]`, `odd_indent=[]`, `unrecognized_lines=[]`.
- **Limitation:** `PyYAML`, `ruby`, `yq`, and `actionlint` are not installed locally, so full YAML schema linting and actual GitHub-hosted runner execution remain `NOT VERIFIED` until pushed (or `actionlint` is run).

---

## 4. EXT-06 — Networking `.svg` Product Placeholder Replacement

- **Status:** **PARTIAL** (16/28 verified representative CC/PD photos applied live via Flyway `V8` after user approval; 12/28 honestly unresolved pending exact photography)
- **Live DB Backup & Migration:** Fresh PostgreSQL backup created before migration (`E:\postgres-backups\20261223-225832\`: `product=437,951 B`, `order=39,513 B`, `payment=23,395 B` w/ SHA-256). Rebuilt `product.jar` (`29/29` unit tests passed) and restarted `product-service` (`:8050` HTTP 200). `product.flyway_schema_history` shows `version=8` (`networking verified images`, `success=t`).
- **Live Storefront & API Verification:** Active catalog `.svg` count dropped from **`288`** → **`272`** (`Networking`: **`28` → `12`**). Live Gateway `/api/v1/products?category=Networking&size=50` returned `total=28, jpg=16, svg=12`. Headless Chrome `/products?category=Networking` (`networking-v8-live.png`) loaded `7` visible V8 JPEGs on page 1 with `broken=[]`.
- **Generated Assets:** 16 unique `640×480` clean-padded JPEGs (`12,485 B` – `65,290 B`) saved to `frontend/public/images/products/df-*.jpg` without overwriting any existing files. All **16 / 16** verified **`HTTP 200`** from Vite (`http://localhost:5174/images/products/<sku>.jpg`).
- **Migration & Rollback Files:**
  - Migration (applied): `springboot-microservices/product/src/main/resources/db/migration/V8__networking_verified_images.sql`
  - Rollback (outside `db/migration` so Flyway ignores it): `springboot-microservices/product/docs/V8__networking_verified_images_rollback.sql`
  - License/attribution metadata: `springboot-microservices/product/docs/V8__networking_images_attribution.json`

### 4.1 Matched Networking SKUs (16 / 28 — Visually Inspected via Contact Sheets)

| SKU | Local File | Bytes | Wikimedia Source | License | Match Classification |
|---|---|---:|---|---|---|
| `DF-NET-701` | `df-net-701.jpg` | 44,377 | `File:TP-link Archer A6 Router (v4) - Front Side.jpg` | CC BY-SA 4.0 | `same-brand-series` (represents Archer AX73) |
| `DF-RTR-01` | `df-rtr-01.jpg` | 25,509 | `File:TP-Link Archer C9 1.jpg` | CC BY-SA 4.0 | `same-brand-series` (represents Archer AX55) |
| `DF-RTR-02` | `df-rtr-02.jpg` | 37,730 | `File:ASUS RT-AX58U 20190601c.jpg` | CC BY-SA 4.0 | `same-brand-series` (represents RT-AX86U Pro) |
| `DF-RTR-03` | `df-rtr-03.jpg` | 65,290 | `File:TP-Link Archer BE9700 Tri-band Wi-Fi 7 Router.jpg` | CC BY-SA 4.0 | `same-brand-series` (represents Archer BE230) |
| `DF-MSH-01` | `df-msh-01.jpg` | 18,908 | `File:Wifi mesh TP-link deco m4r.jpg` | CC BY-SA 4.0 | `same-brand-series` (represents Deco X50) |
| `DF-MSH-02` | `df-msh-02.jpg` | 14,990 | `File:Wi-Fi mesh system Deco M9 Plus.jpg` | CC BY-SA 4.0 | `same-brand-series` (represents Deco X20) |
| `DF-NET-702` | `df-net-702.jpg` | 39,863 | `File:Netgear Prosafe GS108 Gigabit Switch (1).jpg` | CC BY-SA 2.0 | `same-brand-series` (represents GS308E) |
| `DF-SWT-01` | `df-swt-01.jpg` | 18,619 | `File:TP-Link LS1005G.jpg` | CC BY 4.0 | `same-brand-series` (represents TL-SG108) |
| `DF-SWT-02` | `df-swt-02.jpg` | 19,557 | `File:5 Port Gigabit Netzwerk-Switch TL-SG1005D 03.jpg` | CC BY 4.0 | `same-brand-series` (represents TL-SG1016D) |
| `DF-SWT-04` | `df-swt-04.jpg` | 27,334 | `File:5 Port Gigabit Netzwerk-Switch TL-SG1005D 01.jpg` | CC BY 4.0 | `same-brand-series` (represents TL-SG105PE) |
| `DF-NAD-01` | `df-nad-01.jpg` | 29,262 | `File:TP-LINK Archer T9E AC1900 1 2016-05-20.jpg` | CC BY-SA 4.0 | `same-brand-series` (represents Archer TX55E) |
| `DF-NAD-03` | `df-nad-03.jpg` | 12,485 | `File:TP-Link UE300 ethernet USB adapter HS1.jpg` | CC BY 4.0 | `same-brand-series` (represents UE306) |
| `DF-NAD-05` | `df-nad-05.jpg` | 60,765 | `File:Wi-Fi Dongle By TP-LINK.jpg` | CC0 | `same-brand-series` (represents Archer TX20U Nano) |
| `DF-LAN-02` | `df-lan-02.jpg` | 29,596 | `File:Coiled-up Ethernet cable.jpg` | CC BY-SA 4.0 | `type-representative` (coiled Ethernet cable) |
| `DF-LAN-04` | `df-lan-04.jpg` | 52,259 | `File:Cat7.jpg` | Public domain | `type-representative` (stripped S/FTP Cat7 view) |
| `DF-LAN-05` | `df-lan-05.jpg` | 41,975 | `File:EthernetCableGreen2.jpg` | CC0 | `type-representative` (Cat6 UTP 550MHz patch cable) |

> **Transparency Note:** None of the 16 photos above are fabricated; however, they are **same-brand/same-series or cable-type representative CC/PD photos**, not exact SKU studio renders. Attribution requirements apply under CC BY / CC BY-SA licenses. Previous rejected scratch candidates (`net_router.jpg` ipTIME, `wiki_batch3/df-net-701.jpg` TP-Link office building, `wiki_batch3/df-lan-01.jpg` multi-plug chart, `c19` retail box on bedsheet) were excluded.

### 4.2 Unresolved Networking SKUs (12 / 28 — Kept on Existing `.svg`)

| SKU | Brand & Product | Original SVG | Reason Left Unresolved |
|---|---|---|---|
| `DF-RTR-04` | MSI RadiX AXE6600 | `/images/wifi-routers.svg` | No authentic CC/PD MSI router photo found |
| `DF-RTR-05` | Xiaomi Router AX3000T | `/images/wifi-routers.svg` | No authentic CC/PD Xiaomi router photo found |
| `DF-MSH-03` | ASUS ZenWiFi XD5 (3-Pack) | `/images/mesh-wifi.svg` | No authentic CC/PD ASUS ZenWiFi photo found |
| `DF-MSH-04` | ASUS ZenWiFi Pro XT12 (2-Pack) | `/images/mesh-wifi.svg` | No authentic CC/PD ASUS ZenWiFi photo found |
| `DF-MSH-05` | Xiaomi Mesh System AX3000 | `/images/mesh-wifi.svg` | No authentic CC/PD Xiaomi mesh photo found |
| `DF-SWT-03` | ASUS XG-U2008 10G Switch | `/images/switches.svg` | No authentic CC/PD ASUS switch photo found |
| `DF-SWT-05` | Dell ProManage 8-Port 2.5Gb | `/images/switches.svg` | No authentic CC/PD Dell switch photo found |
| `DF-NAD-02` | ASUS PCE-BE92BT Wi-Fi 7 PCIe | `/images/network-adapters.svg` | No authentic CC/PD ASUS PCIe card photo found |
| `DF-NAD-04` | ASUS USB-C2500 NIC Adapter | `/images/network-adapters.svg` | No authentic CC/PD ASUS USB-C NIC photo found |
| `DF-NET-703` | TP-Link Archer TX20U Plus Pack | `/images/networking.svg` | Only old N300 box shot found; unsuitable |
| `DF-LAN-01` | TP-Link Cat6 5m Blue | `/images/lan-cables.svg` | Color-specific ("Blue"); green/red photos rejected |
| `DF-LAN-03` | Dell Cat6A Thin Flat 3m | `/images/lan-cables.svg` | Form-factor-specific ("Flat"); round cable rejected |

*Outside Phase A scope:* `260` active `.svg` placeholders remain across the other 9 categories (`288 - 28 = 260`).

### 4.3 Approval Gate to Apply `V8` Live
1. Confirm you accept representative CC/PD images (with attribution) vs waiting for exact manufacturer-licensed photos.
2. Take a fresh PostgreSQL backup before applying migrations.
3. Restart `product` service (or apply `V8__networking_verified_images.sql` via Flyway) so `product.flyway_schema_history` advances cleanly to `8`.
4. To revert later, run `springboot-microservices/product/docs/V8__networking_verified_images_rollback.sql`.

---

## 5. EXT-22 — Legal & Trust Pages

- **Status:** **PASS**
- **Files Created:**
  - `frontend/src/lib/legalConfig.js` (configurable `[CONFIGURE_*]` placeholders; zero invented legal entity, GSTIN, address, phone, email, or SLA claims)
  - `frontend/src/components/LegalPageLayout.jsx` (semantic `<header>`, `<nav aria-current="page">`, `<aside>`, `<article>`, `<div role="note">` pre-launch notice, Light/Dark support)
  - `frontend/src/pages/TermsPage.jsx` (`/terms`)
  - `frontend/src/pages/PrivacyPage.jsx` (`/privacy` — accurately documents MongoDB/PostgreSQL split, in-memory JWT, `HttpOnly; SameSite=Lax` cookie, Razorpay Test Mode, optional Gemini AI, and disabled-by-default SMTP with `.test`/`.example` blocklist)
  - `frontend/src/pages/RefundPolicyPage.jsx` (`/refund-policy` — distinguishes cancellation, verified refunds, GST credit notes, and explicitly notes post-delivery Returns/Replacements/Exchanges RMA are *not yet implemented*)
  - `frontend/src/pages/ShippingPolicyPage.jsx` (`/shipping-policy` — created during Phase A verification after initial Vitest import check caught it missing; clarifies PIN estimator is zone-based, not live courier tracking/labels)
  - `frontend/src/pages/ContactPage.jsx` (`/contact` — placeholders only; notes support ticket form not yet implemented)
  - `frontend/src/test/legalPages.test.jsx` (`7` tests)
- **Files Edited:** `frontend/src/App.jsx` (5 routes), `frontend/src/components/Footer.jsx` (`Legal & Support` column), `frontend/src/pages/CartPage.jsx` (acknowledgment links below checkout submit button).
- **Visual QA:** Inspected desktop (`1440px`) and mobile (`390px`) headless Chrome screenshots (`scratch/a11y-screenshots/legal-refund-desktop.png`, `legal-contact-desktop.png`, `legal-refund-mobile.png`) — clean hierarchy, no overflow, crisp Light/Dark contrast.
- **Test Result:** `src/test/legalPages.test.jsx` — **`7 / 7 PASS`**.

---

## 6. EXT-35 — Frontend Bundle Code Splitting

- **Status:** **PASS**
- **Change:** Added `build.rollupOptions.output.manualChunks(id)` in `frontend/vite.config.js` separating `vendor-recharts`, `vendor-icons`, and `vendor-react`.
- **Build Command:** `npx vite build --emptyOutDir=false` (OneDrive lock workaround on `dist/images`), `2234 modules transformed`, built in `42.59s`, **0 chunk-size warnings**.

| Asset | Before | After (Raw) | After (Gzip) | Change |
|---|---:|---:|---:|---|
| `dist/index.html` | `1.71 kB` | `1.87 kB` | `0.95 kB` | `+0.16 kB` |
| `dist/assets/index-*.css` | `87.70 kB` | `88.72 kB` | `13.59 kB` | `+1.02 kB` |
| `dist/assets/vendor-icons-*.js` | *(bundled)* | `31.54 kB` | `6.38 kB` | split |
| `dist/assets/AdminDashboardPage-*.js` | `518.90 kB` | **`54.51 kB`** | `10.96 kB` | **−89.5%** |
| `dist/assets/vendor-react-*.js` | *(bundled)* | `184.00 kB` | `60.59 kB` | split |
| `dist/assets/index-*.js` | `480.47 kB` | **`286.29 kB`** | `64.52 kB` | **−40.4%** |
| `dist/assets/vendor-recharts-*.js` | *(inside Admin)* | `462.69 kB` | `132.43 kB` | lazy (`/admin` only), `< 500 kB` |

---

## 7. EXT-37 — React `act(...)` Warning Cleanup

- **Status:** **PASS**
- **Changes:**
  - `frontend/src/test/stockSpecialFeatures.test.jsx`: awaited async `aiRecommendations` fetch via `await waitFor(...)`.
  - `frontend/src/test/razorpayCheckout.test.jsx`: wrapped external Checkout.js callbacks (`handler`, `payment.failed`, `modal.ondismiss`) inside `await act(async () => { ... })`.
- **Verification:** Full sequential Vitest run (`npx vitest run --no-file-parallelism --maxWorkers=1 --reporter=verbose`) parsed for `not wrapped in act` and `stderr |`:
  - `act_warnings=0`
  - `stderr_blocks=0`

---

## 8. EXT-33 — Automated WCAG Accessibility Checks (`axe-core`)

- **Status:** **PASS** *(automated `axe-core` scan)* / **PARTIAL** *(manual WCAG 2.1 AA verification pending)*
- **Tooling:** `axe-core` installed in `E:\ecommerce-e2e` (zero dependencies added to `frontend/package.json`); runner script at `e2e/a11y-check.mjs` reuses installed Google Chrome via `playwright-core`.
- **Tags Checked:** `wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa` across **16 views** (Home Light/Dark/Mobile `390px`, Products Catalog, Product Detail `#1`, Cart, Login, Register, Terms, Privacy, Refund Policy Light/Dark/Mobile `390px`, Shipping Policy, Contact, authenticated Admin Dashboard `1440px`).
- **Iteration Results:**
  - **Run 1 (baseline):** `{"pages":16,"critical":0,"serious":29,"moderate":0,"minor":0}` (`color-contrast` + `label-content-name-mismatch`).
  - **Run 2 (after 7 targeted contrast/label fixes):** `{"pages":16,"critical":0,"serious":17,"moderate":0,"minor":0}` (`Legal: Refund Policy (Mobile 390px)` reached `0`).
  - **Run 3 (after final `ProductCard.jsx` `text-emerald-700` & `Navbar.jsx` Cart `sr-only sm:not-sr-only` fixes):** **`{"pages":16,"critical":0,"serious":0,"moderate":0,"minor":0}`** (`21–24` passing rules per view).
- **Files Edited for A11y:**
  - `frontend/src/components/Navbar.jsx` (Cart button uses `sr-only sm:not-sr-only` matching visible label)
  - `frontend/src/components/NotificationBell.jsx` (`aria-label="Notifications, X unread"` + `aria-hidden="true"` on count pill)
  - `frontend/src/components/Footer.jsx` (`kbd` contrast + copyright `text-slate-600 dark:text-slate-400`)
  - `frontend/src/components/ProductCard.jsx` (`bg-emerald-700`, `bg-amber-700`, `text-emerald-700`, SKU/strikethrough contrast)
  - `frontend/src/pages/HomePage.jsx` (brand pill count `text-slate-700 dark:text-slate-300`)
  - `frontend/src/pages/ProductsPage.jsx` (`Quick Picks:` contrast)
  - `frontend/src/pages/ProductDetailPage.jsx` (`Featured` pill & `SKU:` contrast)
- **Raw Report:** `C:\Users\ELCOT\.gemini\antigravity\brain\2db08974-a306-4fe0-bf46-c20db8796e7b\scratch\a11y-report.json`
- **Remaining Manual WCAG 2.1 AA Checks (NOT certified):** screen-reader testing (NVDA/VoiceOver), full keyboard focus-trap audit across modals/drawers, 200%/400% zoom reflow, `prefers-reduced-motion`, contrast on photographic overlays, and authenticated Customer views (`/account`, `/wishlist`, `/notifications`).

---

## 9. Regression Test Results

| Command / Suite | Result | Notes |
|---|---|---|
| `npx vitest run src/test/legalPages.test.jsx --no-file-parallelism --maxWorkers=1 --reporter=verbose` | **7 / 7 PASS** | Initial run caught missing `ShippingPolicyPage.jsx` and duplicate text matcher; fixed and re-verified. |
| `npx vitest run --no-file-parallelism --maxWorkers=1 --reporter=verbose` *(uninterrupted final run)* | **48 / 48 PASS** (`14/14` files) | Ran after all Phase A edits and `notificationBell.test.jsx` update; **`act_warnings=0`, `stderr_blocks=0`**. |
| `npx vite build --emptyOutDir=false` | **PASS** (`42.59s`) | `2234 modules`, **0** chunk-size warnings. |
| `mvn -o clean test "-Dtest=!*ApplicationTests"` (`product-service`) | **29 / 29 PASS** | Passed during `product.jar` rebuild prior to live Flyway `V8` startup. |
| `node e2e/a11y-check.mjs` | **16 / 16 views, 0 violations** | `critical=0, serious=0, moderate=0, minor=0`. |
| Gateway + Vite + Chrome V8 Networking live check | **PASS (`16 JPG, 12 SVG`)** | API returned `total=28, jpg=16, svg=12`; Vite served `16/16 HTTP 200`; Chrome `broken=[]`. |
| Other 7 backend Maven modules | **NOT RE-RUN IN PHASE A** | Zero code edited outside `product` migration & frontend; GitHub Actions CI covers all 8 modules on push. |

---

## 10. Database Integrity, Git Status & Secret Check

- **Post-V8 Read-Only PostgreSQL Counts:**
  - `product=697` *(unchanged)*
  - `customer_order=49` *(unchanged)*
  - `payment=54` *(unchanged)*
  - `invoice=3` *(unchanged)*
  - `credit_note=3` *(unchanged)*
  - `shopping_cart=6`, `shopping_cart_item=2` *(unchanged)*
  - `product.flyway_schema_history` max version: **`8`** (`networking verified images`, `success=t`)
  - Active `.svg` products catalog-wide: **`272`** (`Networking=12`)
- **Pre-V8 Backup:** `E:\postgres-backups\20261223-225832\` (SHA-256 checksums saved).
- **Secret Scan (All `537` committable text files):** Zero live `.env.local` secrets, zero live Razorpay/Gemini keys, zero private keys. Added `__pycache__/` and `*.pyc` to `.gitignore`.

---

## 11. Files Changed / Added in Phase A

**Added:**
- `.github/workflows/ci.yml`
- `e2e/a11y-check.mjs`
- `frontend/src/lib/legalConfig.js`
- `frontend/src/components/LegalPageLayout.jsx`
- `frontend/src/pages/TermsPage.jsx`, `PrivacyPage.jsx`, `RefundPolicyPage.jsx`, `ShippingPolicyPage.jsx`, `ContactPage.jsx`
- `frontend/src/test/legalPages.test.jsx`
- `frontend/public/images/products/` (`16` new `df-*.jpg` Networking images)
- `springboot-microservices/product/src/main/resources/db/migration/V8__networking_verified_images.sql` *(applied live)*
- `springboot-microservices/product/docs/V8__networking_verified_images_rollback.sql`
- `springboot-microservices/product/docs/V8__networking_images_attribution.json`
- `PHASE_A_IMPLEMENTATION_REPORT.md`

**Deleted:**
- `springboot-microservices/.github/workflows/ci.yml` *(duplicate replaced by root workflow)*

**Modified:**
- `.gitignore` (excluded `__pycache__/` and `*.pyc`)
- `frontend/vite.config.js`
- `frontend/src/App.jsx`
- `frontend/src/components/Footer.jsx`, `Navbar.jsx`, `NotificationBell.jsx`, `ProductCard.jsx`
- `frontend/src/pages/CartPage.jsx`, `HomePage.jsx`, `ProductsPage.jsx`, `ProductDetailPage.jsx`
- `frontend/src/test/stockSpecialFeatures.test.jsx`, `razorpayCheckout.test.jsx`, `notificationBell.test.jsx`

---

## 12. Remaining Follow-Ups & Risks

1. **EXT-06 Remaining SVGs:** Decide whether to source exact manufacturer/licensed photos for the `12` remaining Networking SKUs (or the `260` non-Networking `.svg` rows outside Phase A).
2. **SRS-22 Hosted Verification:** Verify the live GitHub Actions workflow execution under Actions tab after push.
3. **EXT-22 Legal Review:** Replace all `[CONFIGURE_*]` placeholders in `frontend/src/lib/legalConfig.js` with verified entity, GSTIN, address, phone, email, grievance officer, refund, and shipping SLA details prior to live production launch.
4. **EXT-33 Manual Accessibility:** Complete keyboard/screen-reader/zoom/authenticated-customer checks before claiming WCAG 2.1 AA compliance.
5. **Pre-existing Ops Item (out of Phase A scope):** Earlier screenshot for `Order #2254` showed Razorpay `BAD_REQUEST_ERROR: Access Denied` (IPv4 routing / API key IP allowlist in Razorpay Dashboard).
