import { Link } from 'react-router-dom'
import { X, Minus, Plus, Trash2, ShoppingBag, ArrowRight } from 'lucide-react'
import { useStore } from '../context/StoreContext'
import { formatCurrency, getCategoryImage, getEffectivePrice, getProductImage } from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'

export default function CartDrawer() {
  const {
    cart,
    cartOpen,
    setCartOpen,
    cartSubtotal,
    cartCount,
    products,
    updateCartQuantity,
    removeFromCart,
  } = useStore()

  if (!cartOpen) return null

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

        <div className="flex-1 overflow-y-auto px-6 py-4">
          {cart.length === 0 ? (
            <div className="flex h-full flex-col items-center justify-center text-center">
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
                    </div>
                  </li>
                )
              })}
            </ul>
          )}
        </div>

        {cart.length > 0 && (
          <div className="border-t border-slate-200 bg-slate-50/70 px-6 py-5 dark:border-slate-800 dark:bg-slate-950/60">
            <div className="flex items-center justify-between text-sm">
              <span className="text-slate-600 dark:text-slate-400">Subtotal</span>
              <span className="font-display text-lg font-bold text-slate-900 dark:text-white tabular-nums">
                {formatCurrency(cartSubtotal)}
              </span>
            </div>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Coupons and payment options available at checkout.
            </p>
            <Link
              to="/cart"
              onClick={() => setCartOpen(false)}
              className="mt-4 flex w-full items-center justify-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-blue-600 dark:bg-blue-600 dark:hover:bg-blue-500"
            >
              Proceed to Checkout
              <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
        )}
      </aside>
    </div>
  )
}
