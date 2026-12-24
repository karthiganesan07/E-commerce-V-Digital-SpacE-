import { Link } from 'react-router-dom'
import { Plus, ArrowUpRight, Heart, Star, Eye, Scale } from 'lucide-react'
import { formatCurrency, getCategoryImage, getDiscountPercent, getEffectivePrice, getProductImage, getStockMeta, parseSpecifications } from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'
import { useStore } from '../context/StoreContext'

export default function ProductCard({ product }) {
  const store = useStore()
  const { addToCart, toggleWishlist, isWishlisted } = store
  const openQuickView = store.openQuickView
  const toggleCompare = store.toggleCompare
  const isCompared = store.isCompared

  const stock = getStockMeta(product.availableQuantity, product.lowStockThreshold)
  const outOfStock = Number(product.availableQuantity) <= 0
  const imageSrc = getProductImage(product)
  const wishlisted = isWishlisted(product.id)
  const compared = typeof isCompared === 'function' ? isCompared(product.id) : false
  const quickSpecs = parseSpecifications(product.specifications)
    .filter(([k]) => /^(capacity|power output|max wattage|output power|acoustic power|bluetooth version|hardness|display|display type|device model)$/i.test(k))
    .slice(0, 2)
    .map(([, v]) => (v.length > 26 ? `${v.slice(0, 24)}…` : v))

  return (
    <article className="group flex flex-col overflow-hidden rounded-2xl border border-slate-200/80 bg-white studio-surface transition-all duration-200 hover:-translate-y-1 hover:border-blue-300/90 hover:shadow-[0_20px_44px_-18px_rgba(37,99,235,0.24)] dark:border-slate-800 dark:bg-slate-900 dark:hover:border-blue-500/60">
      <div className="relative aspect-[4/3] overflow-hidden bg-gradient-to-b from-[#F8F9FB] to-[#EEF0F4] dark:from-slate-800/80 dark:to-slate-900/80">
        <Link to={`/products/${product.id}`} className="block h-full w-full p-4">
          <img
            src={imageSrc}
            onError={(e) => handleProductImageError(e, product, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
            alt={product.name}
            loading="lazy"
            className="h-full w-full object-contain transition duration-500 ease-out group-hover:scale-105"
          />
        </Link>

        <span className="absolute left-3 top-3 rounded-full border border-slate-200/70 bg-white/95 px-2.5 py-1 text-[11px] font-medium text-slate-700 backdrop-blur-sm dark:border-slate-700 dark:bg-slate-900/90 dark:text-slate-200">
          {product.categoryName}
        </span>

        {getDiscountPercent(product) > 0 && (
          <span className="absolute left-3 bottom-3 rounded-full bg-emerald-700 px-2.5 py-0.5 text-[11px] font-bold text-white shadow-sm">
            -{getDiscountPercent(product)}% OFF
          </span>
        )}
        {product.featured && (
          <span className="absolute right-3 bottom-3 rounded-full bg-amber-700 px-2.5 py-0.5 text-[10px] font-bold uppercase tracking-wide text-white shadow-sm">
            Featured
          </span>
        )}

        <div className="absolute right-3 top-3 flex flex-col gap-1.5">
          <button
            type="button"
            onClick={() => toggleWishlist(product.id)}
            aria-label={wishlisted ? `Remove ${product.name} from wishlist` : `Add ${product.name} to wishlist`}
            className={`inline-flex h-8 w-8 items-center justify-center rounded-full border backdrop-blur-sm transition cursor-pointer ${
              wishlisted
                ? 'border-rose-200 bg-rose-500 text-white'
                : 'border-slate-200/80 bg-white/95 text-slate-600 hover:text-rose-500 dark:border-slate-700 dark:bg-slate-900/90 dark:text-slate-300'
            }`}
          >
            <Heart className={`h-3.5 w-3.5 ${wishlisted ? 'fill-current' : ''}`} />
          </button>

          {typeof openQuickView === 'function' && (
            <button
              type="button"
              onClick={() => openQuickView(product)}
              aria-label={`Quick view ${product.name}`}
              title="Quick View"
              className="inline-flex h-8 w-8 items-center justify-center rounded-full border border-slate-200/80 bg-white/95 text-slate-600 backdrop-blur-sm transition hover:border-blue-300 hover:text-blue-600 sm:opacity-0 sm:group-hover:opacity-100 sm:focus:opacity-100 dark:border-slate-700 dark:bg-slate-900/90 dark:text-slate-300 cursor-pointer"
            >
              <Eye className="h-3.5 w-3.5" />
            </button>
          )}

          {typeof toggleCompare === 'function' && (
            <button
              type="button"
              onClick={() => toggleCompare(product)}
              aria-label={compared ? `Remove ${product.name} from compare` : `Compare ${product.name}`}
              title={compared ? 'In Compare Tray' : 'Compare Specs'}
              className={`inline-flex h-8 w-8 items-center justify-center rounded-full border backdrop-blur-sm transition cursor-pointer ${
                compared
                  ? 'border-blue-500 bg-blue-600 text-white'
                  : 'border-slate-200/80 bg-white/95 text-slate-600 hover:border-blue-300 hover:text-blue-600 sm:opacity-0 sm:group-hover:opacity-100 sm:focus:opacity-100 dark:border-slate-700 dark:bg-slate-900/90 dark:text-slate-300'
              }`}
            >
              <Scale className="h-3.5 w-3.5" />
            </button>
          )}
        </div>
      </div>

      <div className="flex flex-1 flex-col p-4 sm:p-5">
        <div className="flex items-start justify-between gap-2">
          <Link
            to={`/products/${product.id}`}
            className="font-display text-[15px] font-semibold leading-snug text-slate-900 transition group-hover:text-blue-700 dark:text-white dark:group-hover:text-blue-400 line-clamp-1"
          >
            {product.name}
          </Link>
          <Link
            to={`/products/${product.id}`}
            className="shrink-0 rounded-md p-1 text-slate-400 transition hover:bg-slate-100 hover:text-slate-700 dark:hover:bg-slate-800 dark:hover:text-slate-200"
            aria-label={`View ${product.name} details`}
          >
            <ArrowUpRight className="h-4 w-4" />
          </Link>
        </div>

        <p className="mt-1.5 text-xs leading-relaxed text-slate-500 dark:text-slate-400 line-clamp-2">
          {product.description}
        </p>

        <div className="my-3.5 flex flex-wrap items-center gap-1.5">
          {product.brand && (
            <span className="rounded-full bg-blue-50 px-2 py-0.5 text-[10px] font-semibold text-blue-700 dark:bg-blue-950/60 dark:text-blue-300">
              {product.brand}
            </span>
          )}
          {product.subcategoryName && (
            <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-medium text-slate-600 dark:bg-slate-800 dark:text-slate-300">
              {product.subcategoryName}
            </span>
          )}
          {quickSpecs.map((specLabel) => (
            <span
              key={specLabel}
              className="rounded-full border border-indigo-200/70 bg-indigo-50/80 px-2 py-0.5 text-[10px] font-medium text-indigo-700 dark:border-indigo-800/70 dark:bg-indigo-950/50 dark:text-indigo-300"
            >
              {specLabel}
            </span>
          ))}
          <span className={`inline-flex items-center gap-1.5 rounded-full border px-2 py-0.5 text-[11px] font-medium ${stock.badgeClass}`}>
            <span className={`h-1.5 w-1.5 rounded-full ${stock.dotClass}`} />
            {stock.shortLabel}
          </span>
          {Number(product.reviewCount) > 0 && (
            <span className="inline-flex items-center gap-1 rounded-full border border-amber-200 bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-800 dark:border-amber-800 dark:bg-amber-950/50 dark:text-amber-300">
              <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
              {Number(product.averageRating).toFixed(1)} ({product.reviewCount})
            </span>
          )}
          <span className="ml-auto text-[10px] text-slate-600 dark:text-slate-400 tabular-nums">
            {product.sku || `#${product.id}`}
          </span>
        </div>

        <div className="mt-auto flex items-center justify-between border-t border-slate-100 pt-4 dark:border-slate-800">
          <div className="flex flex-col">
            <div className="flex items-baseline gap-1.5">
              <span className="font-display text-lg font-bold tracking-tight text-slate-900 dark:text-white tabular-nums">
                {formatCurrency(getEffectivePrice(product))}
              </span>
              {getDiscountPercent(product) > 0 && (
                <span className="text-xs text-slate-500 dark:text-slate-400 line-through tabular-nums">
                  {formatCurrency(product.price)}
                </span>
              )}
            </div>
            {getDiscountPercent(product) > 0 && (
              <span className="text-[11px] font-semibold text-emerald-700 dark:text-emerald-400">
                Save {getDiscountPercent(product)}%
              </span>
            )}
          </div>
          <button
            type="button"
            disabled={outOfStock}
            onClick={() => addToCart(product, 1)}
            className={`inline-flex items-center gap-1.5 rounded-full px-3.5 py-2 text-xs font-semibold transition cursor-pointer ${
              outOfStock
                ? 'bg-slate-100 text-slate-400 cursor-not-allowed dark:bg-slate-800 dark:text-slate-600'
                : 'bg-slate-900 text-white hover:bg-blue-600 dark:bg-blue-600 dark:hover:bg-blue-500'
            }`}
          >
            <Plus className="h-3.5 w-3.5" strokeWidth={2.5} />
            {outOfStock ? 'Unavailable' : 'Add'}
          </button>
        </div>
      </div>
    </article>
  )
}
