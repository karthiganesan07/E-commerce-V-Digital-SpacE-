const STORAGE_KEY = 'deskforge_failed_images'
const MAX_ENTRIES = 100

export function getFailedImageLogs() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

export function clearFailedImageLogs() {
  try {
    localStorage.removeItem(STORAGE_KEY)
  } catch {
    // Ignore storage errors
  }
}

export function recordImageFailure(product, failedUrl) {
  if (!failedUrl) return
  try {
    const existing = getFailedImageLogs()
    const key = `${product?.id ?? 'unknown'}:${failedUrl}`
    const filtered = existing.filter((entry) => `${entry.productId ?? 'unknown'}:${entry.failedUrl}` !== key)
    const entry = {
      productId: product?.id ?? null,
      sku: product?.sku || (product?.id ? `#${product.id}` : 'UNKNOWN'),
      name: product?.name || 'Unknown product',
      categoryName: product?.categoryName || '',
      subcategoryName: product?.subcategoryName || '',
      failedUrl,
      timestamp: new Date().toISOString(),
    }
    const next = [entry, ...filtered].slice(0, MAX_ENTRIES)
    localStorage.setItem(STORAGE_KEY, JSON.stringify(next))
    console.warn('[V DigitaL SpacE Image Error] Failed to load product image:', entry)
  } catch {
    // Ignore storage errors
  }
}

export function handleProductImageError(event, product, resolveFallback) {
  const img = event?.currentTarget
  if (!img) return
  if (img.dataset.fallbackApplied === '1') {
    if (img.dataset.secondaryApplied !== '1') {
      img.dataset.secondaryApplied = '1'
      img.src = '/images/accessories.jpg'
    }
    return
  }
  const failedUrl = img.getAttribute('src') || product?.imageUrl || ''
  img.dataset.fallbackApplied = '1'
  recordImageFailure(product, failedUrl)
  const fallback = typeof resolveFallback === 'function' ? resolveFallback(product) : '/images/accessories.jpg'
  if (fallback && fallback !== failedUrl) {
    img.src = fallback
  } else {
    img.src = '/images/accessories.jpg'
  }
}

export function summarizeImageQa(products = [], failedLogs = []) {
  const list = Array.isArray(products) ? products : []
  const active = list.filter((p) => p.active !== false)
  const urlCounts = new Map()
  for (const p of active) {
    const u = (p.imageUrl || '').trim()
    if (u) {
      urlCounts.set(u, (urlCounts.get(u) || 0) + 1)
    }
  }
  const missing = []
  const placeholders = []
  const duplicates = []
  for (const p of active) {
    const u = (p.imageUrl || '').trim()
    if (!u) {
      missing.push(p)
      continue
    }
    if (u.toLowerCase().endsWith('.svg')) {
      placeholders.push(p)
    }
    if ((urlCounts.get(u) || 0) > 1) {
      duplicates.push(p)
    }
  }
  const failedIds = new Set((failedLogs || []).map((f) => f.productId).filter(Boolean))
  const issueIds = new Set([
    ...missing.map((p) => p.id),
    ...placeholders.map((p) => p.id),
    ...duplicates.map((p) => p.id),
    ...failedIds,
  ])
  return {
    totalActive: active.length,
    withImagesCount: active.length - missing.length,
    missing,
    placeholders,
    duplicates,
    failedLogsCount: (failedLogs || []).length,
    issueIds,
  }
}
