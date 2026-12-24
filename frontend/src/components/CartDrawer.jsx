import { useState } from 'react'
import { Link } from 'react-router-dom'
import { X, Minus, Plus, Trash2, ShoppingBag, ArrowRight, Bookmark, Truck, CheckCircle2, AlertCircle, RefreshCw } from 'lucide-react'
import { useStore } from '../context/StoreContext'
import { formatCurrency, getCategoryImage, getEffectivePrice, getProductImage } from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'

const FREE_SHIPPING_THRESHOLD = 999

export default function CartDrawer() {
  const store = useStore()
  const {
    cart,
    cartOpen,
    setCartOpen,
    cartSubtotal,
    cartCount,
    products,
    updateCartQuantity,
    removeFromCart,
    clearCart,
  } = store
  const savedForLater = store.savedForLater || []
  const saveForLater = store.saveForLater
  const moveSavedToCart = store.moveSavedToCart
  const removeSavedForLater = store.removeSavedForLater
  const cartLoading = Boolean(store.cartLoading)
  const cartError = store.cartError || null
  const cartNotices = store.cartNotices || []
  const dismissCartNotice = store.dismissCartNotice
  const refreshCart = store.refreshCart
  const [confirmClear, setConfirmClear] = useState(false)

  if (!cartOpen) return null

  const remainingForFreeShip = Math.max(0, FREE_SHIPPING_THRESHOLD - cartSubtotal)
  const freeShipPct = Math.min(100, Math.round((cartSubtotal / FREE_SHIPPING_THRESHOLD) * 100))

  return (
    <div className="fixed inset-0 z-50 flex justify-end">
      <div
        className="absolute inset-0 bg-slate-900/35 backdrop-blur-[2px]"
        onClick={() => setCartOpen(false)}
      />
      <aside className="relative flex h-full w-full max-w-md flex-col bg-white shadow-2xl dark:bg-slate-900 animate-slide-in-right">
        <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4 dark:border-slate-800">
          <div className="flex items-center gap-2.5">
            <ShoppingBag className="h-5 w-5 text-slate-900 dark:text-white" />
            <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
              Shopping Cart
            </h2>
            <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs font-semibold text-slate-600 dark:bg-slate-800 dark:text-slate-300 tabular-nums">
              {cartCount}
            </span>
          </div>
          <button
            type="button"
            onClick={() => setCartOpen(false)}
            className="rounded-lg p-1.5 text-slate-500 transition hover:bg-slate-100 hover:text-slate-900 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-white cursor-pointer"
            aria-label="Close cart drawer"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {cart.length > 0 && (
          <div className="border-b border-slate-100 bg-slate-50/80 px-6 py-3 dark:border-slate-800 dark:bg-slate-950/60">
            <div className="flex items-center justify-between gap-2 text-xs">
              {remainingForFreeShip > 0 ? (
                <span className="inline-flex items-center gap-1.5 font-medium text-slate-700 dark:text-slate-200">
                  <Truck className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" />
                  Add <strong className="tabular-nums text-slate-900 dark:text-white">{formatCurrency(remainingForFreeShip)}</strong> more for <strong>FREE Express Shipping</strong>
                </span>
              ) : (
                <span className="inline-flex items-center gap-1.5 font-semibold text-emerald-700 dark:text-emerald-400">
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  FREE Express Shipping unlocked!
                </span>
              )}
              <span className="text-[11px] font-bold tabular-nums text-slate-500 dark:text-slate-400">
                {freeShipPct}%
              </span>
            </div>
            <div className="mt-1.5 h-1.5 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-slate-800">
              <div
                className={`h-full rounded-full transition-all duration-300 ${
                  remainingForFreeShip === 0 ? 'bg-emerald-500' : 'bg-blue-600'
                }`}
                style={{ width: `${freeShipPct}%` }}
              />
            </div>
          </div>
        )}

        <div className="flex-1 overflow-y-auto px-5 py-5 sm:px-6">
          {cartError && (
            <div className="mb-4 flex items-start justify-between gap-2.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/60 dark:text-rose-200">
              <div className="flex items-start gap-2">
                <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                <span>{cartError}</span>
              </div>
              {typeof refreshCart === 'function' && (
                <button
                  type="button"
                  onClick={() => refreshCart()}
                  className="inline-flex shrink-0 items-center gap-1 font-semibold underline cursor-pointer"
                >
                  <RefreshCw className="h-3 w-3" />
                  Retry
                </button>
              )}
            </div>
          )}

          {cartNotices.length > 0 && (
            <div className="mb-4 space-y-2">
              {cartNotices.map((n, idx) => (
                <div
                  key={`${n.code}-${n.productId}-${idx}`}
                  className="flex items-start justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50/90 px-3.5 py-2.5 text-[11px] text-amber-900 dark:border-amber-900/60 dark:bg-amber-950/40 dark:text-amber-200"
                >
                  <span>{n.message}</span>
                  {typeof dismissCartNotice === 'function' && (
                    <button
                      type="button"
                      onClick={() => dismissCartNotice(idx)}
                      aria-label="Dismiss cart notice"
                      className="text-amber-700 hover:text-amber-950 dark:text-amber-300 cursor-pointer"
                    >
                      <X className="h-3 w-3" />
                    </button>
                  )}
                </div>
              ))}
            </div>
          )}

          {cartLoading && cart.length === 0 ? (
            <div className="space-y-3 py-4">
              <div className="h-20 animate-pulse rounded-xl bg-slate-100 dark:bg-slate-800" />
              <div className="h-20 animate-pulse rounded-xl bg-slate-100 dark:bg-slate-800" />
            </div>
          ) : cart.length === 0 ? (
            <div className="flex flex-col items-center justify-center py-10 text-center">
              <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-100 text-slate-400 dark:bg-slate-800">
                <ShoppingBag className="h-7 w-7" />
              </div>
              <p className="mt-4 font-display text-base font-semibold text-slate-900 dark:text-white">
                Your cart is empty
              </p>
              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                Browse the catalog and add hardware to get started.
              </p>
              <Link
                to="/products"
                onClick={() => setCartOpen(false)}
                className="mt-5 inline-flex items-center gap-2 rounded-full bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white transition hover:bg-slate-800 dark:bg-blue-600"
              >
                Explore Products
              </Link>
            </div>
          ) : (
            <ul className="divide-y divide-slate-100 dark:divide-slate-800">
              {cart.map((item) => {
                const live = products.find((p) => p.id === item.productId)
                const price = live ? getEffectivePrice(live) : getEffectivePrice(item)
                const stock = live ? Number(live.availableQuantity) : item.quantity
                return (
                  <li key={item.productId} className="flex gap-4 py-4">
                    <img
                      src={getProductImage(live || item)}
                      onError={(e) => handleProductImageError(e, live || item, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
                      alt={item.name}
                      className="h-20 w-20 shrink-0 rounded-xl border border-slate-100 bg-[#F4F5F7] p-1 object-contain dark:border-slate-800 dark:bg-slate-800"
                    />
                    <div className="flex flex-1 flex-col min-w-0">
                      <div className="flex items-start justify-between gap-2">
                        <Link
                          to={`/products/${item.productId}`}
                          onClick={() => setCartOpen(false)}
                          className="font-display text-sm font-semibold text-slate-900 truncate hover:text-blue-700 dark:text-white dark:hover:text-blue-400"
                        >
                          {item.name}
                        </Link>
                        <button
                          type="button"
                          onClick={() => removeFromCart(item.productId)}
                          className="text-slate-400 transition hover:text-rose-600 cursor-pointer"
                          aria-label={`Remove ${item.name}`}
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                      <span className="text-xs text-slate-500 dark:text-slate-400">
                        {item.categoryName}
                      </span>
                      <div className="mt-auto flex items-center justify-between pt-2">
                        <div className="inline-flex items-center rounded-full border border-slate-200 bg-slate-50 dark:border-slate-700 dark:bg-slate-800">
                          <button
                            type="button"
                            onClick={() => updateCartQuantity(item.productId, item.quantity - 1)}
                            className="p-1.5 text-slate-600 hover:text-slate-900 dark:text-slate-300 cursor-pointer"
                            aria-label="Decrease quantity"
                          >
                            <Minus className="h-3.5 w-3.5" />
                          </button>
                          <span className="min-w-7 text-center text-xs font-semibold tabular-nums dark:text-white">
                            {item.quantity}
                          </span>
                          <button
                            type="button"
                            disabled={item.quantity >= stock}
                            onClick={() => updateCartQuantity(item.productId, item.quantity + 1)}
                            className="p-1.5 text-slate-600 hover:text-slate-900 disabled:opacity-30 dark:text-slate-300 cursor-pointer"
                            aria-label="Increase quantity"
                          >
                            <Plus className="h-3.5 w-3.5" />
                          </button>
                        </div>
                        <span className="font-display text-sm font-bold text-slate-900 dark:text-white tabular-nums">
                          {formatCurrency(price * item.quantity)}
                        </span>
                      </div>
                      {typeof saveForLater === 'function' && (
                        <button
                          type="button"
                          onClick={() => saveForLater(item)}
                          className="mt-1.5 inline-flex items-center gap-1 self-start text-[11px] font-medium text-blue-600 hover:underline dark:text-blue-400 cursor-pointer"
                        >
                          <Bookmark className="h-3 w-3" />
                          Save for later
                        </button>
                      )}
                    </div>
                  </li>
                )
              })}
            </ul>
          )}

          {savedForLater.length > 0 && (
            <div className="mt-6 border-t border-slate-200 pt-4 dark:border-slate-800">
              <div className="mb-2.5 flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                <Bookmark className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" />
                Saved for Later ({savedForLater.length})
              </div>
              <ul className="space-y-2.5">
                {savedForLater.map((saved) => {
                  const live = products.find((p) => Number(p.id) === Number(saved.productId))
                  const displayPrice = live ? getEffectivePrice(live) : getEffectivePrice(saved)
                  const oos = live ? Number(live.availableQuantity) <= 0 : false
                  return (
                    <li
                      key={`saved-${saved.productId}`}
                      className="flex items-center gap-3 rounded-xl border border-slate-200 bg-slate-50/60 p-2.5 dark:border-slate-800 dark:bg-slate-800/40"
                    >
                      <img
                        src={getProductImage(live || saved)}
                        onError={(e) => handleProductImageError(e, live || saved, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
                        alt={saved.name}
                        className="h-12 w-12 shrink-0 rounded-lg border border-slate-200 bg-white p-0.5 object-contain dark:border-slate-700 dark:bg-slate-900"
                      />
                      <div className="min-w-0 flex-1">
                        <Link
                          to={`/products/${saved.productId}`}
                          onClick={() => setCartOpen(false)}
                          className="block truncate text-xs font-semibold text-slate-900 hover:text-blue-600 dark:text-white"
                        >
                          {saved.name}
                        </Link>
                        <div className="mt-0.5 flex items-center gap-2 text-[11px]">
                          <span className="font-bold text-slate-800 dark:text-slate-200 tabular-nums">
                            {formatCurrency(displayPrice)}
                          </span>
                          {oos && <span className="font-semibold text-rose-600 dark:text-rose-400">Out of stock</span>}
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center gap-1">
                        {typeof moveSavedToCart === 'function' && (
                          <button
                            type="button"
                            disabled={oos}
                            onClick={() => moveSavedToCart(saved.productId)}
                            className="rounded-full bg-slate-900 px-2.5 py-1 text-[10px] font-semibold text-white hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
                          >
                            Move
                          </button>
                        )}
                        {typeof removeSavedForLater === 'function' && (
                          <button
                            type="button"
                            onClick={() => removeSavedForLater(saved.productId)}
                            aria-label={`Remove saved ${saved.name}`}
                            className="rounded-full p-1 text-slate-400 hover:text-rose-600 cursor-pointer"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    </li>
                  )
                })}
              </ul>
            </div>
          )}
        </div>

        {cart.length > 0 && (
          <div className="border-t border-slate-200 bg-slate-50/70 px-6 py-5 dark:border-slate-800 dark:bg-slate-950/60">
            <div className="flex items-center justify-between text-sm">
              <span className="text-slate-600 dark:text-slate-400">Subtotal (incl. GST)</span>
              <span className="font-display text-lg font-bold text-slate-900 dark:text-white tabular-nums">
                {formatCurrency(cartSubtotal)}
              </span>
            </div>
            <div className="mt-1 flex items-center justify-between text-[11px] text-slate-500 dark:text-slate-400">
              <span>Estimated 18% GST included</span>
              <span className="tabular-nums font-medium">{formatCurrency(cartSubtotal - cartSubtotal / 1.18)}</span>
            </div>
            <p className="mt-2 rounded-xl border border-blue-200/70 bg-blue-50/70 px-3 py-1.5 text-[11px] font-medium text-blue-700 dark:border-blue-800/60 dark:bg-blue-950/40 dark:text-blue-300">
              Tip: Apply coupon codes (e.g. WELCOME10) &amp; choose Razorpay INR at checkout.
            </p>
            <div className="mt-3.5 flex items-center gap-2">
              <Link
                to="/cart"
                onClick={() => setCartOpen(false)}
                className="flex flex-1 items-center justify-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-blue-600 dark:bg-blue-600 dark:hover:bg-blue-500"
              >
                Proceed to Checkout
                <ArrowRight className="h-4 w-4" />
              </Link>
              {typeof clearCart === 'function' && (
                confirmClear ? (
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      onClick={() => {
                        clearCart()
                        setConfirmClear(false)
                      }}
                      className="rounded-full bg-rose-600 px-3 py-2 text-[11px] font-semibold text-white hover:bg-rose-700 cursor-pointer"
                    >
                      Confirm
                    </button>
                    <button
                      type="button"
                      onClick={() => setConfirmClear(false)}
                      className="rounded-full border border-slate-300 px-2.5 py-2 text-[11px] font-medium text-slate-600 dark:border-slate-700 dark:text-slate-300 cursor-pointer"
                    >
                      Keep
                    </button>
                  </div>
                ) : (
                  <button
                    type="button"
                    onClick={() => setConfirmClear(true)}
                    aria-label="Clear shopping cart"
                    className="rounded-full border border-slate-200 px-3 py-2.5 text-xs font-semibold text-slate-500 hover:border-rose-300 hover:text-rose-600 dark:border-slate-700 dark:text-slate-400 cursor-pointer"
                  >
                    Clear
                  </button>
                )
              )}
            </div>
          </div>
        )}
      </aside>
    </div>
  )
}
