import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import {
  ArrowLeft,
  Heart,
  Minus,
  Plus,
  ShoppingBag,
  Star,
  ShieldCheck,
  Trash2,
  Sparkles,
  Scale,
  Receipt,
  ZoomIn,
  X,
  Clock,
  Bell,
  BellRing,
  Package,
  Zap,
  MapPin,
  Truck,
  RotateCcw,
  CheckCircle2,
} from 'lucide-react'
import { api } from '../lib/api'
import { useStore } from '../context/StoreContext'
import { useAuth } from '../context/AuthContext'
import {
  formatCurrency,
  formatDateTime,
  getCategoryImage,
  getDiscountPercent,
  getEffectivePrice,
  getProductImage,
  getStockMeta,
  parseSpecifications,
} from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'
import { ErrorBanner } from '../components/States'
import ProductCard from '../components/ProductCard'

const PINCODE_KEY = 'vds_pincode_v1'

function estimateDeliveryByPincode(pin) {
  if (!/^[1-9]\d{5}$/.test(pin)) return null
  const first = pin[0]
  if (first === '5' || first === '6') {
    return { zone: 'South India Express Hub', days: '2–3 business days', dispatch: 'Dispatches within 24 hrs' }
  }
  if (first === '1' || first === '4' || first === '7') {
    return { zone: 'Metro Air Corridor', days: '3–4 business days', dispatch: 'Dispatches within 24 hrs' }
  }
  if (first === '9') {
    return { zone: 'Priority Postal Zone', days: '5–7 business days', dispatch: 'Dispatches in 24–48 hrs' }
  }
  return { zone: 'Standard National Network', days: '4–5 business days', dispatch: 'Dispatches within 24–36 hrs' }
}

