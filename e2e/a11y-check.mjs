// Automated WCAG accessibility check via axe-core + Playwright in real headless Google Chrome.
// Does NOT modify any backend data, does NOT expose credentials, reuses installed Chrome.
// Usage: node e2e/a11y-check.mjs

import fs from 'node:fs'
import path from 'node:path'
import { createRequire } from 'node:module'

const require = createRequire(import.meta.url)
const { chromium } = require('E:/ecommerce-e2e/node_modules/playwright-core')
const AXE_PATH = 'E:/ecommerce-e2e/node_modules/axe-core/axe.min.js'

const BASE_URL = (process.env.FRONTEND_URL || 'http://localhost:5174').replace(/\/+$/, '')
const SHOT_DIR = 'C:/Users/ELCOT/.gemini/antigravity/brain/2db08974-a306-4fe0-bf46-c20db8796e7b/scratch/a11y-screenshots'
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

if (!CHROME_EXE || !fs.existsSync(AXE_PATH)) {
  console.error('Missing Chrome or axe-core at', AXE_PATH)
  process.exit(2)
}

const axeSource = fs.readFileSync(AXE_PATH, 'utf8')

async function runAxe(page, label, opts = {}) {
  await page.waitForLoadState('networkidle', { timeout: 12000 }).catch(() => {})
  await page.waitForTimeout(opts.waitMs ?? 800)
  await page.addScriptTag({ content: axeSource })
  const res = await page.evaluate(async () => {
    return await window.axe.run(document, {
      runOnly: {
        type: 'tag',
        values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'],
      },
    })
  })
  const counts = { critical: 0, serious: 0, moderate: 0, minor: 0 }
  const summary = res.violations.map((v) => {
    counts[v.impact || 'minor'] = (counts[v.impact || 'minor'] || 0) + 1
    return {
      id: v.id,
      impact: v.impact,
      help: v.help,
      nodes: v.nodes.length,
      targets: v.nodes.slice(0, 3).map((n) => n.target.join(' ')),
      sampleHtml: v.nodes.slice(0, 2).map((n) => (n.html || '').slice(0, 140)),
    }
  })
  console.log(
    `[${counts.critical + counts.serious === 0 ? 'OK  ' : 'FIND'}] ${label}: ${res.violations.length} rules (crit=${counts.critical}, ser=${counts.serious}, mod=${counts.moderate}, min=${counts.minor}) | passes=${res.passes.length}`
  )
  for (const s of summary) {
    if (s.impact === 'critical' || s.impact === 'serious') {
      console.log(`   - [${s.impact}] ${s.id} (${s.nodes}x): ${s.help} -> ${s.targets.join(' | ')}`)
    }
  }
  return { label, counts, totalViolations: res.violations.length, passes: res.passes.length, violations: summary }
}

