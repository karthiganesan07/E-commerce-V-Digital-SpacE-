export const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'
).replace(/\/+$/, '')

export class ApiError extends Error {
  constructor(message, { status = 0, fieldErrors = null, correlationId = null, raw = null } = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
    this.correlationId = correlationId
    this.raw = raw
  }
}

let inMemoryAccessToken = null
let refreshHandler = null
let activeRefreshPromise = null

export function setAuthAccessToken(token) {
  inMemoryAccessToken = token || null
}

export function getAuthAccessToken() {
  return inMemoryAccessToken
}

export function registerAuthRefreshHandler(fn) {
  refreshHandler = fn
}

async function runSingleFlightRefresh() {
  if (!refreshHandler) return null
  if (!activeRefreshPromise) {
    activeRefreshPromise = Promise.resolve(refreshHandler()).finally(() => {
      activeRefreshPromise = null
    })
  }
  return activeRefreshPromise
}

async function parseBody(response) {
  const text = await response.text()
  if (!text) return null
  try {
    return JSON.parse(text)
  } catch {
    return text
  }
}

async function request(path, options = {}, { _retried = false } = {}) {
  const url = `${API_BASE_URL}${path}`
  const isAuthCookieRoute = path.startsWith('/api/v1/auth/')
  const headers = {
    ...(options.body ? { 'Content-Type': 'application/json' } : {}),
    ...(options.headers || {}),
  }

  if (inMemoryAccessToken && !headers.Authorization && !path.startsWith('/api/v1/auth/login') && !path.startsWith('/api/v1/auth/register')) {
    headers.Authorization = `Bearer ${inMemoryAccessToken}`
  }

  let response
  try {
    response = await fetch(url, {
      ...options,
      credentials: options.credentials ?? (isAuthCookieRoute ? 'include' : 'same-origin'),
      headers,
      body: options.body ? JSON.stringify(options.body) : undefined,
    })
  } catch {
    throw new ApiError(
      `Cannot reach backend API at ${API_BASE_URL}. Confirm the API Gateway and services are running.`,
      { status: 0 }
    )
  }

  if (response.status === 401 && !_retried && !isAuthCookieRoute && refreshHandler) {
    try {
      const nextToken = await runSingleFlightRefresh()
      if (nextToken) {
        return request(path, options, { _retried: true })
      }
    } catch {
      // Fall through to normal 401 error
    }
  }

  if (options.rawText) {
    const text = await response.text()
    if (!response.ok) {
      throw new ApiError(`Request failed (${response.status})`, { status: response.status, raw: text })
    }
    return text
  }

  const data = await parseBody(response)

  if (!response.ok) {
    let message = `Request failed (${response.status})`
    let fieldErrors = null
    let correlationId = null

    if (data && typeof data === 'object') {
      correlationId = data.correlationId || null
      if (data.fieldErrors && typeof data.fieldErrors === 'object') {
        fieldErrors = data.fieldErrors
      } else if (data.errors && typeof data.errors === 'object') {
        fieldErrors = data.errors
      }
      if (typeof data.message === 'string' && data.message.trim()) {
        message = data.message
      } else if (fieldErrors) {
        message = Object.values(fieldErrors).join(' · ')
      } else if (typeof data.error === 'string' && data.error.trim()) {
        message = data.error
      }
    } else if (typeof data === 'string' && data.trim()) {
      message = data.trim()
    }

    throw new ApiError(message, { status: response.status, fieldErrors, correlationId, raw: data })
  }

  return data
}

async function triggerPdfDownload(path, fallbackFilename, { _retried = false } = {}) {
  const url = `${API_BASE_URL}${path}`
  const headers = {}
  if (inMemoryAccessToken) {
    headers.Authorization = `Bearer ${inMemoryAccessToken}`
  }

  let response
  try {
    response = await fetch(url, {
      method: 'GET',
      credentials: 'same-origin',
      headers,
    })
  } catch {
    throw new ApiError(
      `Cannot reach backend API at ${API_BASE_URL}. Confirm the API Gateway and services are running.`,
      { status: 0 }
    )
  }

  if (response.status === 401 && !_retried && refreshHandler) {
    try {
      const nextToken = await runSingleFlightRefresh()
      if (nextToken) {
        return triggerPdfDownload(path, fallbackFilename, { _retried: true })
      }
    } catch {
      // Fall through to 401 error
    }
  }

  if (!response.ok) {
    const data = await parseBody(response)
    const msg = (data && typeof data === 'object' && data.message)
      ? data.message
      : `PDF download failed (${response.status})`
    throw new ApiError(msg, { status: response.status, raw: data })
  }

  const disposition = response.headers.get('content-disposition') || ''
  const match = disposition.match(/filename="?([^";]+)"?/i)
  const filename = match?.[1] || fallbackFilename
  const blob = await response.blob()
  const objectUrl = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = objectUrl
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(objectUrl)
  return filename
}