export default function ProductDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const store = useStore()
  const { addToCart, toggleWishlist, isWishlisted, notify } = store
  const toggleCompare = store.toggleCompare
  const isCompared = store.isCompared
  const recordProductView = store.recordProductView
  const toggleRestockWatch = store.toggleRestockWatch
  const isWatchingRestock = store.isWatchingRestock
  const allProducts = store.products || []
  const recentProducts = (store.recentProducts || []).filter((p) => Number(p.id) !== Number(id)).slice(0, 4)

  const { isAuthenticated, user } = useAuth()

  const [product, setProduct] = useState(null)
  const [reviews, setReviews] = useState([])
  const [recs, setRecs] = useState([])
  const [bulkTiers, setBulkTiers] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [qty, setQty] = useState(1)
  const [lightboxOpen, setLightboxOpen] = useState(false)
  const [pincode, setPincode] = useState(() => {
    try {
      return localStorage.getItem(PINCODE_KEY) || ''
    } catch {
      return ''
    }
  })
  const [checkedPin, setCheckedPin] = useState(() => {
    try {
      const saved = localStorage.getItem(PINCODE_KEY) || ''
      return /^[1-9]\d{5}$/.test(saved) ? saved : ''
    } catch {
      return ''
    }
  })
  const [pinError, setPinError] = useState('')

  function handleCheckPincode(e) {
    e.preventDefault()
    const clean = pincode.trim()
    if (!/^[1-9]\d{5}$/.test(clean)) {
      setPinError('Enter a valid 6-digit Indian PIN code (e.g. 600001).')
      setCheckedPin('')
      return
    }
    setPinError('')
    setCheckedPin(clean)
    try {
      localStorage.setItem(PINCODE_KEY, clean)
    } catch {
      // ignore storage errors
    }
  }

  function handleBuyNow() {
    if (!product || outOfStock) return
    const ok = addToCart(product, qty)
    if (ok !== false) {
      navigate('/cart')
    }
  }

  const deliveryInfo = checkedPin ? estimateDeliveryByPincode(checkedPin) : null

  const [rating, setRating] = useState(5)
  const [title, setTitle] = useState('')
  const [comment, setComment] = useState('')
  const [submittingReview, setSubmittingReview] = useState(false)

  const loadAll = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const [prod, revList, recResp, bulkResp] = await Promise.all([
        api.getProductById(id),
        api.getProductReviews(id).catch(() => []),
        api.aiRecommendations(id).catch(() => ({ products: [] })),
        typeof api.getProductBulkPricing === 'function'
          ? api.getProductBulkPricing(id).catch(() => [])
          : Promise.resolve([]),
      ])
      setProduct(prod)
      if (prod?.id && typeof recordProductView === 'function') {
        recordProductView(prod.id)
      }
      setReviews(Array.isArray(revList) ? revList : [])
      setRecs(recResp?.products || [])
      setBulkTiers(Array.isArray(bulkResp) ? bulkResp : [])
    } catch (err) {
      setError(err.message || 'Product not found')
    } finally {
      setLoading(false)
    }
  }, [id, recordProductView])

  useEffect(() => {
    setQty(1)
    setLightboxOpen(false)
    loadAll()
  }, [loadAll])

  const myReview = isAuthenticated
    ? reviews.find((r) => r.customerId === user?.id)
    : null

  useEffect(() => {
    if (myReview) {
      setRating(myReview.rating)
      setTitle(myReview.title || '')
      setComment(myReview.comment || '')
    } else {
      setRating(5)
      setTitle('')
      setComment('')
    }
  }, [myReview?.id])

  const ratingHistogram = useMemo(() => {
    const counts = { 5: 0, 4: 0, 3: 0, 2: 0, 1: 0 }
    reviews.forEach((r) => {
      const star = Math.min(5, Math.max(1, Math.round(Number(r.rating) || 5)))
      counts[star] += 1
    })
    const total = Math.max(1, reviews.length)
    return [5, 4, 3, 2, 1].map((star) => ({
      star,
      count: counts[star],
      pct: Math.round((counts[star] / total) * 100),
    }))
  }, [reviews])

  async function handleReviewSubmit(e) {
    e.preventDefault()
    setSubmittingReview(true)
    try {
      const payload = {
        rating: Number(rating),
        title: title.trim() || undefined,
        comment: comment.trim(),
        authorName: user ? `${user.firstname} ${user.lastname}`.trim() : undefined,
      }
      if (myReview) {
        await api.updateReview(id, myReview.id, payload)
        notify('Review updated')
      } else {
        await api.createReview(id, payload)
        notify('Review published')
      }
      await loadAll()
    } catch (err) {
      notify(err.message || 'Unable to save review', 'error')
    } finally {
      setSubmittingReview(false)
    }
  }

  async function handleDeleteReview(reviewId) {
    try {
      await api.deleteReview(id, reviewId)
      notify('Review deleted', 'info')
      await loadAll()
    } catch (err) {
      notify(err.message || 'Failed to delete review', 'error')
    }
  }

  if (loading) {
    return (
      <div className="mx-auto max-w-6xl px-4 py-12">
        <div className="h-96 animate-pulse rounded-3xl bg-slate-200 dark:bg-slate-800" />
      </div>
    )
  }

  if (error || !product) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-12">
        <ErrorBanner message={error || 'Product not found'} onRetry={loadAll} />
      </div>
    )
  }

  const stock = getStockMeta(product.availableQuantity, product.lowStockThreshold)
  const outOfStock = Number(product.availableQuantity) <= 0
  const maxQty = Math.max(1, Math.floor(Number(product.availableQuantity) || 1))
  const wishlisted = isWishlisted(product.id)
  const compared = typeof isCompared === 'function' ? isCompared(product.id) : false
  const baseCatalogUnit = getEffectivePrice(product)
  const activeBulkTier = bulkTiers
    .filter((t) => qty >= Number(t.minQuantity) && (!t.maxQuantity || qty <= Number(t.maxQuantity)))
    .sort((a, b) => Number(a.unitPrice) - Number(b.unitPrice))[0]
  const effectiveUnitPrice = activeBulkTier ? Number(activeBulkTier.unitPrice) : baseCatalogUnit
  const totalInclusive = effectiveUnitPrice * qty
  const baseTaxable = totalInclusive / 1.18
  const gstHalf = (totalInclusive - baseTaxable) / 2

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8 animate-fade-in">
      <Link
        to="/products"
        className="mb-6 inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white"
      >
        <ArrowLeft className="h-4 w-4" />
        Back to Catalog
      </Link>

      <div className="grid gap-8 lg:gap-12 lg:grid-cols-12">
        <div className="lg:col-span-6">
          <div className="group relative overflow-hidden rounded-3xl border border-slate-200 bg-gradient-to-b from-[#F4F5F7] to-[#ECEEF2] p-6 sm:p-8 dark:border-slate-800 dark:from-slate-800/80 dark:to-slate-900/80">
            <img
              src={getProductImage(product)}
              onError={(e) => handleProductImageError(e, product, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
              alt={product.name}
              className="aspect-[4/3] w-full object-contain transition duration-300 group-hover:scale-[1.03]"
            />
            <button
              type="button"
              onClick={() => setLightboxOpen(true)}
              aria-label="Zoom product image"
              className="absolute right-4 bottom-4 inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white/95 px-3 py-1.5 text-xs font-semibold text-slate-700 shadow-xs transition hover:border-blue-400 hover:text-blue-600 dark:border-slate-700 dark:bg-slate-900/90 dark:text-slate-200 cursor-pointer"
            >
              <ZoomIn className="h-3.5 w-3.5" />
              Zoom
            </button>
          </div>
        </div>

        <div className="lg:col-span-6 flex flex-col">
          <div className="flex flex-wrap items-center gap-2">
            <Link
              to={`/products?category=${encodeURIComponent(product.categoryName || '')}`}
              className="rounded-full bg-slate-900/5 px-3 py-1 text-xs font-semibold text-slate-700 hover:bg-slate-900/10 dark:bg-slate-800 dark:text-slate-200"
            >
              {product.categoryName}
            </Link>
            {product.subcategoryName && (
              <Link
                to={`/products?category=${encodeURIComponent(product.categoryName || '')}&subcategory=${encodeURIComponent(product.subcategoryName)}`}
                className="rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-600 hover:bg-slate-200 dark:bg-slate-800/80 dark:text-slate-300"
              >
                {product.subcategoryName}
              </Link>
            )}
            {product.featured && (
              <span className="rounded-full bg-amber-100 px-3 py-1 text-xs font-bold text-amber-900 dark:bg-amber-950/60 dark:text-amber-300">
                Featured
              </span>
            )}
            {product.brand && (
              <span className="rounded-full border border-blue-200 bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-700 dark:border-blue-800 dark:bg-blue-950/60 dark:text-blue-300">
                {product.brand}
              </span>
            )}
            <span className="text-xs font-mono text-slate-600 dark:text-slate-400 break-all">
              SKU: {product.sku || `#${product.id}`}
            </span>
            <span className={`sm:ml-auto inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-medium ${stock.badgeClass}`}>
              <span className={`h-1.5 w-1.5 rounded-full ${stock.dotClass}`} />
              {stock.label}
            </span>
          </div>

          <h1 className="mt-4 font-display text-2xl sm:text-3xl font-extrabold text-slate-900 dark:text-white">
            {product.name}
          </h1>

          <div className="mt-3 flex flex-wrap items-center gap-3">
            <span className="font-display text-2xl sm:text-3xl font-extrabold text-slate-900 dark:text-white tabular-nums">
              {formatCurrency(effectiveUnitPrice)}
            </span>
            {getDiscountPercent(product) > 0 && (
              <>
                <span className="text-lg text-slate-400 line-through tabular-nums">
                  {formatCurrency(product.price)}
                </span>
                <span className="rounded-full bg-emerald-600 px-2.5 py-0.5 text-xs font-bold text-white">
                  Save {getDiscountPercent(product)}%
                </span>
              </>
            )}
            {Number(product.reviewCount) > 0 && (
              <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold text-amber-800 dark:bg-amber-950/60 dark:text-amber-300">
                <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                {Number(product.averageRating).toFixed(1)} · {product.reviewCount} reviews
              </span>
            )}
          </div>

          {/* Interactive GST Tax Invoice Breakdown Preview */}
          <div className="mt-5 rounded-2xl border border-slate-200/80 bg-white p-4 text-xs shadow-2xs dark:border-slate-800 dark:bg-slate-900/80">
            <div className="flex items-center justify-between font-semibold text-slate-800 dark:text-slate-200">
              <span className="inline-flex items-center gap-1.5">
                <Receipt className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" />
                GST Tax Invoice Breakdown ({qty} {qty === 1 ? 'unit' : 'units'})
              </span>
              <span className="tabular-nums font-bold">{formatCurrency(totalInclusive)}</span>
            </div>
            <div className="mt-2 grid grid-cols-3 gap-2 text-[11px] text-slate-500 dark:text-slate-400">
              <span>Taxable: <strong className="text-slate-700 dark:text-slate-300 tabular-nums">{formatCurrency(baseTaxable)}</strong></span>
              <span>CGST (9%): <strong className="text-slate-700 dark:text-slate-300 tabular-nums">{formatCurrency(gstHalf)}</strong></span>
              <span>SGST (9%): <strong className="text-slate-700 dark:text-slate-300 tabular-nums">{formatCurrency(gstHalf)}</strong></span>
            </div>
          </div>

          {bulkTiers.length > 0 && (
            <div className="mt-4 rounded-2xl border border-emerald-200 bg-emerald-50/50 p-4 text-xs dark:border-emerald-900/60 dark:bg-emerald-950/30">
              <div className="flex items-center justify-between font-bold text-emerald-900 dark:text-emerald-200">
                <span>Volume &amp; Bulk Quantity Pricing</span>
                {activeBulkTier && (
                  <span className="rounded-full bg-emerald-600 px-2 py-0.5 text-[10px] font-bold text-white">
                    {activeBulkTier.ruleName} Applied
                  </span>
                )}
              </div>
              <div className="mt-2 grid grid-cols-1 gap-1.5 sm:grid-cols-2">
                {bulkTiers.map((tier) => {
                  const active = activeBulkTier?.ruleId === tier.ruleId
                  return (
                    <button
                      key={tier.ruleId}
                      type="button"
                      onClick={() => setQty(Math.min(maxQty, Number(tier.minQuantity)))}
                      className={`flex items-center justify-between rounded-xl border px-3 py-2 text-left transition cursor-pointer ${
                        active
                          ? 'border-emerald-600 bg-white shadow-xs dark:border-emerald-500 dark:bg-slate-900'
                          : 'border-emerald-200/70 bg-white/70 hover:border-emerald-400 dark:border-emerald-900 dark:bg-slate-900/60'
                      }`}
                    >
                      <span>
                        <strong className="text-slate-900 dark:text-white">
                          {tier.minQuantity}{tier.maxQuantity ? `–${tier.maxQuantity}` : '+'} units
                        </strong>
                        <span className="ml-1.5 text-[11px] text-emerald-700 dark:text-emerald-300">
                          Save {tier.discountPercent}%
                        </span>
                      </span>
                      <span className="font-mono font-bold text-slate-900 dark:text-white tabular-nums">
                        {formatCurrency(tier.unitPrice)}/ea
                      </span>
                    </button>
                  )
                })}
              </div>
            </div>
          )}

          {/* Live Stock Urgency Bar + Volume Quote Quick Tiers */}
          <div className="mt-4 rounded-2xl border border-slate-200/80 bg-slate-50/80 p-4 text-xs dark:border-slate-800 dark:bg-slate-900/60">
            <div className="flex items-center justify-between gap-2">
              <span className="font-semibold text-slate-700 dark:text-slate-200">
                Live Stock Meter
              </span>
              <span className="tabular-nums text-[11px] font-bold text-slate-600 dark:text-slate-300">
                {outOfStock
                  ? '0 units available'
                  : Number(product.availableQuantity) <= Number(product.lowStockThreshold ?? 10)
                    ? `Low stock — only ${product.availableQuantity} left`
                    : `${product.availableQuantity} units ready to ship`}
              </span>
            </div>
            <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-slate-800">
              <div
                className={`h-full rounded-full transition-all ${
                  outOfStock
                    ? 'w-0 bg-rose-500'
                    : Number(product.availableQuantity) <= Number(product.lowStockThreshold ?? 10)
                      ? 'bg-amber-500'
                      : 'bg-emerald-500'
                }`}
                style={{ width: `${Math.min(100, Math.round((Math.max(0, Number(product.availableQuantity)) / 50) * 100))}%` }}
              />
            </div>

            {!outOfStock && maxQty >= 2 && (
              <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-200/70 pt-2.5 dark:border-slate-800">
                <span className="text-[11px] font-semibold text-slate-500 dark:text-slate-400">
                  Bulk / Office Order Quote:
                </span>
                <div className="flex flex-wrap gap-1.5">
                  {[1, 5, 10, 25].filter((tier) => tier <= maxQty).map((tier) => (
                    <button
                      key={tier}
                      type="button"
                      onClick={() => setQty(tier)}
                      className={`rounded-full px-2.5 py-0.5 text-[11px] font-bold transition cursor-pointer ${
                        qty === tier
                          ? 'bg-slate-900 text-white dark:bg-blue-600'
                          : 'border border-slate-200 bg-white text-slate-700 hover:border-blue-300 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200'
                      }`}
                    >
                      {tier}x
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>

          <p className="mt-5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
            {product.description}
          </p>

          {parseSpecifications(product.specifications).length > 0 && (
            <div className="mt-6 overflow-hidden rounded-2xl border border-slate-200 bg-slate-50/70 dark:border-slate-800 dark:bg-slate-900/60">
              <div className="border-b border-slate-200 px-4 py-2.5 text-xs font-bold uppercase tracking-wider text-slate-500 dark:border-slate-800 dark:text-slate-400">
                Technical Specifications
              </div>
              <dl className="divide-y divide-slate-200/80 dark:divide-slate-800">
                {parseSpecifications(product.specifications).map(([specKey, specVal]) => (
                  <div key={specKey} className="grid grid-cols-1 gap-1 sm:grid-cols-3 sm:gap-3 px-4 py-2.5 text-xs">
                    <dt className="font-semibold text-slate-500 dark:text-slate-400">{specKey}</dt>
                    <dd className="sm:col-span-2 font-medium text-slate-900 dark:text-slate-100 break-words">{specVal}</dd>
                  </div>
                ))}
              </dl>
            </div>
          )}

          <div className="mt-8 flex flex-wrap items-center gap-3">
            <div className="inline-flex items-center rounded-full border border-slate-200 bg-white dark:border-slate-700 dark:bg-slate-900">
              <button
                type="button"
                disabled={qty <= 1 || outOfStock}
                onClick={() => setQty((q) => Math.max(1, q - 1))}
                className="p-3 text-slate-600 hover:text-slate-900 disabled:opacity-30 dark:text-slate-300 cursor-pointer"
                aria-label="Decrease quantity"
              >
                <Minus className="h-4 w-4" />
              </button>
              <span className="min-w-10 text-center text-sm font-bold tabular-nums dark:text-white">
                {qty}
              </span>
              <button
                type="button"
                disabled={qty >= maxQty || outOfStock}
                onClick={() => setQty((q) => Math.min(maxQty, q + 1))}
                className="p-3 text-slate-600 hover:text-slate-900 disabled:opacity-30 dark:text-slate-300 cursor-pointer"
                aria-label="Increase quantity"
              >
                <Plus className="h-4 w-4" />
              </button>
            </div>

            <button
              type="button"
              disabled={outOfStock}
              onClick={() => addToCart(product, qty)}
              className="flex flex-1 min-w-[140px] items-center justify-center gap-2 rounded-full bg-slate-900 px-5 py-3.5 text-sm font-semibold text-white transition hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
            >
              <ShoppingBag className="h-4 w-4" />
              {outOfStock ? 'Out of Stock' : `Add ${qty} to Cart`}
            </button>

            {!outOfStock && (
              <button
                type="button"
                onClick={handleBuyNow}
                className="flex flex-1 min-w-[130px] items-center justify-center gap-1.5 rounded-full bg-amber-500 px-5 py-3.5 text-sm font-bold text-slate-950 shadow-xs transition hover:bg-amber-400 cursor-pointer"
              >
                <Zap className="h-4 w-4" />
                Buy Now
              </button>
            )}

            <button
              type="button"
              onClick={() => toggleWishlist(product.id)}
              aria-label="Toggle wishlist"
              className={`inline-flex h-12 w-12 items-center justify-center rounded-full border transition cursor-pointer ${
                wishlisted
                  ? 'border-rose-300 bg-rose-500 text-white'
                  : 'border-slate-200 bg-white text-slate-600 hover:text-rose-500 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300'
              }`}
            >
              <Heart className={`h-5 w-5 ${wishlisted ? 'fill-current' : ''}`} />
            </button>

            {typeof toggleCompare === 'function' && (
              <button
                type="button"
                onClick={() => toggleCompare(product)}
                aria-label={compared ? 'Remove from compare' : 'Add to compare'}
                className={`inline-flex h-12 items-center gap-1.5 rounded-full border px-4 text-xs font-semibold transition cursor-pointer ${
                  compared
                    ? 'border-blue-500 bg-blue-600 text-white'
                    : 'border-slate-200 bg-white text-slate-700 hover:border-blue-300 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200'
                }`}
              >
                <Scale className="h-4 w-4" />
                {compared ? 'In Compare' : 'Compare'}
              </button>
            )}

            {typeof toggleRestockWatch === 'function' && (
              <button
                type="button"
                onClick={() => toggleRestockWatch(product)}
                aria-label={isWatchingRestock?.(product.id) ? 'Remove stock alert' : 'Watch stock alert'}
                className={`inline-flex h-12 items-center gap-1.5 rounded-full border px-4 text-xs font-semibold transition cursor-pointer ${
                  isWatchingRestock?.(product.id)
                    ? 'border-amber-400 bg-amber-500 text-white'
                    : 'border-slate-200 bg-white text-slate-700 hover:border-amber-300 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200'
                }`}
              >
                {isWatchingRestock?.(product.id) ? <BellRing className="h-4 w-4" /> : <Bell className="h-4 w-4" />}
                {isWatchingRestock?.(product.id) ? 'Watching Stock' : 'Stock Alert'}
              </button>
            )}
          </div>

          <div className="mt-6 rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 dark:border-slate-800 dark:bg-slate-900/70">
            <form onSubmit={handleCheckPincode} className="flex flex-wrap items-center gap-2">
              <div className="flex items-center gap-1.5 text-xs font-semibold text-slate-700 dark:text-slate-200">
                <MapPin className="h-4 w-4 text-blue-600 dark:text-blue-400" />
                Delivery Check
              </div>
              <input
                type="text"
                inputMode="numeric"
                maxLength={6}
                value={pincode}
                onChange={(e) => {
                  setPincode(e.target.value.replace(/\D/g, '').slice(0, 6))
                  setPinError('')
                }}
                placeholder="Enter 6-digit PIN"
                aria-label="Enter delivery PIN code"
                className="w-36 rounded-full border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-900 focus:border-blue-500 focus:bg-white focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
              <button
                type="submit"
                className="rounded-full bg-slate-900 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
              >
                Check
              </button>
            </form>
            {pinError && (
              <p className="mt-2 text-xs font-medium text-rose-600 dark:text-rose-400">{pinError}</p>
            )}
            {deliveryInfo && (
              <div className="mt-2.5 flex flex-wrap items-center gap-x-3 gap-y-1 rounded-xl bg-emerald-50/80 px-3 py-2 text-xs text-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-200">
                <span className="inline-flex items-center gap-1 font-bold">
                  <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600 dark:text-emerald-400" />
                  PIN {checkedPin}: {deliveryInfo.days}
                </span>
                <span className="text-[11px] opacity-80">
                  {deliveryInfo.zone} · {deliveryInfo.dispatch} (estimated dispatch schedule)
                </span>
              </div>
            )}
            <div className="mt-3 grid grid-cols-2 gap-2 border-t border-slate-100 pt-3 text-[11px] text-slate-600 dark:border-slate-800 dark:text-slate-300 sm:grid-cols-3">
              <span className="inline-flex items-center gap-1.5">
                <Truck className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" />
                Free Shipping ₹999+
              </span>
              <span className="inline-flex items-center gap-1.5">
                <RotateCcw className="h-3.5 w-3.5 text-emerald-600 dark:text-emerald-400" />
                7-Day Replacement
              </span>
              <span className="inline-flex items-center gap-1.5">
                <ShieldCheck className="h-3.5 w-3.5 text-indigo-600 dark:text-indigo-400" />
                1-Yr Brand Warranty
              </span>
            </div>
          </div>
        </div>
      </div>

      {/* Complete Your Setup — Complementary Live-Stock Accessories */}
      {(() => {
        const curSub = String(product.subcategoryName || '').toLowerCase()
        const pairingMap = {
          'phone cases & covers': ['Screen Protection', 'Charging', 'Power Banks', 'Audio'],
          'screen protection': ['Phone Cases & Covers', 'Charging', 'Mobile Stands', 'Audio'],
          charging: ['Power Banks', 'Phone Cases & Covers', 'SIM & Connectivity', 'Smart Office'],
          'power banks': ['Charging', 'Mobile Stands', 'Photography', 'Audio'],
          'mobile stands': ['Charging', 'Photography', 'Streaming', 'Audio'],
          photography: ['Streaming', 'Mobile Stands', 'Power Banks', 'SIM & Connectivity'],
          streaming: ['Photography', 'Mobile Stands', 'Audio', 'SIM & Connectivity'],
          smartwatches: ['Smart Rings', 'Audio', 'Bluetooth Speakers', 'Smart Tracking'],
          'fitness bands': ['Smartwatches', 'Smart Rings', 'Bluetooth Speakers', 'Audio'],
          'smart rings': ['Smartwatches', 'Fitness Bands', 'Smart Tracking', 'Charging'],
          'smart home': ['Smart Tracking', 'Smart Office', 'Bluetooth Speakers', 'Charging'],
          'gaming gadgets': ['Screen Protection', 'Charging', 'Power Banks', 'Audio'],
        }
        const preferred = pairingMap[curSub] || ['Charging', 'Power Banks', 'Audio', 'Smart Tracking']
        const pairings = preferred
          .map((sub) =>
            allProducts.find(
              (p) =>
                p.active !== false &&
                Number(p.availableQuantity) > 0 &&
                Number(p.id) !== Number(product.id) &&
                String(p.subcategoryName || '').toLowerCase() === sub.toLowerCase()
            )
          )
          .filter(Boolean)
        if (pairings.length === 0) return null
        return (
          <section className="mt-12 border-t border-slate-200 pt-8 dark:border-slate-800">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Package className="h-5 w-5 text-emerald-600 dark:text-emerald-400" />
                <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                  Pair It With Live-Stock Essentials
                </h2>
              </div>
              <Link
                to="/products?category=Mobile%20Accessories"
                className="text-xs font-semibold text-blue-600 hover:underline dark:text-blue-400"
              >
                Browse Accessories →
              </Link>
            </div>
            <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
              {pairings.map((pair) => (
                <ProductCard key={`pair-${pair.id}`} product={pair} />
              ))}
            </div>
          </section>
        )
      })()}

      {/* Customer Reviews Section */}
      <section className="mt-14 border-t border-slate-200 pt-10 dark:border-slate-800">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
            Customer Reviews ({reviews.length})
          </h2>
          {reviews.length > 0 && (
            <div className="w-full max-w-xs space-y-1">
              {ratingHistogram.map((row) => (
                <div key={row.star} className="flex items-center gap-2 text-[11px]">
                  <span className="w-7 font-semibold text-slate-600 dark:text-slate-300 tabular-nums">{row.star}★</span>
                  <div className="h-2 flex-1 overflow-hidden rounded-full bg-slate-200 dark:bg-slate-800">
                    <div className="h-full rounded-full bg-amber-400" style={{ width: `${row.pct}%` }} />
                  </div>
                  <span className="w-8 text-right text-slate-400 tabular-nums">{row.count}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="mt-6 grid gap-8 lg:grid-cols-12">
          <div className="lg:col-span-5">
            {isAuthenticated ? (
              <form
                onSubmit={handleReviewSubmit}
                className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
              >
                <h3 className="font-display text-base font-bold text-slate-900 dark:text-white">
                  {myReview ? 'Edit Your Review' : 'Write a Review'}
                </h3>
                <div className="mt-3 flex items-center gap-1.5">
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      key={star}
                      type="button"
                      onClick={() => setRating(star)}
                      aria-label={`Rate ${star} stars`}
                      className="p-1 cursor-pointer"
                    >
                      <Star
                        className={`h-5 w-5 ${
                          star <= rating
                            ? 'fill-amber-400 text-amber-400'
                            : 'text-slate-300 dark:text-slate-700'
                        }`}
                      />
                    </button>
                  ))}
                  <span className="ml-2 text-xs font-semibold text-slate-600 dark:text-slate-300">
                    {rating} / 5
                  </span>
                </div>

                <input
                  type="text"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  placeholder="Review headline (optional)"
                  className="mt-3 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <textarea
                  required
                  rows={3}
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                  placeholder="Share build quality, ergonomics, or setup feedback..."
                  className="mt-3 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <button
                  type="submit"
                  disabled={submittingReview}
                  className="mt-3 w-full rounded-full bg-slate-900 py-2.5 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
                >
                  {submittingReview ? 'Saving...' : myReview ? 'Update Review' : 'Submit Review'}
                </button>
              </form>
            ) : (
              <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-6 text-center dark:border-slate-700 dark:bg-slate-900">
                <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                  Sign in to rate and review this product.
                </p>
                <Link
                  to="/login"
                  className="mt-3 inline-block rounded-full bg-slate-900 px-5 py-2 text-xs font-semibold text-white dark:bg-blue-600"
                >
                  Sign in
                </Link>
              </div>
            )}
          </div>

          <div className="lg:col-span-7 space-y-4">
            {reviews.length === 0 ? (
              <p className="text-sm text-slate-500 dark:text-slate-400">
                No visible reviews yet. Be the first to review!
              </p>
            ) : (
              reviews.map((r) => (
                <div
                  key={r.id}
                  className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
                >
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-display text-sm font-bold text-slate-900 dark:text-white">
                          {r.customerName}
                        </span>
                        {r.verifiedPurchase && (
                          <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-semibold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                            <ShieldCheck className="h-3 w-3" />
                            Verified
                          </span>
                        )}
                      </div>
                      <div className="mt-1 flex items-center gap-1">
                        {Array.from({ length: 5 }).map((_, i) => (
                          <Star
                            key={i}
                            className={`h-3.5 w-3.5 ${
                              i < r.rating ? 'fill-amber-400 text-amber-400' : 'text-slate-300 dark:text-slate-700'
                            }`}
                          />
                        ))}
                        <span className="ml-2 text-xs text-slate-400">
                          {formatDateTime(r.createdAt)}
                        </span>
                      </div>
                    </div>
                    {(user?.id === r.customerId || user?.role === 'ADMIN') && (
                      <button
                        type="button"
                        onClick={() => handleDeleteReview(r.id)}
                        aria-label="Delete review"
                        className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600 dark:hover:bg-rose-950/50 cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                  {r.title && (
                    <h4 className="mt-2 font-semibold text-sm text-slate-900 dark:text-white">
                      {r.title}
                    </h4>
                  )}
                  <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">{r.comment}</p>
                </div>
              ))
            )}
          </div>
        </div>
      </section>

      {recs.length > 0 && (
        <section className="mt-14 border-t border-slate-200 pt-10 dark:border-slate-800">
          <div className="mb-5 flex items-center gap-2">
            <Sparkles className="h-5 w-5 text-blue-600 dark:text-blue-400" />
            <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
              Recommended Similar Hardware
            </h2>
          </div>
          <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {recs.slice(0, 3).map((rec) => (
              <ProductCard key={rec.id} product={rec} />
            ))}
          </div>
        </section>
      )}

      {recentProducts.length > 0 && (
        <section className="mt-14 border-t border-slate-200 pt-10 dark:border-slate-800">
          <div className="mb-5 flex items-center gap-2">
            <Clock className="h-5 w-5 text-slate-500 dark:text-slate-400" />
            <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
              Recently Viewed
            </h2>
          </div>
          <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {recentProducts.map((rp) => (
              <ProductCard key={`detail-recent-${rp.id}`} product={rp} />
            ))}
          </div>
        </section>
      )}

      {lightboxOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/85 p-4 backdrop-blur-sm"
          onClick={() => setLightboxOpen(false)}
        >
          <div className="relative max-w-4xl w-full rounded-3xl bg-white p-6 dark:bg-slate-900" onClick={(e) => e.stopPropagation()}>
            <button
              type="button"
              onClick={() => setLightboxOpen(false)}
              aria-label="Close zoom view"
              className="absolute right-4 top-4 rounded-full bg-slate-100 p-2 text-slate-700 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-200 cursor-pointer"
            >
              <X className="h-4 w-4" />
            </button>
            <img
              src={getProductImage(product)}
              onError={(e) => handleProductImageError(e, product, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
              alt={product.name}
              className="max-h-[75vh] w-full object-contain"
            />
          </div>
        </div>
      )}
    </div>
  )
}