async function main() {
  const report = []
  const browser = await chromium.launch({
    executablePath: CHROME_EXE,
    headless: true,
    args: ['--no-sandbox', '--disable-dev-shm-usage', '--disable-gpu'],
  })

  try {
    // Guest desktop context
    const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
    const page = await ctx.newPage()

    const guestRoutes = [
      { label: 'Home (Light 1440px)', route: '/', waitMs: 1200 },
      { label: 'Products Catalog', route: '/products', waitMs: 1000 },
      { label: 'Product Detail (#1)', route: '/products/1', waitMs: 900 },
      { label: 'Cart Page', route: '/cart', waitMs: 800 },
      { label: 'Login Page', route: '/login', waitMs: 700 },
      { label: 'Register Page', route: '/register', waitMs: 700 },
      { label: 'Legal: Terms', route: '/terms', waitMs: 600 },
      { label: 'Legal: Privacy', route: '/privacy', waitMs: 600 },
      { label: 'Legal: Refund Policy', route: '/refund-policy', waitMs: 600 },
      { label: 'Legal: Shipping Policy', route: '/shipping-policy', waitMs: 600 },
      { label: 'Legal: Contact', route: '/contact', waitMs: 600 },
    ]

    for (const r of guestRoutes) {
      await page.goto(`${BASE_URL}${r.route}`, { waitUntil: 'domcontentloaded', timeout: 25000 })
      report.push(await runAxe(page, r.label, { waitMs: r.waitMs }))
      if (r.route === '/refund-policy') {
        await page.screenshot({ path: path.join(SHOT_DIR, 'legal-refund-desktop.png'), fullPage: false })
      }
      if (r.route === '/contact') {
        await page.screenshot({ path: path.join(SHOT_DIR, 'legal-contact-desktop.png'), fullPage: false })
      }
    }

    // Toggle Dark Mode on Home
    await page.goto(`${BASE_URL}/`, { waitUntil: 'domcontentloaded', timeout: 25000 })
    await page.waitForTimeout(900)
    await page.evaluate(() => {
      document.documentElement.classList.add('dark')
      localStorage.setItem('theme', 'dark')
    })
    await page.waitForTimeout(400)
    report.push(await runAxe(page, 'Home (Dark 1440px)', { waitMs: 500 }))

    // Check Legal page in Dark Mode too
    await page.goto(`${BASE_URL}/refund-policy`, { waitUntil: 'domcontentloaded', timeout: 25000 })
    await page.evaluate(() => {
      document.documentElement.classList.add('dark')
    })
    report.push(await runAxe(page, 'Legal: Refund Policy (Dark)', { waitMs: 400 }))
    await ctx.close()

    // Mobile context (390x844)
    const mCtx = await browser.newContext({ viewport: { width: 390, height: 844 } })
    const mPage = await mCtx.newPage()
    await mPage.goto(`${BASE_URL}/`, { waitUntil: 'domcontentloaded', timeout: 25000 })
    report.push(await runAxe(mPage, 'Home (Mobile 390px)', { waitMs: 1000 }))
    await mPage.goto(`${BASE_URL}/refund-policy`, { waitUntil: 'domcontentloaded', timeout: 25000 })
    report.push(await runAxe(mPage, 'Legal: Refund Policy (Mobile 390px)', { waitMs: 600 }))
    await mPage.screenshot({ path: path.join(SHOT_DIR, 'legal-refund-mobile.png'), fullPage: false })
    await mCtx.close()

    // Admin Dashboard (authenticated via UI login; secrets stay in memory)
    const adminEmail = env.ADMIN_BOOTSTRAP_EMAIL
    const adminPassword = env.ADMIN_BOOTSTRAP_PASSWORD
    if (adminEmail && adminPassword) {
      const aCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
      const aPage = await aCtx.newPage()
      await aPage.goto(`${BASE_URL}/login`, { waitUntil: 'domcontentloaded', timeout: 25000 })
      await aPage.waitForTimeout(600)
      await aPage.fill('input[type="email"]', adminEmail)
      await aPage.fill('input[type="password"]', adminPassword)
      await aPage.click('button[type="submit"]')
      await aPage.waitForURL((url) => url.pathname.startsWith('/admin') || url.pathname === '/account', { timeout: 15000 }).catch(() => {})
      if (!aPage.url().includes('/admin')) {
        await aPage.goto(`${BASE_URL}/admin`, { waitUntil: 'domcontentloaded', timeout: 25000 })
      }
      await aPage.waitForTimeout(1800)
      report.push(await runAxe(aPage, 'Admin Dashboard (1440px)', { waitMs: 1200 }))
      await aCtx.close()
    } else {
      console.log('[SKIP] Admin Dashboard — bootstrap credentials not set in .env.local')
    }
  } finally {
    await browser.close()
  }

  const outPath = 'C:/Users/ELCOT/.gemini/antigravity/brain/2db08974-a306-4fe0-bf46-c20db8796e7b/scratch/a11y-report.json'
  fs.writeFileSync(outPath, JSON.stringify(report, null, 2))

  const totals = report.reduce(
    (acc, r) => ({
      pages: acc.pages + 1,
      critical: acc.critical + r.counts.critical,
      serious: acc.serious + r.counts.serious,
      moderate: acc.moderate + r.counts.moderate,
      minor: acc.minor + r.counts.minor,
    }),
    { pages: 0, critical: 0, serious: 0, moderate: 0, minor: 0 }
  )
  console.log('\n=== AXE SUMMARY ===')
  console.log(JSON.stringify(totals))
  console.log('Saved:', outPath)
}

main().catch((err) => {
  console.error(err)
  process.exit(1)
})
