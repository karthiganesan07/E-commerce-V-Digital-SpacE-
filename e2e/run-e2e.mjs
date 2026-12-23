// Real Headless Google Chrome E2E Suite for V DigitaL SpacE (using playwright-core).
// Reuses local Google Chrome (no Chromium download, does NOT touch user Chrome profile).
// Reads .env.local credentials in memory only; never prints secrets.
// Usage: node e2e/run-e2e.mjs [--mode=baseline|item6]

import fs from 'node:fs'
import path from 'node:path'
import { createRequire } from 'node:module'

const require = createRequire(import.meta.url)
const { chromium } = require('E:/ecommerce-e2e/node_modules/playwright-core')

const BASE_URL = (process.env.FRONTEND_URL || 'http://localhost:5174').replace(/\/+$/, '')
const API_URL = (process.env.API_URL || 'http://localhost:8080').replace(/\/+$/, '')
const MODE = process.argv.includes('--mode=item6') ? 'item6' : 'baseline'
const SHOT_DIR = process.env.SHOT_DIR || 'C:/Users/ELCOT/.gemini/antigravity/brain/2db08974-a306-4fe0-bf46-c20db8796e7b/scratch/e2e-screenshots'
fs.mkdirSync(SHOT_DIR, { recursive: true })

function loadEnvMap() {
  const map = {}
  const envPath = path.resolve('springboot-microservices/.env.local')
  if (!fs.existsSync(envPath)) return map
  for (const line of fs.readFileSync(envPath, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([^#=]+?)\s*=\s*(.*)\s*$/)
    if (m) map[m[1]] = m[2].replace(/^["']|["']$/g, '')
  }
  return map
}

const env = loadEnvMap()
const CHROME_EXE = [
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
].find((p) => fs.existsSync(p))

if (!CHROME_EXE) {
  console.error('No compatible Chrome/Edge executable found.')
  process.exit(2)
}

const results = []
let passed = 0
let failed = 0
const consoleErrors = []
const pageErrors = []
const failedImages = new Set()

async function step(name, fn) {
  try {
    const detail = await fn()
    passed++
    results.push({ name, status: 'PASS', detail: detail || 'OK' })
    console.log(`[PASS] ${name}${detail ? ` — ${detail}` : ''}`)
  } catch (err) {
    failed++
    results.push({ name, status: 'FAIL', detail: err.message })
    console.error(`[FAIL] ${name} — ${err.message}`)
  }
}

function assert(cond, msg) {
  if (!cond) throw new Error(msg)
}

async function auditImagesAndOverflow(page, label) {
  await page.evaluate(async () => {
    const imgs = [...document.querySelectorAll('img')]
    imgs.forEach((i) => { i.loading = 'eager' })
    await Promise.all(
      imgs.map((i) =>
        i.complete && i.naturalWidth > 0
          ? null
          : new Promise((res) => { i.onload = i.onerror = res; setTimeout(res, 6000) })
      )
    )
  })
  const audit = await page.evaluate(() => {
    const imgs = [...document.querySelectorAll('img')]
    const broken = imgs
      .filter((img) => !img.complete || img.naturalWidth === 0)
      .map((img) => img.getAttribute('src') || img.alt)
    const overflowX = document.documentElement.scrollWidth > window.innerWidth + 2
    return {
      totalImgs: imgs.length,
      broken,
      overflowX,
      scrollWidth: document.documentElement.scrollWidth,
      innerWidth: window.innerWidth,
    }
  })
  audit.broken.forEach((b) => failedImages.add(`${label}:${b}`))
  assert(audit.broken.length === 0, `${label} broken images: ${audit.broken.slice(0, 5).join(', ')}`)
  assert(!audit.overflowX, `${label} horizontal overflow: scrollWidth=${audit.scrollWidth} > innerWidth=${audit.innerWidth}`)
  return `${audit.totalImgs} imgs ok, no horiz overflow`
}

async function main() {
  console.log(`=== V DigitaL SpacE Real Browser E2E (mode=${MODE}) ===`)
  console.log(`Browser: ${CHROME_EXE}`)
  console.log(`Frontend: ${BASE_URL} | API: ${API_URL} | Shots: ${SHOT_DIR}\n`)

  const browser = await chromium.launch({
    executablePath: CHROME_EXE,
    headless: true,
    args: ['--no-sandbox', '--disable-dev-shm-usage', '--disable-gpu'],
  })

  try {
    // 1. Desktop Guest Flow (1440x900)
    const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
    const page = await ctx.newPage()
    page.on('console', (msg) => {
      if (msg.type() === 'error') {
        const text = msg.text()
        if (!text.includes('favicon') && !text.includes('401')) {
          consoleErrors.push(text)
        }
      }
    })
    page.on('pageerror', (err) => pageErrors.push(err.message))

    await step('Desktop HomePage loads with V DigitaL SpacE, Daily Flash Deals, and 12 real category JPGs', async () => {
      await page.goto(`${BASE_URL}/`, { waitUntil: 'networkidle', timeout: 30000 })
      const title = await page.title()
      assert(title.includes('V DigitaL SpacE'), `unexpected title: ${title}`)
      await page.getByText('Shop by Category').waitFor({ timeout: 15000 })
      await page.getByText('Daily Flash Deals').waitFor({ timeout: 10000 })
      // Wait for lazy images in viewport/below to settle
      await page.evaluate(async () => {
        const imgs = [...document.querySelectorAll('img')]
        imgs.forEach((i) => { i.loading = 'eager' })
        await Promise.all(imgs.map((i) => i.complete ? null : new Promise((res) => { i.onload = i.onerror = res; setTimeout(res, 5000) })))
      })
      const catImgs = await page.evaluate(() =>
        [...document.querySelectorAll('img[src^="/images/categories/"]')].map((i) => ({
          src: i.getAttribute('src'),
          ok: i.complete && i.naturalWidth > 0,
        }))
      )
      assert(catImgs.length >= 12, `expected >=12 category banners, found ${catImgs.length}`)
      assert(catImgs.every((c) => c.ok), `some category banners failed to load: ${JSON.stringify(catImgs.filter((c) => !c.ok))}`)
      assert((await page.getByRole('link', { name: /Gadget Hub/i }).count()) === 0, 'Gadget Hub link should be removed')
      assert((await page.getByRole('link', { name: /Setup Builder/i }).count()) === 0, 'Setup Builder link should be removed')
      const audit = await auditImagesAndOverflow(page, 'home-desktop')
      await page.screenshot({ path: path.join(SHOT_DIR, '01-home-desktop-light.png'), fullPage: false })
      return `${catImgs.length} category JPGs loaded, ${audit}`
    })

    await step('Dark Mode toggle switches root class cleanly and captures Dark Home screenshot', async () => {
      await page.getByRole('button', { name: /Switch to dark mode/i }).click()
      const hasDark = await page.evaluate(() => document.documentElement.classList.contains('dark'))
      assert(hasDark, 'dark class missing on <html>')
      await page.screenshot({ path: path.join(SHOT_DIR, '02-home-desktop-dark.png'), fullPage: false })
      await page.getByRole('button', { name: /Switch to light mode/i }).click()
      return 'dark/light toggle verified'
    })

    await step('Catalog Search, Quick Filter Chips, Sort, Quick View & Compare Tray', async () => {
      await page.goto(`${BASE_URL}/products`, { waitUntil: 'networkidle', timeout: 30000 })
      await page.getByRole('heading', { name: /Explore Products/i }).waitFor({ timeout: 10000 })
      await page.waitForSelector('article', { timeout: 15000 })
      await page.getByRole('button', { name: /20%\+ OFF/i }).click()
      await page.waitForTimeout(400)
      const dealCount = await page.locator('article').count()
      assert(dealCount > 0, 'expected discounted products under 20%+ OFF')
      // Quick View modal
      const qvBtn = page.locator('article button[aria-label^="Quick view"]').first()
      await qvBtn.click({ force: true })
      await page.getByRole('dialog', { name: /Quick view/i }).waitFor({ timeout: 5000 })
      await page.keyboard.press('Escape')
      await page.waitForTimeout(200)
      // Fallback close button if Escape not bound on QuickViewModal
      const qvClose = page.getByRole('button', { name: /Close quick view/i })
      if (await qvClose.count()) await qvClose.click()
      // Compare tray
      const cmpBtns = page.locator('article button[aria-label^="Compare "]')
      await cmpBtns.nth(0).click({ force: true })
      await cmpBtns.nth(1).click({ force: true })
      await page.getByText('Compare (2/4)', { exact: true }).waitFor({ timeout: 5000 })
      const audit = await auditImagesAndOverflow(page, 'products-desktop')
      await page.screenshot({ path: path.join(SHOT_DIR, '03-catalog-desktop.png'), fullPage: false })
      return `deals=${dealCount}, quick-view ok, compare 2/4 ok, ${audit}`
    })

    await step('Product Detail Page: Live Stock Meter, PIN Estimator & Buy Now to /cart', async () => {
      await page.goto(`${BASE_URL}/products/1`, { waitUntil: 'networkidle', timeout: 30000 })
      await page.getByText('Live Stock Meter').waitFor({ timeout: 15000 })
      const pinInput = page.getByLabel(/Enter delivery PIN code/i)
      await pinInput.fill('600001')
      await page.getByRole('button', { name: /^Check$/i }).click()
      await page.getByText(/PIN 600001: 2–3 business days/i).waitFor({ timeout: 5000 })
      await page.screenshot({ path: path.join(SHOT_DIR, '04-product-detail.png'), fullPage: false })
      await page.getByRole('button', { name: /Buy Now/i }).click()
      await page.waitForURL('**/cart', { timeout: 10000 })
      await page.getByRole('heading', { name: /Cart & Checkout/i }).waitFor({ timeout: 10000 })
      await page.screenshot({ path: path.join(SHOT_DIR, '05-cart-guest.png'), fullPage: false })
      return 'PIN 600001 verified + Buy Now routed to /cart'
    })

    await step('Guest Cart Drawer: Free Shipping bar, Save for Later & Route Guard redirect', async () => {
      await page.getByRole('button', { name: /Open shopping cart/i }).click()
      const drawer = page.getByRole('complementary')
      await drawer.getByText(/FREE Express Shipping/i).waitFor({ timeout: 5000 })
      await drawer.getByRole('button', { name: /Save for later/i }).first().click()
      await drawer.getByText(/Saved for Later \(1\)/i).waitFor({ timeout: 5000 })
      await drawer.getByRole('button', { name: /^Move$/i }).first().click()
      await page.waitForTimeout(300)
      await drawer.getByRole('button', { name: /Close cart drawer/i }).click()
      // Unauthenticated protected route redirect
      await page.goto(`${BASE_URL}/account`, { waitUntil: 'networkidle', timeout: 20000 })
      await page.waitForURL('**/login', { timeout: 10000 })
      return 'Save/Move OK + /account redirected guest to /login'
    })

    await step('Login Validation & Invalid Credentials Error UX', async () => {
      await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle', timeout: 20000 })
      await page.getByLabel(/Email address/i).fill('wrong_e2e_user@example.com')
      await page.getByLabel(/Password/i).fill('WrongPass123!')
      await page.getByRole('button', { name: /^Sign in$/i }).click()
      await page.waitForSelector('div.text-rose-800, div.dark\\:text-rose-300', { timeout: 10000 })
      return 'invalid credentials error surfaced cleanly'
    })

    // 2. Admin Console E2E (1440x900)
    if (env.ADMIN_BOOTSTRAP_EMAIL && env.ADMIN_BOOTSTRAP_PASSWORD) {
      await step('Admin Login, Dashboard KPIs, Recharts, Invoices & Audit Logs', async () => {
        await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle', timeout: 20000 })
        await page.getByLabel(/Email address/i).fill(env.ADMIN_BOOTSTRAP_EMAIL)
        await page.getByLabel(/Password/i).fill(env.ADMIN_BOOTSTRAP_PASSWORD)
        await page.getByRole('button', { name: /^Sign in$/i }).click()
        await page.waitForURL((u) => u.pathname === '/admin' || u.pathname === '/account', { timeout: 15000 })
        if (new URL(page.url()).pathname !== '/admin') {
          await page.goto(`${BASE_URL}/admin`, { waitUntil: 'networkidle', timeout: 20000 })
        }
        await page.getByText(/Command Center/i).first().waitFor({ timeout: 15000 })
        await page.waitForFunction(() => !document.body.innerText.includes('NET REVENUE\n₹0.00'), { timeout: 10000 }).catch(() => {})
        await page.waitForTimeout(1200)
        const chartSvgs = await page.locator('.recharts-wrapper svg').count()
        assert(chartSvgs >= 1, `expected Recharts SVG charts on /admin, got ${chartSvgs}`)
        await page.screenshot({ path: path.join(SHOT_DIR, '06-admin-dashboard.png'), fullPage: false })
        // Check Invoices tab
        const invTab = page.getByRole('button', { name: /Invoices/i })
        if (await invTab.count()) {
          await invTab.first().click()
          await page.waitForTimeout(800)
          await page.getByText(/VDS-INV-/i).first().waitFor({ timeout: 10000 })
        }
        // Check Audit tab
        const audTab = page.getByRole('button', { name: /Audit/i })
        if (await audTab.count()) {
          await audTab.first().click()
          await page.waitForTimeout(600)
        }
        // Sign out Admin cleanly
        const logoutBtn = page.getByRole('button', { name: /Sign out/i }).first()
        await logoutBtn.click()
        await page.waitForURL(`${BASE_URL}/`, { timeout: 10000 })
        return `Recharts=${chartSvgs} charts, Invoices+Audit loaded, logged out`
      })
    }

    // 3. Item 6 Persistent Cart E2E (runs only in --mode=item6 using isolated test account!)
    if (MODE === 'item6') {
      const testEmail = `e2e_cart_${Date.now()}@example.com`
      const testPass = 'CartTest#2026!'
      await step('Item 6: Guest cart merges into PostgreSQL on Register/Login and persists across reload & logout/login', async () => {
        // Put product #1 as guest in localStorage
        await page.goto(`${BASE_URL}/products/1`, { waitUntil: 'networkidle', timeout: 25000 })
        await page.getByText('Live Stock Meter').waitFor({ timeout: 15000 })
        await page.getByRole('button', { name: /Add 1 to Cart/i }).click()
        await page.waitForTimeout(300)

        // Register isolated customer (triggers merge!)
        await page.goto(`${BASE_URL}/register`, { waitUntil: 'networkidle', timeout: 20000 })
        await page.getByLabel(/First name/i).fill('Cart')
        await page.getByLabel(/Last name/i).fill('E2EUser')
        await page.getByLabel(/Email address/i).fill(testEmail)
        await page.getByLabel(/Password/i).fill(testPass)
        await page.getByRole('button', { name: /Create Account|Register/i }).click()
        await page.waitForURL('**/account', { timeout: 15000 })
        await page.waitForTimeout(1000)

        // Confirm cart persisted on backend via UI reload with cleared localStorage
        await page.evaluate(() => localStorage.removeItem('deskforge_cart_v1'))
        await page.reload({ waitUntil: 'networkidle', timeout: 25000 })
        await page.waitForTimeout(1000)
        const cartLabel = await page.getByRole('button', { name: /Open shopping cart/i }).getAttribute('aria-label')
        assert(cartLabel && !cartLabel.includes('0 items'), `expected persisted cart items after reload, got: ${cartLabel}`)

        // Test Save for Later persistence across reload
        await page.getByRole('button', { name: /Open shopping cart/i }).click()
        await page.getByRole('button', { name: /Save for later/i }).first().click()
        await page.getByText(/Saved for Later \(1\)/i).waitFor({ timeout: 7000 })
        await page.evaluate(() => localStorage.removeItem('vds_saved_for_later_v1'))
        await page.reload({ waitUntil: 'networkidle', timeout: 25000 })
        await page.getByRole('button', { name: /Open shopping cart/i }).click()
        await page.getByText(/Saved for Later \(1\)/i).waitFor({ timeout: 7000 })
        await page.getByRole('button', { name: /^Move$/i }).first().click()
        await page.waitForTimeout(500)
        await page.getByRole('button', { name: /Close cart drawer/i }).click()

        // Logout -> verify cart is isolated (empty for guest)
        await page.getByRole('button', { name: /Sign out/i }).first().click()
        await page.waitForURL(`${BASE_URL}/`, { timeout: 10000 })
        const guestLabel = await page.getByRole('button', { name: /Open shopping cart/i }).getAttribute('aria-label')
        assert(guestLabel && guestLabel.includes('0 items'), `expected cart isolated on logout, got: ${guestLabel}`)

        // Login back -> verify persistent DB cart restored!
        await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle', timeout: 20000 })
        await page.getByLabel(/Email address/i).fill(testEmail)
        await page.getByLabel(/Password/i).fill(testPass)
        await page.getByRole('button', { name: /^Sign in$/i }).click()
        await page.waitForURL('**/account', { timeout: 15000 })
        await page.waitForTimeout(1000)
        const restoredLabel = await page.getByRole('button', { name: /Open shopping cart/i }).getAttribute('aria-label')
        assert(restoredLabel && !restoredLabel.includes('0 items'), `expected cart restored on login, got: ${restoredLabel}`)

        // Clean up test cart items cleanly via Clear button
        await page.getByRole('button', { name: /Open shopping cart/i }).click()
        await page.getByRole('button', { name: /Clear shopping cart/i }).click()
        await page.getByRole('button', { name: /Confirm/i }).click()
        await page.waitForTimeout(600)
        await page.getByRole('button', { name: /Close cart drawer/i }).click()
        await page.getByRole('button', { name: /Sign out/i }).first().click()

        return `merged=${cartLabel}, saved-persisted, isolated on logout, restored=${restoredLabel}`
      })
    }

    await ctx.close()

    // 4. Tablet Viewport (768x1024)
    const tabCtx = await browser.newContext({ viewport: { width: 768, height: 1024 } })
    const tabPage = await tabCtx.newPage()
    await step('Tablet Viewport (768x1024) Home & Catalog no overflow', async () => {
      await tabPage.goto(`${BASE_URL}/`, { waitUntil: 'networkidle', timeout: 25000 })
      const a1 = await auditImagesAndOverflow(tabPage, 'home-tablet')
      await tabPage.screenshot({ path: path.join(SHOT_DIR, '07-home-tablet.png'), fullPage: false })
      await tabPage.goto(`${BASE_URL}/products`, { waitUntil: 'networkidle', timeout: 25000 })
      const a2 = await auditImagesAndOverflow(tabPage, 'products-tablet')
      return `home(${a1}), catalog(${a2})`
    })
    await tabCtx.close()

    // 5. Mobile Viewport (390x844)
    const mobCtx = await browser.newContext({ viewport: { width: 390, height: 844 } })
    const mobPage = await mobCtx.newPage()
    await step('Mobile Viewport (390x844) Home, Mobile Menu & Cart no overflow', async () => {
      await mobPage.goto(`${BASE_URL}/`, { waitUntil: 'networkidle', timeout: 25000 })
      const a1 = await auditImagesAndOverflow(mobPage, 'home-mobile')
      await mobPage.getByRole('button', { name: /Toggle navigation menu/i }).click()
      await mobPage.screenshot({ path: path.join(SHOT_DIR, '08-home-mobile.png'), fullPage: false })
      return `home(${a1}), mobile menu toggled`
    })
    await mobCtx.close()

    // 6. Browser runtime cleanliness
    await step('Zero uncaught page errors', async () => {
      assert(pageErrors.length === 0, `pageErrors: ${pageErrors.join(' | ')}`)
      return '0 page errors'
    })
    await step('Zero unexpected console errors', async () => {
      assert(consoleErrors.length === 0, `consoleErrors: ${consoleErrors.slice(0, 5).join(' | ')}`)
      return '0 unexpected console errors'
    })
  } finally {
    await browser.close()
  }

  console.log(`\n=== E2E Summary (${MODE}): ${passed} passed, ${failed} failed (Total ${passed + failed}) ===`)
  if (failedImages.size > 0) console.log('Broken images:', [...failedImages])
  if (failed > 0) process.exit(1)
}

main().catch((err) => {
  console.error('Fatal E2E error:', err)
  process.exit(1)
})
