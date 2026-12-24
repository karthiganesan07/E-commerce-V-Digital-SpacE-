export const CATEGORY_IMAGES = {
  // Legacy & Top-level enterprise categories (16:10 real hardware studio photographs)
  Computers: '/images/categories/computers.jpg',
  'Computer Components': '/images/categories/computer-components.jpg',
  Displays: '/images/categories/displays.jpg',
  Accessories: '/images/categories/accessories.jpg',
  Networking: '/images/categories/networking.jpg',
  'Mobile & Tablets': '/images/categories/mobile-tablets.jpg',
  'Storage & Backup': '/images/categories/storage-backup.jpg',
  'Printers & Office Equipment': '/images/categories/printers-office.jpg',
  Gaming: '/images/categories/gaming.jpg',
  'Cables & Connectivity': '/images/categories/cables-connectivity.jpg',
  'Smart Gadgets': '/images/categories/smart-gadgets.jpg',
  Screens: '/images/screens.jpg',
  'Desktops & Gaming PCs': '/images/desktops-gaming-pcs.svg',
  'Monitors & Displays': '/images/monitors-displays.svg',
  'PC Components': '/images/pc-components.svg',
  'Keyboards & Mice': '/images/keyboards-mice.svg',
  'Computer Accessories': '/images/computer-accessories.svg',
  'Printers & Scanners': '/images/printers-scanners.svg',
  'Smartphones & Tablets': '/images/smartphones-tablets.svg',
  'Storage Devices': '/images/storage-devices.svg',
  'Power & Backup': '/images/power-backup.svg',
  'Gaming Accessories': '/images/gaming-accessories.svg',
  'Cables & Adapters': '/images/cables-adapters.svg',
  // All 59 subcategories
  Laptops: '/images/laptops.svg',
  'Desktop PCs': '/images/desktops-gaming-pcs.svg',
  'All-in-One PCs': '/images/all-in-one.svg',
  'Mini PCs': '/images/mini-pcs.svg',
  Workstations: '/images/workstations.svg',
  'Processors (CPU)': '/images/cpus.svg',
  'Graphics Cards (GPU)': '/images/gpus.svg',
  Motherboards: '/images/motherboards.svg',
  RAM: '/images/ram.svg',
  SSDs: '/images/ssds.svg',
  HDDs: '/images/hdds.svg',
  'Power Supplies': '/images/psu.svg',
  'PC Cabinets': '/images/cabinets.svg',
  'CPU Coolers': '/images/coolers.svg',
  Monitors: '/images/monitors.svg',
  'Gaming Monitors': '/images/gaming-monitors.svg',
  'Ultrawide Monitors': '/images/ultrawide-monitors.svg',
  Projectors: '/images/projectors.svg',
  Keyboards: '/images/keyboards.jpg',
  Mice: '/images/mice.jpg',
  Mousepads: '/images/mousepads.svg',
  Webcams: '/images/webcams.svg',
  Headphones: '/images/headphones.svg',
  Speakers: '/images/speakers.svg',
  Microphones: '/images/microphones.svg',
  'Laptop Stands': '/images/laptop-stands.svg',
  'USB Hubs': '/images/usb-hubs.svg',
  'Docking Stations': '/images/docking-stations.svg',
  'Wi-Fi Routers': '/images/wifi-routers.svg',
  'Mesh Wi-Fi Systems': '/images/mesh-wifi.svg',
  'Network Switches': '/images/switches.svg',
  'Network Adapters': '/images/network-adapters.svg',
  'LAN Cables': '/images/lan-cables.svg',
  Smartphones: '/images/smartphones.svg',
  Tablets: '/images/tablets.svg',
  Smartwatches: '/images/smartwatches.svg',
  'Mobile Accessories': '/images/categories/mobile-accessories.jpg',
  'External SSDs': '/images/external-ssds.svg',
  'External HDDs': '/images/external-hdds.svg',
  'Pen Drives': '/images/pen-drives.svg',
  'Memory Cards': '/images/memory-cards.svg',
  UPS: '/images/ups.svg',
  'Power Banks': '/images/power-banks.svg',
  Printers: '/images/printers.svg',
  Scanners: '/images/scanners.svg',
  'Multifunction Printers': '/images/multifunction-printers.svg',
  'Ink & Toner': '/images/ink-toner.svg',
  'Office Accessories': '/images/office-accessories.svg',
  'Gaming PCs': '/images/gaming-pcs.svg',
  'Gaming Laptops': '/images/gaming-laptops.svg',
  'Gaming Consoles': '/images/gaming-consoles.svg',
  'Gaming Controllers': '/images/gaming-controllers.svg',
  'Gaming Headsets': '/images/gaming-headsets.svg',
  'Gaming Chairs': '/images/gaming-chairs.svg',
  'HDMI Cables': '/images/hdmi-cables.svg',
  'DisplayPort Cables': '/images/displayport-cables.svg',
  'USB-C Cables': '/images/usbc-cables.svg',
  Adapters: '/images/adapters.svg',
  Chargers: '/images/chargers.svg',
  // V7 Mobile Accessories & Smart Gadgets subcategories
  'Phone Cases & Covers': '/images/mobile-accessories.svg',
  'Screen Protection': '/images/mobile-accessories.svg',
  Charging: '/images/chargers.svg',
  'Mobile Stands': '/images/laptop-stands.svg',
  Photography: '/images/webcams.svg',
  'SIM & Connectivity': '/images/usb-hubs.svg',
  Audio: '/images/headphones.svg',
  'Fitness Bands': '/images/smartwatches.svg',
  'Smart Rings': '/images/smartwatches.svg',
  'Bluetooth Speakers': '/images/speakers.svg',
  'Smart Home': '/images/office-accessories.svg',
  'Smart Tracking': '/images/mobile-accessories.svg',
  'Smart Office': '/images/office-accessories.svg',
  'Gaming Gadgets': '/images/gaming-controllers.svg',
  Streaming: '/images/microphones.svg',
}