function buildQuery(params = {}) {
  const sp = new URLSearchParams()
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') {
      sp.set(k, String(v))
    }
  })
  const qs = sp.toString()
  return qs ? `?${qs}` : ''
}

export const api = {
  // Auth & Profile
  register: (payload) =>
    request('/api/v1/auth/register', { method: 'POST', body: payload, credentials: 'include' }),
  login: (payload) =>
    request('/api/v1/auth/login', { method: 'POST', body: payload, credentials: 'include' }),
  forgotPassword: (email) =>
    request('/api/v1/auth/forgot-password', { method: 'POST', body: { email } }),
  validateResetToken: (token) =>
    request(`/api/v1/auth/reset-password/validate${buildQuery({ token })}`),
  resetPassword: (payload) =>
    request('/api/v1/auth/reset-password', { method: 'POST', body: payload }),
  verifyEmail: (token) =>
    request(`/api/v1/auth/verify-email${buildQuery({ token })}`),
  resendVerification: (payload = {}) =>
    request('/api/v1/auth/resend-verification', { method: 'POST', body: payload }),
  resendMyVerification: () =>
    request('/api/v1/customers/me/resend-verification', { method: 'POST' }),
  getMyAddresses: () => request('/api/v1/customers/me/addresses'),
  createAddress: (payload) =>
    request('/api/v1/customers/me/addresses', { method: 'POST', body: payload }),
  updateAddress: (id, payload) =>
    request(`/api/v1/customers/me/addresses/${encodeURIComponent(id)}`, { method: 'PUT', body: payload }),
  deleteAddress: (id) =>
    request(`/api/v1/customers/me/addresses/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  setDefaultAddress: (id) =>
    request(`/api/v1/customers/me/addresses/${encodeURIComponent(id)}/default`, { method: 'PATCH' }),
  refreshSession: () =>
    request('/api/v1/auth/refresh', { method: 'POST', credentials: 'include' }, { _retried: true }),
  logout: () =>
    request('/api/v1/auth/logout', { method: 'POST', credentials: 'include' }, { _retried: true }),
  getMe: () => request('/api/v1/customers/me'),
  updateMe: (payload) => request('/api/v1/customers/me', { method: 'PUT', body: payload }),

  // Customers (Admin)
  getCustomers: () => request('/api/v1/customers'),
  getCustomerById: (id) => request(`/api/v1/customers/${encodeURIComponent(id)}`),
  deleteCustomer: (id) => request(`/api/v1/customers/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  // Catalog & Products
  getProducts: (params = {}) => request(`/api/v1/products${buildQuery(params)}`),
  getProductById: (id) => request(`/api/v1/products/${encodeURIComponent(id)}`),
  getLowStockProducts: () => request('/api/v1/products/low-stock'),
  createProduct: (payload) => request('/api/v1/products', { method: 'POST', body: payload }),
  updateProduct: (id, payload) =>
    request(`/api/v1/products/${encodeURIComponent(id)}`, { method: 'PUT', body: payload }),
  deleteProduct: (id) =>
    request(`/api/v1/products/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  restoreProduct: (id) =>
    request(`/api/v1/products/${encodeURIComponent(id)}/restore`, { method: 'PATCH' }),

  // Categories
  getCategories: (params = {}) => request(`/api/v1/categories${buildQuery(params)}`),
  createCategory: (payload) => request('/api/v1/categories', { method: 'POST', body: payload }),
  updateCategory: (id, payload) =>
    request(`/api/v1/categories/${encodeURIComponent(id)}`, { method: 'PUT', body: payload }),
  deleteCategory: (id) =>
    request(`/api/v1/categories/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  // Wishlist
  getWishlist: () => request('/api/v1/wishlist'),
  addWishlist: (productId) =>
    request(`/api/v1/wishlist/${encodeURIComponent(productId)}`, { method: 'POST' }),
  removeWishlist: (productId) =>
    request(`/api/v1/wishlist/${encodeURIComponent(productId)}`, { method: 'DELETE' }),

  // Reviews
  getProductReviews: (productId) =>
    request(`/api/v1/products/${encodeURIComponent(productId)}/reviews`),
  createReview: (productId, payload) =>
    request(`/api/v1/products/${encodeURIComponent(productId)}/reviews`, { method: 'POST', body: payload }),
  updateReview: (productId, reviewId, payload) =>
    request(`/api/v1/products/${encodeURIComponent(productId)}/reviews/${encodeURIComponent(reviewId)}`, {
      method: 'PUT',
      body: payload,
    }),
  deleteReview: (productId, reviewId) =>
    request(`/api/v1/products/${encodeURIComponent(productId)}/reviews/${encodeURIComponent(reviewId)}`, {
      method: 'DELETE',
    }),
  getAdminReviews: () => request('/api/v1/admin/reviews'),
  moderateReview: (reviewId, status) =>
    request(`/api/v1/admin/reviews/${encodeURIComponent(reviewId)}/moderate`, {
      method: 'PATCH',
      body: { status },
    }),

  // Coupons
  validateCoupon: (code, subtotal) =>
    request('/api/v1/coupons/validate', { method: 'POST', body: { code, subtotal } }),
  getCoupons: () => request('/api/v1/coupons'),
  createCoupon: (payload) => request('/api/v1/coupons', { method: 'POST', body: payload }),
  updateCoupon: (id, payload) =>
    request(`/api/v1/coupons/${encodeURIComponent(id)}`, { method: 'PUT', body: payload }),
  deleteCoupon: (id) => request(`/api/v1/coupons/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  // Persistent Cart (PostgreSQL-backed via order-service)
  getCart: () => request('/api/v1/cart'),
  addCartItem: (productId, quantity = 1, expectedUnitPrice) =>
    request('/api/v1/cart/items', {
      method: 'POST',
      body: { productId, quantity, ...(expectedUnitPrice != null ? { expectedUnitPrice } : {}) },
    }),
  updateCartItem: (productId, quantity, expectedUnitPrice) =>
    request(`/api/v1/cart/items/${encodeURIComponent(productId)}`, {
      method: 'PUT',
      body: { quantity, ...(expectedUnitPrice != null ? { expectedUnitPrice } : {}) },
    }),
  removeCartItem: (productId) =>
    request(`/api/v1/cart/items/${encodeURIComponent(productId)}`, { method: 'DELETE' }),
  clearCart: (includeSaved = false) =>
    request(`/api/v1/cart${buildQuery({ includeSaved: includeSaved || undefined })}`, { method: 'DELETE' }),
  saveCartItemForLater: (productId) =>
    request(`/api/v1/cart/items/${encodeURIComponent(productId)}/save-for-later`, { method: 'POST' }),
  moveSavedCartItemToCart: (productId) =>
    request(`/api/v1/cart/items/${encodeURIComponent(productId)}/move-to-cart`, { method: 'POST' }),
  mergeGuestCart: (payload) =>
    request('/api/v1/cart/merge', { method: 'POST', body: payload }),

  // Orders & Order Lines
  createOrder: (payload, idempotencyKey) =>
    request('/api/v1/orders', {
      method: 'POST',
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
      body: payload,
    }),
  getMyOrders: () => request('/api/v1/orders/me'),
  getOrders: (status) => request(`/api/v1/orders${buildQuery({ status })}`),
  getOrderById: (id) => request(`/api/v1/orders/${encodeURIComponent(id)}`),
  getOrderLines: (orderId) =>
    request(`/api/v1/order-lines/order/${encodeURIComponent(orderId)}`),
  cancelOrder: (orderId, reason) =>
    request(`/api/v1/orders/${encodeURIComponent(orderId)}/cancel`, {
      method: 'POST',
      body: reason ? { reason } : {},
    }),
  updateOrderStatus: (orderId, status, reason) =>
    request(`/api/v1/orders/${encodeURIComponent(orderId)}/status`, {
      method: 'PATCH',
      body: { status, reason },
    }),

  // Payments & Razorpay Test Mode Checkout
  getMyPayments: () => request('/api/v1/payments/me'),
  getPayments: () => request('/api/v1/payments'),
  getPaymentsByOrder: (orderId) =>
    request(`/api/v1/payments/order/${encodeURIComponent(orderId)}`),
  getRazorpayConfig: () => request('/api/v1/payments/razorpay/config'),
  createRazorpayOrder: (orderId, idempotencyKey) =>
    request('/api/v1/payments/razorpay/order', {
      method: 'POST',
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
      body: { orderId, idempotencyKey },
    }),
  verifyRazorpayPayment: (payload) =>
    request('/api/v1/payments/razorpay/verify', {
      method: 'POST',
      body: payload,
    }),
  failRazorpayPayment: (payload) =>
    request('/api/v1/payments/razorpay/fail', {
      method: 'POST',
      body: payload,
    }),
  retryRazorpayPayment: (orderId, idempotencyKey) =>
    request('/api/v1/payments/razorpay/retry', {
      method: 'POST',
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
      body: { orderId, idempotencyKey },
    }),
  refundPayment: (id, reason) =>
    request(`/api/v1/payments/${encodeURIComponent(id)}/refund`, {
      method: 'POST',
      body: { reason: reason || 'Refunded by administrator' },
    }),

  // Notifications
  getNotifications: (unreadOnly = false) =>
    request(`/api/v1/notifications${buildQuery({ unreadOnly: unreadOnly || undefined })}`),
  getUnreadCount: () => request('/api/v1/notifications/unread-count'),
  markNotificationRead: (id) =>
    request(`/api/v1/notifications/${encodeURIComponent(id)}/read`, { method: 'PATCH' }),
  markAllNotificationsRead: () =>
    request('/api/v1/notifications/read-all', { method: 'PATCH' }),

  // AI Suite
  aiSearch: (query) => request('/api/v1/ai/search', { method: 'POST', body: { query } }),
  aiAssistant: (message, history = []) =>
    request('/api/v1/ai/assistant', { method: 'POST', body: { message, history } }),
  aiRecommendations: (productId) =>
    request(`/api/v1/ai/recommendations${buildQuery({ productId })}`),
  aiAdminSummary: () => request('/api/v1/ai/admin/summary'),
  aiGenerateDescription: (payload) =>
    request('/api/v1/ai/admin/generate-description', { method: 'POST', body: payload }),

  // Invoices & Credit Notes (GST Billing)
  getMyInvoices: () => request('/api/v1/invoices/me'),
  getInvoiceByOrder: (orderId) =>
    request(`/api/v1/invoices/order/${encodeURIComponent(orderId)}`),
  generateInvoice: (orderId) =>
    request(`/api/v1/invoices/order/${encodeURIComponent(orderId)}`, { method: 'POST' }),
  downloadInvoicePdf: (invoiceId, invoiceNumber) =>
    triggerPdfDownload(
      `/api/v1/invoices/${encodeURIComponent(invoiceId)}/pdf`,
      `${invoiceNumber || `invoice-${invoiceId}`}.pdf`
    ),
  generateCreditNote: (orderId, reason) =>
    request(`/api/v1/invoices/order/${encodeURIComponent(orderId)}/credit-note`, {
      method: 'POST',
      body: reason ? { reason } : {},
    }),
  downloadCreditNotePdf: (creditNoteId, creditNoteNumber) =>
    triggerPdfDownload(
      `/api/v1/invoices/credit-notes/${encodeURIComponent(creditNoteId)}/pdf`,
      `${creditNoteNumber || `credit-note-${creditNoteId}`}.pdf`
    ),
  getAdminInvoices: (params = {}) =>
    request(`/api/v1/admin/invoices${buildQuery(params)}`),

  // Restock Alerts (PostgreSQL-backed via product-service)
  subscribeRestockAlert: (productId, payload = { notifyInApp: true, notifyEmail: true }) =>
    request(`/api/v1/restock-alerts/${encodeURIComponent(productId)}`, { method: 'POST', body: payload }),
  unsubscribeRestockAlert: (productId) =>
    request(`/api/v1/restock-alerts/${encodeURIComponent(productId)}`, { method: 'DELETE' }),
  getMyRestockAlerts: () => request('/api/v1/restock-alerts/me'),

  // Bulk Pricing Tiers (server-side authoritative pricing)
  getProductBulkPricing: (productId) =>
    request(`/api/v1/bulk-pricing/product/${encodeURIComponent(productId)}`),
  getAdminBulkPricingRules: () => request('/api/v1/bulk-pricing'),
  createBulkPricingRule: (payload) =>
    request('/api/v1/bulk-pricing', { method: 'POST', body: payload }),
  updateBulkPricingRule: (id, payload) =>
    request(`/api/v1/bulk-pricing/${encodeURIComponent(id)}`, { method: 'PUT', body: payload }),
  deleteBulkPricingRule: (id) =>
    request(`/api/v1/bulk-pricing/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  // Cash on Delivery (COD) Eligibility & Collection
  checkCodEligibility: (payload) =>
    request('/api/v1/orders/cod-eligibility', { method: 'POST', body: payload }),
  collectCodPayment: (orderId, collectionReference) =>
    request(`/api/v1/admin/orders/${encodeURIComponent(orderId)}/collect-cod`, {
      method: 'POST',
      body: collectionReference ? { collectionReference } : {},
    }),

  // Returns, Replacements & Exchange (RMA)
  createReturnRequest: (payload, idempotencyKey) =>
    request('/api/v1/returns', {
      method: 'POST',
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
      body: payload,
    }),
  getMyReturns: () => request('/api/v1/returns/me'),
  getReturnById: (id) => request(`/api/v1/returns/${encodeURIComponent(id)}`),
  uploadReturnEvidence: async (file) => {
    const form = new FormData()
    form.append('file', file)
    const res = await fetch(`${API_BASE_URL}/api/v1/returns/evidence`, {
      method: 'POST',
      headers: inMemoryAccessToken ? { Authorization: `Bearer ${inMemoryAccessToken}` } : {},
      body: form,
    })
    const data = await parseBody(res)
    if (!res.ok) {
      throw new ApiError(data?.message || `Upload failed (${res.status})`, { status: res.status, raw: data })
    }
    return data
  },
  getAdminReturns: (status) => request(`/api/v1/returns${buildQuery({ status })}`),
  approveReturn: (id, adminNotes) =>
    request(`/api/v1/returns/admin/${encodeURIComponent(id)}/approve`, { method: 'POST', body: { adminNotes } }),
  rejectReturn: (id, adminNotes) =>
    request(`/api/v1/returns/admin/${encodeURIComponent(id)}/reject`, { method: 'POST', body: { adminNotes } }),
  scheduleReturnPickup: (id, payload) =>
    request(`/api/v1/returns/admin/${encodeURIComponent(id)}/schedule-pickup`, { method: 'POST', body: payload }),
  markReturnReceived: (id, adminNotes) =>
    request(`/api/v1/returns/admin/${encodeURIComponent(id)}/mark-received`, { method: 'POST', body: { adminNotes } }),
  inspectReturnQc: (id, payload) =>
    request(`/api/v1/returns/admin/${encodeURIComponent(id)}/qc`, { method: 'POST', body: payload }),
  completeReturnRefund: (id) =>
    request(`/api/v1/returns/admin/${encodeURIComponent(id)}/complete-refund`, { method: 'POST' }),
  completeReturnReplacement: (id, adminNotes) =>
    request(`/api/v1/returns/admin/${encodeURIComponent(id)}/complete-replacement`, { method: 'POST', body: { adminNotes } }),

  // Admin Ops (Analytics, Exports, Audit Logs)
  getAdminAnalytics: () => request('/api/v1/admin/analytics'),
  getAuditLogs: (entityType) =>
    request(`/api/v1/admin/audit-logs${buildQuery({ entityType })}`),
  recordAuditLog: (payload) =>
    request('/api/v1/admin/audit-logs', { method: 'POST', body: payload }),
  downloadExportCsv: async (kind) => {
    const endpoint = kind === 'inventory'
      ? '/api/v1/admin/export/inventory.csv'
      : '/api/v1/admin/export/orders.csv'
    const csvText = await request(endpoint, { rawText: true })
    const blob = new Blob([csvText], { type: 'text/csv;charset=utf-8;' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = kind === 'inventory' ? 'v-digital-space-inventory.csv' : 'v-digital-space-orders.csv'
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
  },
}
