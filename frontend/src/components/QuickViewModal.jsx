import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  X,
  Plus,
  Minus,
  ShoppingBag,
  Heart,
  Scale,
  ArrowUpRight,
  Star,
  ShieldCheck,
} from 'lucide-react'
import { useStore } from '../context/StoreContext'
import {
  formatCurrency,
  getCategoryImage,
  getDiscountPercent,
  getEffectivePrice,
  getProductImage,
  getStockMeta,
  parseSpecifications,
} from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'

export default function QuickViewModal() {
  const store = useStore()
  const product = store.quickViewProduct
  const setProduct = store.setQuickViewProduct || (() => {})
  const addToCart = store.addToCart || (() => {})
  const toggleWishlist = store.toggleWishlist || (() => {})
  const isWishlisted = store.isWishlisted || (() => false)
  const toggleCompare = store.toggleCompare || (() => {})
  const isCompared = store.isCompared || (() => false)

  const [qty, setQty] = useState(1)

  useEffect(() => {
    setQty(1)
  }, [product?.id])

  useEffect(() => {
    if (!product) return
    function onKey(e) {
      if (e.key === 'Escape') setProduct(null)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [product, setProduct])

  if (!product) return null

  const stock = getStockMeta(product.availableQuantity, product.lowStockThreshold)
  const outOfStock = Number(product.availableQuantity) <= 0
  const maxQty = Math.max(1, Math.floor(Number(product.availableQuantity) || 1))
  const effective = getEffectivePrice(product)
  const discountPct = getDiscountPercent(product)
  const specs = parseSpecifications(product.specifications).slice(0, 6)
  const wishlisted = isWishlisted(product.id)
  const compared = isCompared(product.id)

  const taxableBase = effective / 1.18
  const gstIncluded = effective - taxableBase

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-xs"
      onClick={() => setProduct(null)}
    >
      <div
        role="dialog"
        aria-label={`Quick view ${product.name}`}
        onClick={(e) => e.stopPropagation()}
        className="relative grid w-full max-w-4xl overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-2xl dark:border-slate-700 dark:bg-slate-900 md:grid-cols-12 animate-slide-up max-h-[90vh] overflow-y-auto"
      >
        <button
          type="button"
          onClick={() => setProduct(null)}
          aria-label="Close quick view"
          className="absolute right-4 top-4 z-10 inline-flex h-9 w-9 items-center justify-center rounded-full border border-slate-200 bg-white/90 text-slate-600 hover:text-slate-900 dark:border-slate-700 dark:bg-slate-800/90 dark:text-slate-300 cursor-pointer"
        >
          <X className="h-4 w-4" />
        </button>

        <div className="relative flex items-center justify-center bg-[#F4F5F7] p-6 sm:p-8 dark:bg-slate-800/70 md:col-span-5">
          <img
            src={getProductImage(product)}
            onError={(e) => handleProductImageError(e, product, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
            alt={product.name}
            className="max-h-72 w-full object-contain"
          />
          {discountPct > 0 && (
            <span className="absolute left-4 top-4 rounded-full bg-emerald-600 px-3 py-1 text-xs font-bold text-white shadow-sm">
              -{discountPct}% OFF
            </span>
          )}
        </div>

        <div className="flex flex-col p-6 sm:p-8 md:col-span-7">
          <div className="flex flex-wrap items-center gap-2 pr-8">
            <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-[11px] font-semibold text-slate-700 dark:bg-slate-800 dark:text-slate-300">
              {product.categoryName}
            </span>
            {product.brand && (
              <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-[11px] font-semibold text-blue-700 dark:bg-blue-950/60 dark:text-blue-300">
                {product.brand}
              </span>
            )}
            <span className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[11px] font-medium ${stock.badgeClass}`}>
              <span className={`h-1.5 w-1.5 rounded-full ${stock.dotClass}`} />
              {stock.label}
            </span>
          </div>

          <h2 className="mt-3 font-display text-xl sm:text-2xl font-extrabold text-slate-900 dark:text-white">
            {product.name}
          </h2>

          <div className="mt-2 flex flex-wrap items-baseline gap-2.5">
            <span className="font-display text-2xl font-extrabold text-slate-900 dark:text-white tabular-nums">
              {formatCurrency(effective)}
            </span>
            {discountPct > 0 && (
              <span className="text-sm text-slate-400 line-through tabular-nums">
                {formatCurrency(product.price)}
              </span>
            )}
            {Number(product.reviewCount) > 0 && (
              <span className="inline-flex items-center gap-1 text-xs font-semibold text-amber-700 dark:text-amber-300">
                <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                {Number(product.averageRating).toFixed(1)} ({product.reviewCount})
              </span>
            )}
          </div>

          <p className="mt-1 inline-flex items-center gap-1.5 text-[11px] text-slate-500 dark:text-slate-400">
            <ShieldCheck className="h-3.5 w-3.5 text-emerald-600 dark:text-emerald-400" />
            GST Invoice included ({formatCurrency(taxableBase)} base + {formatCurrency(gstIncluded)} 18% GST)
          </p>

          <p className="mt-3 text-sm leading-relaxed text-slate-600 dark:text-slate-300 line-clamp-3">
            {product.description}
          </p>

          {specs.length > 0 && (
            <div className="mt-4 grid grid-cols-2 gap-2 rounded-2xl border border-slate-200 bg-slate-50/70 p-3 text-xs dark:border-slate-800 dark:bg-slate-950/40">
              {specs.map(([k, v]) => (
                <div key={k} className="min-w-0">
                  <span className="block text-[10px] font-semibold uppercase tracking-wide text-slate-400">
                    {k}
                  </span>
                  <span className="block truncate font-semibold text-slate-800 dark:text-slate-200">
                    {v}
                  </span>
                </div>
              ))}
            </div>
          )}

          <div className="mt-5 flex flex-wrap items-center gap-2.5 pt-2">
            <div className="inline-flex items-center rounded-full border border-slate-200 bg-slate-50 dark:border-slate-700 dark:bg-slate-800">
              <button
                type="button"
                disabled={qty <= 1 || outOfStock}
                onClick={() => setQty((q) => Math.max(1, q - 1))}
                className="p-2.5 text-slate-600 dark:text-slate-300 disabled:opacity-30 cursor-pointer"
                aria-label="Decrease quick view quantity"
              >
                <Minus className="h-3.5 w-3.5" />
              </button>
              <span className="min-w-8 text-center text-xs font-bold tabular-nums dark:text-white">
                {qty}
              </span>
              <button
                type="button"
                disabled={qty >= maxQty || outOfStock}
                onClick={() => setQty((q) => Math.min(maxQty, q + 1))}
                className="p-2.5 text-slate-600 dark:text-slate-300 disabled:opacity-30 cursor-pointer"
                aria-label="Increase quick view quantity"
              >
                <Plus className="h-3.5 w-3.5" />
              </button>
            </div>

            <button
              type="button"
              disabled={outOfStock}
              onClick={() => {
                addToCart(product, qty)
                setProduct(null)
              }}
              className="flex flex-1 min-w-[140px] items-center justify-center gap-2 rounded-full bg-slate-900 px-5 py-2.5 text-xs font-semibold text-white transition hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
            >
              <ShoppingBag className="h-4 w-4" />
              {outOfStock ? 'Out of Stock' : `Add ${qty} to Cart`}
            </button>

            <button
              type="button"
              onClick={() => toggleWishlist(product.id)}
              aria-label="Toggle wishlist from quick view"
              className={`inline-flex h-10 w-10 items-center justify-center rounded-full border transition cursor-pointer ${
                wishlisted
                  ? 'border-rose-300 bg-rose-500 text-white'
                  : 'border-slate-200 text-slate-600 hover:text-rose-500 dark:border-slate-700 dark:text-slate-300'
              }`}
            >
              <Heart className={`h-4 w-4 ${wishlisted ? 'fill-current' : ''}`} />
            </button>

            <button
              type="button"
              onClick={() => toggleCompare(product)}
              aria-label="Toggle compare from quick view"
              className={`inline-flex h-10 items-center gap-1 rounded-full border px-3 text-xs font-semibold transition cursor-pointer ${
                compared
                  ? 'border-blue-500 bg-blue-50 text-blue-700 dark:border-blue-500 dark:bg-blue-950/60 dark:text-blue-300'
                  : 'border-slate-200 text-slate-600 hover:border-blue-300 dark:border-slate-700 dark:text-slate-300'
              }`}
            >
              <Scale className="h-3.5 w-3.5" />
              {compared ? 'In Compare' : 'Compare'}
            </button>
          </div>

          <Link
            to={`/products/${product.id}`}
            onClick={() => setProduct(null)}
            className="mt-4 inline-flex items-center gap-1 text-xs font-semibold text-blue-600 hover:underline dark:text-blue-400"
          >
            Open full product page &amp; reviews
            <ArrowUpRight className="h-3.5 w-3.5" />
          </Link>
        </div>
      </div>
    </div>
  )
}