export const PAYMENT_METHODS = [
  { value: 'RAZORPAY', label: 'Razorpay (UPI / Card / NetBanking)', hint: 'Test Mode secure checkout (INR)', badge: 'Test Mode' },
  { value: 'COD', label: 'Cash on Delivery (COD)', hint: 'Pay on delivery (INR 199 – ₹50,000)', badge: 'Pay at Door' },
  { value: 'CREDIT_CARD', label: 'Credit Card', hint: 'Standard card processing' },
  { value: 'VISA', label: 'Visa', hint: 'Visa debit or credit' },
  { value: 'MASTER_CARD', label: 'Mastercard', hint: 'Mastercard network' },
  { value: 'PAYPAL', label: 'PayPal', hint: 'Digital wallet checkout' },
  { value: 'BITCOIN', label: 'Bitcoin', hint: 'Crypto settlement' },
]

export const ORDER_STATUS_META = {
  PENDING: {
    label: 'Pending',
    badgeClass: 'bg-slate-100 text-slate-700 border-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700',
  },
  CONFIRMED: {
    label: 'Confirmed',
    badgeClass: 'bg-blue-50 text-blue-700 border-blue-200 dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-800',
  },
  PROCESSING: {
    label: 'Processing',
    badgeClass: 'bg-indigo-50 text-indigo-700 border-indigo-200 dark:bg-indigo-950/60 dark:text-indigo-300 dark:border-indigo-800',
  },
  SHIPPED: {
    label: 'Shipped',
    badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800',
  },
  DELIVERED: {
    label: 'Delivered',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800',
  },
  CANCELLED: {
    label: 'Cancelled',
    badgeClass: 'bg-slate-100 text-slate-500 border-slate-200 dark:bg-slate-800/80 dark:text-slate-400 dark:border-slate-700',
  },
  PAYMENT_FAILED: {
    label: 'Payment Failed',
    badgeClass: 'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800',
  },
}

export const REFUND_STATUS_META = {
  REFUND_PENDING: {
    label: 'Refund Pending',
    badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800',
  },
  REFUND_PROCESSING: {
    label: 'Refund Processing',
    badgeClass: 'bg-blue-50 text-blue-700 border-blue-200 dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-800',
  },
  REFUNDED: {
    label: 'Refunded',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800',
  },
  REFUND_FAILED: {
    label: 'Refund Failed',
    badgeClass: 'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800',
  },
  PENDING: {
    label: 'Refund Pending',
    badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800',
  },
  PROCESSING: {
    label: 'Refund Processing',
    badgeClass: 'bg-blue-50 text-blue-700 border-blue-200 dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-800',
  },
  PROCESSED: {
    label: 'Refunded',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800',
  },
  FAILED: {
    label: 'Refund Failed',
    badgeClass: 'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800',
  },
}

export const PAYMENT_STATUS_META = {
  SUCCEEDED: {
    label: 'Succeeded',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800',
  },
  PAYMENT_DUE_ON_DELIVERY: {
    label: 'Due on Delivery',
    badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800',
  },
  FAILED: {
    label: 'Payment Failed',
    badgeClass: 'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800',
  },
  PENDING: {
    label: 'Pending',
    badgeClass: 'bg-slate-100 text-slate-700 border-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700',
  },
}

