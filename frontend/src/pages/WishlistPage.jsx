import { useMemo } from 'react'
import { Link } from 'react-router-dom'
import { Heart, ShoppingBag, Trash2, Tag, AlertTriangle } from 'lucide-react'
import { useStore } from '../context/StoreContext'
import { EmptyState } from '../components/States'
import { formatCurrency, getCategoryImage, getEffectivePrice, getProductImage, getStockMeta } from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'

export default function WishlistPage() {
  const store = useStore()
  const { wishlist = [], addToCart, toggleWishlist } = store
  const addManyToCart = store.addManyToCart
  const setCartOpen = store.setCartOpen

  const summary = useMemo(() => {
    let discountCount = 0
    let totalSavings = 0
    let alertCount = 0
    const inStockItems = []

    wishlist.forEach((p) => {
      const mrp = Number(p.price || 0)
      const eff = getEffectivePrice(p)
      if (eff < mrp) {
        discountCount += 1
        totalSavings += mrp - eff
      }
      const qty = Number(p.availableQuantity ?? 0)
      const low = Number(p.lowStockThreshold ?? 10)
      if (qty <= 0 || qty <= low) alertCount += 1
      if (qty > 0) inStockItems.push(p)
    })

    return { discountCount, totalSavings, alertCount, inStockItems }
  }, [wishlist])

  function handleAddAllInStock() {
    if (summary.inStockItems.length === 0) return
    if (typeof addManyToCart === 'function') {
      addManyToCart(summary.inStockItems.map((p) => ({ product: p, quantity: 1 })))
    } else {
      summary.inStockItems.forEach((p) => addToCart(p, 1))
    }
    setCartOpen?.(true)
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8 animate-fade-in">
      <div className="mb-8 flex flex-wrap items-end justify-between gap-4">
        <div>
          <span className="text-xs font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
            Saved Hardware
          </span>
          <h1 className="mt-1 font-display text-3xl font-bold text-slate-900 dark:text-white">
            Your Wishlist
          </h1>
        </div>
        <Link
          to="/products"
          className="text-sm font-semibold text-blue-600 hover:underline dark:text-blue-400"
        >
          Browse Catalog
        </Link>
      </div>

      {wishlist.length > 0 && (
        <div className="mb-7 flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900">
          <div className="flex flex-wrap items-center gap-4 text-xs">
            <span className="inline-flex items-center gap-1.5 font-semibold text-slate-700 dark:text-slate-200">
              <Tag className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
              <span>
                <strong className="tabular-nums">{summary.discountCount}</strong> item{summary.discountCount === 1 ? '' : 's'} on discount
              </span>
            </span>
            {summary.totalSavings > 0 && (
              <span className="rounded-full bg-emerald-50 px-2.5 py-1 font-bold text-emerald-700 tabular-nums dark:bg-emerald-950/60 dark:text-emerald-300">
                Save {formatCurrency(summary.totalSavings)} total
              </span>
            )}
            {summary.alertCount > 0 && (
              <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2.5 py-1 font-semibold text-amber-800 tabular-nums dark:bg-amber-950/50 dark:text-amber-300">
                <AlertTriangle className="h-3.5 w-3.5" />
                {summary.alertCount} low / out-of-stock alert{summary.alertCount === 1 ? '' : 's'}
              </span>
            )}
          </div>
          <button
            type="button"
            disabled={summary.inStockItems.length === 0}
            onClick={handleAddAllInStock}
            className="inline-flex items-center gap-1.5 rounded-full bg-slate-900 px-4 py-2 text-xs font-semibold text-white transition hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
          >
            <ShoppingBag className="h-3.5 w-3.5" />
            Add All In-Stock ({summary.inStockItems.length})
          </button>
        </div>
      )}

      {wishlist.length === 0 ? (
        <EmptyState
          icon={Heart}
          title="Your wishlist is empty"
          description="Save keyboards, monitors, mice, and accessories from the catalog to revisit or move to cart anytime."
          action={
            <Link
              to="/products"
              className="rounded-full bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white dark:bg-blue-600"
            >
              Explore Products
            </Link>
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-5 sm:gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {wishlist.map((product) => {
            const stock = getStockMeta(product.availableQuantity, product.lowStockThreshold)
            const outOfStock = Number(product.availableQuantity) <= 0
            return (
              <div
                key={product.id}
                className="flex flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900"
              >
                <Link to={`/products/${product.id}`} className="aspect-[4/3] overflow-hidden bg-[#F4F5F7] p-2 dark:bg-slate-800/70">
                  <img
                    src={getProductImage(product)}
                    onError={(e) => handleProductImageError(e, product, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
                    alt={product.name}
                    className="h-full w-full object-contain"
                  />
                </Link>
                <div className="flex flex-1 flex-col p-4 sm:p-5">
                  <Link
                    to={`/products/${product.id}`}
                    className="font-display text-base font-bold text-slate-900 hover:text-blue-600 dark:text-white"
                  >
                    {product.name}
                  </Link>
                  <p className="mt-1 text-xs text-slate-500 dark:text-slate-400 line-clamp-2">
                    {product.description}
                  </p>
                  <div className="mt-3 flex items-center justify-between">
                    <span className={`rounded-full border px-2.5 py-0.5 text-[11px] font-medium ${stock.badgeClass}`}>
                      {stock.shortLabel}
                    </span>
                    <div className="text-right">
                      <span className="font-display text-lg font-bold text-slate-900 dark:text-white tabular-nums">
                        {formatCurrency(getEffectivePrice(product))}
                      </span>
                      {getEffectivePrice(product) < Number(product.price) && (
                        <span className="ml-1.5 text-xs text-slate-400 line-through tabular-nums">
                          {formatCurrency(product.price)}
                        </span>
                      )}
                    </div>
                  </div>
                  <div className="mt-4 flex gap-2 border-t border-slate-100 pt-3 dark:border-slate-800">
                    <button
                      type="button"
                      disabled={outOfStock}
                      onClick={() => addToCart(product, 1)}
                      className="flex flex-1 items-center justify-center gap-1.5 rounded-full bg-slate-900 py-2 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
                    >
                      <ShoppingBag className="h-3.5 w-3.5" />
                      Move to Cart
                    </button>
                    <button
                      type="button"
                      onClick={() => toggleWishlist(product.id)}
                      aria-label={`Remove ${product.name}`}
                      className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-slate-200 text-slate-500 hover:border-rose-300 hover:text-rose-600 dark:border-slate-700 dark:text-slate-400 cursor-pointer"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}
