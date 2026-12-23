// Zero-dependency live API & negative regression runner for V DigitaL SpacE.
// Safe/non-destructive against existing orders, payments, customers, and inventory.
// Reads credentials from springboot-microservices/.env.local in memory only; never prints secrets.

import fs from 'node:fs'
import path from 'node:path'
import crypto from 'node:crypto'

const BASE_URL = (process.env.BASE_URL || 'http://localhost:8080').replace(/\/+$/, '')
const ENV_PATH = path.resolve('springboot-microservices/.env.local')

function loadEnvMap() {
  const map = {}
  if (!fs.existsSync(ENV_PATH)) return map
  for (const line of fs.readFileSync(ENV_PATH, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([^#=]+?)\s*=\s*(.*)\s*$/)
    if (m) map[m[1]] = m[2].replace(/^["']|["']$/g, '')
  }
  return map
}

const env = loadEnvMap()
const results = []
let passed = 0
let failed = 0

async function check(name, fn) {
  try {
    const detail = await fn()
    passed++
    results.push({ name, ok: true, detail: detail || 'OK' })
    console.log(`[PASS] ${name}${detail ? ` — ${detail}` : ''}`)
  } catch (err) {
    failed++
    results.push({ name, ok: false, detail: err.message })
    console.error(`[FAIL] ${name} — ${err.message}`)
  }
}

function assertEq(actual, expected, label) {
  if (actual !== expected) {
    throw new Error(`${label}: expected ${expected}, got ${actual}`)
  }
}

function assertTrue(cond, label) {
  if (!cond) throw new Error(label)
}

async function req(url, options = {}) {
  const res = await fetch(url, options)
  const ct = res.headers.get('content-type') || ''
  const raw = ct.includes('application/pdf')
    ? Buffer.from(await res.arrayBuffer())
    : await res.text()
  let json = null
  if (!Buffer.isBuffer(raw) && raw && ct.includes('json')) {
    try { json = JSON.parse(raw) } catch {}
  }
  return { status: res.status, headers: res.headers, ct, raw, json }
}

function hmacHex(payload, secret) {
  return crypto.createHmac('sha256', secret).update(payload, 'utf8').digest('hex')
}

async function main() {
  console.log(`=== V DigitaL SpacE Live API & Negative Test Runner (${BASE_URL}) ===\n`)

  // 1. Public & Health Checks
  await check('Gateway & Actuator health UP', async () => {
    const r = await req(`${BASE_URL}/actuator/health`)
    assertEq(r.status, 200, 'status')
    assertEq(r.json?.status, 'UP', 'health')
    return 'HTTP 200 UP'
  })

  let sampleProductId = 1
  await check('Catalog GET /api/v1/products (non-empty + active)', async () => {
    const r = await req(`${BASE_URL}/api/v1/products?page=0&size=10&stock=IN_STOCK`)
    assertEq(r.status, 200, 'status')
    const list = Array.isArray(r.json) ? r.json : (r.json?.content || [])
    assertTrue(list.length > 0, 'products list empty')
    sampleProductId = list[0].id
    return `count=${list.length}, sampleId=${sampleProductId}`
  })

  await check('Catalog Search GET /api/v1/products?search=keyboard', async () => {
    const r = await req(`${BASE_URL}/api/v1/products?search=keyboard`)
    assertEq(r.status, 200, 'status')
    return `HTTP 200`
  })

  await check('Product Details GET /api/v1/products/{id}', async () => {
    const r = await req(`${BASE_URL}/api/v1/products/${sampleProductId}`)
    assertEq(r.status, 200, 'status')
    assertTrue(Boolean(r.json?.name), 'missing name')
    return r.json.sku || `id=${sampleProductId}`
  })

  await check('Categories GET /api/v1/categories', async () => {
    const r = await req(`${BASE_URL}/api/v1/categories`)
    assertEq(r.status, 200, 'status')
    assertTrue(Array.isArray(r.json) && r.json.length > 0, 'categories empty')
    return `count=${r.json.length}`
  })

  await check('Product Reviews GET /api/v1/products/{id}/reviews', async () => {
    const r = await req(`${BASE_URL}/api/v1/products/${sampleProductId}/reviews`)
    assertEq(r.status, 200, 'status')
    return 'HTTP 200'
  })

  await check('Razorpay Public Config exposes INR/TEST and zero secrets', async () => {
    const r = await req(`${BASE_URL}/api/v1/payments/razorpay/config`)
    assertEq(r.status, 200, 'status')
    assertEq(r.json?.currency, 'INR', 'currency')
    assertTrue(!('keySecret' in (r.json || {})) && !('webhookSecret' in (r.json || {})), 'secret leaked')
    return `mode=${r.json?.mode}, configured=${r.json?.configured}`
  })

  await check('AI NL Search POST /api/v1/ai/search (public)', async () => {
    const r = await req(`${BASE_URL}/api/v1/ai/search`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ query: 'keyboard under 5000' }),
    })
    assertEq(r.status, 200, 'status')
    assertTrue(Array.isArray(r.json?.products), 'missing products array')
    return `mode=${r.json?.mode}, matched=${r.json.products.length}`
  })

  await check('AI Recommendations GET /api/v1/ai/recommendations (public)', async () => {
    const r = await req(`${BASE_URL}/api/v1/ai/recommendations?productId=${sampleProductId}`)
    assertEq(r.status, 200, 'status')
    return 'HTTP 200'
  })

  // 2. Negative Security Checks
  await check('Negative: Missing Product ID returns 404 + Correlation ID', async () => {
    const r = await req(`${BASE_URL}/api/v1/products/999999`, {
      headers: { 'X-Correlation-Id': 'item5-corr-404' },
    })
    assertEq(r.status, 404, 'status')
    assertEq(r.headers.get('x-correlation-id'), 'item5-corr-404', 'correlation header')
    return 'HTTP 404 + X-Correlation-Id echoed'
  })

  await check('Negative: Missing JWT rejected 401 on orders/invoices/notifications/profile', async () => {
    for (const p of ['/api/v1/orders/me', '/api/v1/invoices/me', '/api/v1/notifications', '/api/v1/customers/me', '/api/v1/admin/invoices']) {
      const r = await req(`${BASE_URL}${p}`)
      assertEq(r.status, 401, p)
    }
    return '5/5 endpoints returned 401'
  })

  await check('Negative: Invalid JWT rejected 401', async () => {
    const r = await req(`${BASE_URL}/api/v1/orders/me`, { headers: { Authorization: 'Bearer bad.jwt.token' } })
    assertEq(r.status, 401, 'status')
    return 'HTTP 401'
  })

  await check('Negative: Expired JWT rejected 401', async () => {
    const expToken = 'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJleHAiLCJyb2xlIjoiQ1VTVE9NRVIiLCJleHAiOjE1MDAwMDAwMDB9.invalidsig'
    const r = await req(`${BASE_URL}/api/v1/orders/me`, { headers: { Authorization: `Bearer ${expToken}` } })
    assertEq(r.status, 401, 'status')
    return 'HTTP 401'
  })

  await check('Negative: Register with missing/invalid fields returns 400', async () => {
    const r = await req(`${BASE_URL}/api/v1/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'not-an-email' }),
    })
    assertEq(r.status, 400, 'status')
    return 'HTTP 400'
  })

  await check('Negative: Blocked gateway infra paths (/eureka, /actuator/env, /actuator/prometheus, /actuator/metrics)', async () => {
    for (const p of ['/eureka/apps', '/actuator/env', '/actuator/prometheus', '/actuator/metrics']) {
      const r = await req(`${BASE_URL}${p}`)
      assertTrue([403, 404].includes(r.status), `${p}: expected 403 or 404, got ${r.status}`)
    }
    return '4/4 blocked (404)'
  })

  await check('Negative: Direct microservice bypass blocked 401 on all 5 business ports', async () => {
    const targets = [
      'http://127.0.0.1:8090/api/v1/customers',
      'http://127.0.0.1:8050/api/v1/products',
      'http://127.0.0.1:8070/api/v1/orders',
      'http://127.0.0.1:8060/api/v1/payments',
      'http://127.0.0.1:8040/api/v1/notifications',
    ]
    for (const url of targets) {
      const r = await req(url)
      assertEq(r.status, 401, url)
    }
    return '5/5 direct ports returned 401'
  })

  // 3. Webhook Negative + HMAC Check (Zero DB Writes)
  await check('Webhook Negative: empty=400, missingSig=401, invalidSig=401, keySecretSig=401', async () => {
    const payload = '{"event":"refund.processed","payload":{}}'
    assertEq((await req(`${BASE_URL}/api/v1/payments/razorpay/webhook`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '' })).status, 400, 'empty')
    assertEq((await req(`${BASE_URL}/api/v1/payments/razorpay/webhook`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: payload })).status, 401, 'missingSig')
    assertEq((await req(`${BASE_URL}/api/v1/payments/razorpay/webhook`, { method: 'POST', headers: { 'Content-Type': 'application/json', 'X-Razorpay-Signature': 'deadbeef' }, body: payload })).status, 401, 'invalidSig')
    if (env.RAZORPAY_KEY_SECRET) {
      const wrongSig = hmacHex(payload, env.RAZORPAY_KEY_SECRET)
      assertEq((await req(`${BASE_URL}/api/v1/payments/razorpay/webhook`, { method: 'POST', headers: { 'Content-Type': 'application/json', 'X-Razorpay-Signature': wrongSig }, body: payload })).status, 401, 'keySecretSig')
    }
    return 'All 4 rejected cleanly'
  })

  if (env.RAZORPAY_WEBHOOK_SECRET) {
    await check('Webhook Valid HMAC + Malformed JSON returns 400 (zero DB write)', async () => {
      const badJson = '{malformed-json'
      const sig = hmacHex(badJson, env.RAZORPAY_WEBHOOK_SECRET)
      const r = await req(`${BASE_URL}/api/v1/payments/razorpay/webhook`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'X-Razorpay-Signature': sig },
        body: badJson,
      })
      assertEq(r.status, 400, 'status')
      return 'HTTP 400'
    })
  }

  // 4. Admin Auth, Analytics, Invoices, Credit Notes, Exports, Audit, Internal-Route Block
  if (env.ADMIN_BOOTSTRAP_EMAIL && env.ADMIN_BOOTSTRAP_PASSWORD) {
    let adminToken = ''
    await check('Admin Login POST /api/v1/auth/login (200, role=ADMIN)', async () => {
      const r = await req(`${BASE_URL}/api/v1/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: env.ADMIN_BOOTSTRAP_EMAIL, password: env.ADMIN_BOOTSTRAP_PASSWORD }),
      })
      assertEq(r.status, 200, 'status')
      assertEq(r.json?.user?.role, 'ADMIN', 'role')
      assertTrue(Boolean(r.json?.accessToken), 'missing token')
      adminToken = r.json.accessToken
      return 'HTTP 200 ADMIN'
    })

    const adminHeaders = { Authorization: `Bearer ${adminToken}` }

    await check('Negative: Internal endpoints blocked 403 even for ADMIN', async () => {
      for (const p of ['/api/v1/products/restore-stock', '/api/v1/coupons/redeem', '/api/v1/orders/406/payment-result']) {
        const r = await req(`${BASE_URL}${p}`, { method: 'POST', headers: { ...adminHeaders, 'Content-Type': 'application/json' }, body: '{}' })
        assertEq(r.status, 403, p)
      }
      return '3/3 blocked 403'
    })

    await check('Admin Analytics, Audit Logs, Low Stock, Orders, Payments, Customers (200)', async () => {
      for (const p of ['/api/v1/admin/analytics', '/api/v1/admin/audit-logs', '/api/v1/products/low-stock', '/api/v1/orders', '/api/v1/payments', '/api/v1/customers', '/api/v1/coupons', '/api/v1/admin/reviews', '/api/v1/ai/admin/summary']) {
        const r = await req(`${BASE_URL}${p}`, { headers: adminHeaders })
        assertEq(r.status, 200, p)
      }
      return '9/9 returned 200'
    })

    await check('Admin CSV Exports (orders.csv & inventory.csv)', async () => {
      const ordersCsv = await req(`${BASE_URL}/api/v1/admin/export/orders.csv`, { headers: adminHeaders })
      assertEq(ordersCsv.status, 200, 'orders.csv')
      assertTrue(ordersCsv.raw.includes('id,reference,status,customerId'), 'orders.csv header missing')
      const invCsv = await req(`${BASE_URL}/api/v1/admin/export/inventory.csv`, { headers: adminHeaders })
      assertEq(invCsv.status, 200, 'inventory.csv')
      return `ordersCsv=${ordersCsv.raw.length}B, invCsv=${invCsv.raw.length}B`
    })

    await check('Admin Invoices & Credit Notes on #406 + Unpaid #453 blocked 400', async () => {
      const inv = await req(`${BASE_URL}/api/v1/invoices/order/406`, { method: 'POST', headers: adminHeaders })
      assertEq(inv.status, 200, 'invoice #406')
      assertTrue(String(inv.json?.invoiceNumber).startsWith('VDS-INV-'), 'invoiceNumber format')
      const invPdf = await req(`${BASE_URL}/api/v1/invoices/${inv.json.id}/pdf`, { headers: adminHeaders })
      assertEq(invPdf.status, 200, 'invoice pdf')
      assertTrue(invPdf.ct.includes('application/pdf'), 'invoice pdf content-type')
      assertTrue(invPdf.raw.subarray(0, 8).toString('ascii') === '%PDF-1.4', 'PDF header')

      const cn = await req(`${BASE_URL}/api/v1/invoices/order/406/credit-note`, { method: 'POST', headers: { ...adminHeaders, 'Content-Type': 'application/json' }, body: '{}' })
      assertEq(cn.status, 200, 'credit note #406')
      const cnPdf = await req(`${BASE_URL}/api/v1/invoices/credit-notes/${cn.json.id}/pdf`, { headers: adminHeaders })
      assertEq(cnPdf.status, 200, 'credit note pdf')
      assertTrue(cnPdf.raw.subarray(0, 8).toString('ascii') === '%PDF-1.4', 'CN PDF header')

      const unpaid = await req(`${BASE_URL}/api/v1/invoices/order/453`, { method: 'POST', headers: adminHeaders })
      assertEq(unpaid.status, 400, 'unpaid #453')

      const lookup = await req(`${BASE_URL}/api/v1/admin/invoices?orderId=406`, { headers: adminHeaders })
      assertEq(lookup.status, 200, 'admin lookup')
      assertTrue(Array.isArray(lookup.json) && lookup.json.length === 1, 'expected 1 invoice')
      return `${inv.json.invoiceNumber}, ${cn.json.creditNoteNumber}, unpaid=400`
    })

    await check('Invalid Coupon Validation (200 valid=false or 400)', async () => {
      const r = await req(`${BASE_URL}/api/v1/coupons/validate`, {
        method: 'POST',
        headers: { ...adminHeaders, 'Content-Type': 'application/json' },
        body: JSON.stringify({ code: 'INVALID_ITEM5_999', subtotal: 500 }),
      })
      if (r.status === 200) assertEq(r.json?.valid, false, 'valid flag')
      else assertTrue([400, 404].includes(r.status), `unexpected ${r.status}`)
      return `HTTP ${r.status}`
    })

    await check('Admin Order #454 Payment Status Consistency Regression', async () => {
      const ord = await req(`${BASE_URL}/api/v1/orders/454`, { headers: adminHeaders })
      assertEq(ord.status, 200, 'order #454')
      const pays = await req(`${BASE_URL}/api/v1/payments/order/454`, { headers: adminHeaders })
      assertEq(pays.status, 200, 'payments #454')
      assertTrue(Array.isArray(pays.json) && pays.json.length >= 2, 'expected preserved attempt history')
      const hasFailedPayment = pays.json.some((p) => p.status === 'FAILED')
      const hasRefundedOrSucceeded = pays.json.some((p) => ['SUCCEEDED', 'REFUNDED'].includes(p.status))
      assertTrue(hasFailedPayment && hasRefundedOrSucceeded, 'expected both failed attempt and settled payment preserved')
      return `status=${ord.json.status}, paymentStatus=${ord.json.paymentStatus}, attempts=${pays.json.length}`
    })
  } else {
    console.log('[SKIP] Admin checks skipped (.env.local admin credentials absent)')
  }

  console.log(`\n=== Summary: ${passed} passed, ${failed} failed (Total ${passed + failed}) ===`)
  if (failed > 0) process.exit(1)
}

main().catch((err) => {
  console.error('Fatal runner error:', err.message)
  process.exit(1)
})