export const RETURN_STATUS_META = {
  REQUESTED: { label: 'Requested', badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800' },
  APPROVED: { label: 'Approved', badgeClass: 'bg-blue-50 text-blue-700 border-blue-200 dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-800' },
  REJECTED: { label: 'Rejected', badgeClass: 'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800' },
  PICKUP_SCHEDULED: { label: 'Pickup Scheduled', badgeClass: 'bg-indigo-50 text-indigo-700 border-indigo-200 dark:bg-indigo-950/60 dark:text-indigo-300 dark:border-indigo-800' },
  ITEM_RECEIVED: { label: 'Item Received', badgeClass: 'bg-purple-50 text-purple-700 border-purple-200 dark:bg-purple-950/60 dark:text-purple-300 dark:border-purple-800' },
  QC_PASSED: { label: 'QC Passed', badgeClass: 'bg-teal-50 text-teal-700 border-teal-200 dark:bg-teal-950/60 dark:text-teal-300 dark:border-teal-800' },
  QC_FAILED: { label: 'QC Failed', badgeClass: 'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800' },
  REFUND_INITIATED: { label: 'Refund Initiated', badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800' },
  REFUNDED: { label: 'Refunded', badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800' },
  REPLACEMENT_SHIPPED: { label: 'Replacement Shipped', badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800' },
  COMPLETED: { label: 'Completed', badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800' },
}

const EXPLICIT_REFUND_PAYMENT_STATUSES = new Set([
  'REFUND_PENDING',
  'REFUND_PROCESSING',
  'REFUNDED',
  'REFUND_FAILED',
])

export function getRefundStatusMeta(status) {
  if (!status || status === 'NONE' || status === 'SUCCEEDED' || status === 'PENDING_PAYMENT') {
    return null
  }
  return REFUND_STATUS_META[String(status).toUpperCase()] || null
}

/**
 * Returns the accurate status badge metadata for a Payment record without
 * confusing payment-level states (FAILED / PENDING) with refund states
 * (REFUND_FAILED / REFUND_PENDING).
 */
export const ORDER_PAYMENT_STATUS_META = {
  PAID: {
    label: 'Paid',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800',
  },
  PAYMENT_DUE_ON_DELIVERY: {
    label: 'Pay on Delivery (COD)',
    badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800',
  },
  PENDING: {
    label: 'Payment Pending',
    badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800',
  },
  FAILED: {
    label: 'Payment Failed',
    badgeClass: 'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800',
  },
  UNPAID: {
    label: 'Unpaid',
    badgeClass: 'bg-slate-100 text-slate-600 border-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700',
  },
  ...REFUND_STATUS_META,
}

export function getOrderPaymentStatus(order) {
  if (order?.paymentStatus) {
    return String(order.paymentStatus).trim().toUpperCase()
  }
  const refundStatus = String(order?.refundStatus || 'NONE').trim().toUpperCase()
  if (['REFUNDED', 'REFUND_PROCESSING', 'REFUND_PENDING', 'REFUND_FAILED'].includes(refundStatus)) {
    return refundStatus
  }
  const status = String(order?.status || '').trim().toUpperCase()
  if (String(order?.paymentMethod || '').toUpperCase() === 'COD') {
    if (status === 'CANCELLED' || status === 'PAYMENT_FAILED') return 'UNPAID'
    return order?.codCollectedAt ? 'PAID' : 'PAYMENT_DUE_ON_DELIVERY'
  }
  if (['CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED'].includes(status)) {
    return 'PAID'
  }
  if (status === 'PAYMENT_FAILED') {
    return 'FAILED'
  }
  if (status === 'CANCELLED') {
    return 'UNPAID'
  }
  return 'PENDING'
}

export function getOrderPaymentStatusMeta(order) {
  const key = getOrderPaymentStatus(order)
  return ORDER_PAYMENT_STATUS_META[key] || null
}

/**
 * Sorts payment attempts for an order so settled/successful payments always appear
 * before pending and prior failed attempts while preserving full audit history.
 */
export function sortPaymentAttempts(payments, activePaymentId = null) {
  if (!Array.isArray(payments)) return []
  const rank = (pay) => {
    if (activePaymentId != null && pay.id === activePaymentId) return 0
    const s = String(pay?.status || '').toUpperCase()
    if (s === 'SUCCEEDED') return 1
    if (EXPLICIT_REFUND_PAYMENT_STATUSES.has(s)) return 2
    if (s === 'PENDING') return 3
    if (s === 'FAILED') return 4
    return 5
  }
  return [...payments].sort((a, b) => {
    const diff = rank(a) - rank(b)
    if (diff !== 0) return diff
    return new Date(b.createdDate || 0).getTime() - new Date(a.createdDate || 0).getTime()
  })
}

export function getPaymentDisplayMeta(payment) {
  const status = String(payment?.status || '').toUpperCase()
  if (EXPLICIT_REFUND_PAYMENT_STATUSES.has(status)) {
    return REFUND_STATUS_META[status] || null
  }
  const refundMeta = getRefundStatusMeta(payment?.refundStatus)
  if (refundMeta) {
    return refundMeta
  }
  return PAYMENT_STATUS_META[status] || null
}

export function getCategoryImage(categoryName, fallbackName = null) {
  const tryLookup = (name) => {
    if (!name) return null
    const lower = String(name).trim().toLowerCase()
    const match = Object.keys(CATEGORY_IMAGES).find((k) => k.toLowerCase() === lower)
    return match ? CATEGORY_IMAGES[match] : null
  }
  return tryLookup(categoryName) || tryLookup(fallbackName) || '/images/accessories.jpg'
}

export function getProductImage(product) {
  if (product?.imageUrl && String(product.imageUrl).trim()) {
    return product.imageUrl.trim()
  }
  return getCategoryImage(product?.subcategoryName || product?.categoryName, product?.categoryName)
}

export function getRazorpayKeyId() {
  return import.meta.env.VITE_RAZORPAY_KEY_ID || ''
}

export function getEffectivePrice(product) {
  if (!product) return 0
  if (product.effectivePrice !== undefined && product.effectivePrice !== null) {
    const eff = Number(product.effectivePrice)
    if (Number.isFinite(eff) && eff > 0) return eff
  }
  const price = Number(product.price ?? 0)
  const disc = product.discountPrice !== undefined && product.discountPrice !== null ? Number(product.discountPrice) : null
  if (disc !== null && Number.isFinite(disc) && disc > 0 && disc < price) {
    return disc
  }
  return price
}

export function getDiscountPercent(product) {
  const listPrice = Number(product?.price ?? 0)
  const eff = getEffectivePrice(product)
  if (!Number.isFinite(listPrice) || listPrice <= 0 || eff >= listPrice) return 0
  return Math.round(((listPrice - eff) / listPrice) * 100)
}

export function parseSpecifications(raw) {
  if (!raw) return []
  if (typeof raw === 'object' && !Array.isArray(raw)) {
    return Object.entries(raw)
      .filter(([k, v]) => k && v !== null && v !== undefined && String(v).trim() !== '')
      .map(([k, v]) => [String(k), String(v)])
  }
  try {
    const parsed = JSON.parse(String(raw))
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return Object.entries(parsed)
        .filter(([k, v]) => k && v !== null && v !== undefined && String(v).trim() !== '')
        .map(([k, v]) => [String(k), String(v)])
    }
  } catch {
    // Ignore invalid JSON gracefully
  }
  return []
}

export function formatCurrency(amount) {
  const num = Number(amount)
  if (!Number.isFinite(num)) return '—'
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(num)
}

export function formatDateTime(value) {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return String(value)
  return d.toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

export function getPaymentLabel(value) {
  return PAYMENT_METHODS.find((m) => m.value === value)?.label || value || '—'
}

export function getStockMeta(quantity, lowStockThreshold = 10) {
  const qty = Number(quantity ?? 0)
  const threshold = Number(lowStockThreshold ?? 10)
  if (qty <= 0) {
    return {
      label: 'Out of stock',
      shortLabel: 'Out of stock',
      tone: 'rose',
      badgeClass: 'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/50 dark:text-rose-300 dark:border-rose-800',
      dotClass: 'bg-rose-500',
    }
  }
  if (qty <= threshold) {
    return {
      label: `Low stock · ${qty} left`,
      shortLabel: `${qty} left`,
      tone: 'amber',
      badgeClass: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/50 dark:text-amber-300 dark:border-amber-800',
      dotClass: 'bg-amber-500',
    }
  }
  return {
    label: `In stock · ${qty} units`,
    shortLabel: `${qty} in stock`,
    tone: 'emerald',
    badgeClass: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/50 dark:text-emerald-300 dark:border-emerald-800',
    dotClass: 'bg-emerald-500',
  }
}

export function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `idem-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
}
