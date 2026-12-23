import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  Search,
  Sparkles,
  ArrowRight,
  Layers,
  ShoppingBag,
  Heart,
  Package,
  Shield,
  Scale,
  X,
  CornerDownLeft,
  Tag,
  Flame,
} from 'lucide-react'
import { useStore } from '../context/StoreContext'
import { useAuth } from '../context/AuthContext'
import { formatCurrency, getEffectivePrice, getProductImage, getCategoryImage } from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'

export default function CommandPalette() {
  const store = useStore()
  const { isAuthenticated, isAdmin } = useAuth()
  const navigate = useNavigate()
  const inputRef = useRef(null)

  const open = Boolean(store.commandOpen)
  const setOpen = store.setCommandOpen || (() => {})
  const products = store.products || []
  const categories = store.categories || []

  const [query, setQuery] = useState('')
  const [activeIndex, setActiveIndex] = useState(0)

  useEffect(() => {
    function onKeyDown(e) {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setOpen(!open)
      } else if (e.key === 'Escape' && open) {
        setOpen(false)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open, setOpen])

  useEffect(() => {
    if (open) {
      setQuery('')
      setActiveIndex(0)
      setTimeout(() => inputRef.current?.focus(), 20)
    }
  }, [open])

  const quickActions = useMemo(() => {
    const base = [
      { id: 'act-catalog', label: 'Browse Full Hardware Catalog', subtitle: 'Filter by category, brand, specs & stock', to: '/products', icon: Layers },
      { id: 'act-deals', label: 'Daily Flash Deals & Savings', subtitle: 'In-stock products with 25%+ instant discount', to: '/products?minDiscount=25', icon: Flame },
      { id: 'act-new', label: 'Fresh Stock & New Arrivals', subtitle: 'Latest added mobile accessories & smart gadgets', to: '/products?newOnly=true', icon: Tag },
      { id: 'act-cart', label: 'Open Cart & Checkout', subtitle: 'Coupons, Razorpay INR Test Mode & GST billing', to: '/cart', icon: ShoppingBag },
    ]
    if ((store.compareProducts || []).length > 0) {
      base.push({
        id: 'act-compare',
        label: `Open Spec Comparison (${store.compareProducts.length} items)`,
        subtitle: 'Side-by-side price & technical specification matrix',
        action: () => store.setCompareOpen?.(true),
        icon: Scale,
      })
    }
    if (isAuthenticated) {
      base.push(
        { id: 'act-orders', label: 'Account, Orders & GST Invoices', subtitle: 'Track shipments, refunds & download PDFs', to: '/account', icon: Package },
        { id: 'act-wish', label: 'Saved Wishlist', subtitle: 'Revisit saved hardware', to: '/wishlist', icon: Heart }
      )
    }
    if (isAdmin) {
      base.push({ id: 'act-admin', label: 'V DigitaL SpacE Command Center', subtitle: 'Analytics, AI insights, products & refunds', to: '/admin', icon: Shield })
    }
    return base
  }, [isAuthenticated, isAdmin, store])

  const results = useMemo(() => {
    const q = query.trim().toLowerCase()
    if (!q) {
      return quickActions.map((a) => ({ type: 'action', ...a }))
    }

    const matchedProducts = products
      .filter(
        (p) =>
          p.name?.toLowerCase().includes(q) ||
          p.brand?.toLowerCase().includes(q) ||
          p.sku?.toLowerCase().includes(q) ||
          p.categoryName?.toLowerCase().includes(q) ||
          p.subcategoryName?.toLowerCase().includes(q)
      )
      .slice(0, 6)
      .map((p) => ({
        type: 'product',
        id: `prod-${p.id}`,
        label: p.name,
        subtitle: `${p.brand ? `${p.brand} · ` : ''}${p.categoryName} · ${p.sku || `#${p.id}`}`,
        price: formatCurrency(getEffectivePrice(p)),
        product: p,
        to: `/products/${p.id}`,
      }))

    const matchedCats = categories
      .filter((c) => c.name?.toLowerCase().includes(q))
      .slice(0, 3)
      .map((c) => ({
        type: 'category',
        id: `cat-${c.id || c.name}`,
        label: `Category: ${c.name}`,
        subtitle: c.parentName ? `Inside ${c.parentName}` : 'Top-level category',
        to: c.parentName
          ? `/products?category=${encodeURIComponent(c.parentName)}&subcategory=${encodeURIComponent(c.name)}`
          : `/products?category=${encodeURIComponent(c.name)}`,
      }))

    const matchedActions = quickActions
      .filter((a) => a.label.toLowerCase().includes(q) || a.subtitle.toLowerCase().includes(q))
      .map((a) => ({ type: 'action', ...a }))

    const aiOption = {
      type: 'ai',
      id: 'ai-jump',
      label: `Search with AI: "${query.trim()}"`,
      subtitle: 'Run Natural-Language AI hardware search across live stock',
      to: `/products?ai=${encodeURIComponent(query.trim())}`,
    }

    return [...matchedProducts, ...matchedCats, ...matchedActions, aiOption]
  }, [query, products, categories, quickActions])

  useEffect(() => {
    setActiveIndex(0)
  }, [query])

  if (!open) return null

  function executeItem(item) {
    if (!item) return
    setOpen(false)
    if (item.action) {
      item.action()
      return
    }
    if (item.to) {
      navigate(item.to)
    }
  }

  function handleKeyDown(e) {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setActiveIndex((idx) => (results.length ? (idx + 1) % results.length : 0))
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      setActiveIndex((idx) => (results.length ? (idx - 1 + results.length) % results.length : 0))
    } else if (e.key === 'Enter' && results[activeIndex]) {
      e.preventDefault()
      executeItem(results[activeIndex])
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center bg-slate-950/55 px-4 pt-16 sm:pt-24 backdrop-blur-xs"
      onClick={() => setOpen(false)}
    >
      <div
        role="dialog"
        aria-label="V DigitaL SpacE Quick Command Search"
        onClick={(e) => e.stopPropagation()}
        onKeyDown={handleKeyDown}
        className="w-full max-w-2xl overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-2xl dark:border-slate-700 dark:bg-slate-900 animate-slide-up"
      >
        <div className="flex items-center gap-3 border-b border-slate-200 px-4 py-3.5 dark:border-slate-800">
          <Search className="h-4 w-4 shrink-0 text-blue-600 dark:text-blue-400" />
          <input
            ref={inputRef}
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search products, brands, SKUs, categories, or jump anywhere..."
            className="flex-1 bg-transparent text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none dark:text-white"
          />
          <kbd className="hidden sm:inline-flex rounded-md border border-slate-200 bg-slate-50 px-1.5 py-0.5 text-[10px] font-semibold text-slate-500 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-400">
            ESC
          </kbd>
          <button
            type="button"
            onClick={() => setOpen(false)}
            aria-label="Close command palette"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700 dark:hover:bg-slate-800 dark:hover:text-white cursor-pointer"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="max-h-[60vh] overflow-y-auto p-2">
          {results.map((item, idx) => {
            const active = idx === activeIndex
            const Icon = item.icon || (item.type === 'ai' ? Sparkles : ArrowRight)
            return (
              <button
                key={item.id}
                type="button"
                onMouseEnter={() => setActiveIndex(idx)}
                onClick={() => executeItem(item)}
                className={`flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left transition cursor-pointer ${
                  active
                    ? 'bg-blue-50 text-slate-900 dark:bg-blue-950/60 dark:text-white'
                    : 'text-slate-700 hover:bg-slate-50 dark:text-slate-300 dark:hover:bg-slate-800/60'
                }`}
              >
                {item.type === 'product' ? (
                  <img
                    src={getProductImage(item.product)}
                    onError={(e) => handleProductImageError(e, item.product, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
                    alt={item.label}
                    className="h-10 w-10 shrink-0 rounded-lg border border-slate-200 bg-[#F4F5F7] p-0.5 object-contain dark:border-slate-700 dark:bg-slate-800"
                  />
                ) : (
                  <span
                    className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg ${
                      item.type === 'ai'
                        ? 'bg-blue-600 text-white'
                        : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300'
                    }`}
                  >
                    <Icon className="h-4 w-4" />
                  </span>
                )}

                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-semibold text-slate-900 dark:text-white">
                    {item.label}
                  </p>
                  <p className="truncate text-xs text-slate-500 dark:text-slate-400">
                    {item.subtitle}
                  </p>
                </div>

                {item.price && (
                  <span className="shrink-0 font-display text-sm font-bold text-slate-900 dark:text-blue-300 tabular-nums">
                    {item.price}
                  </span>
                )}
                {active && (
                  <CornerDownLeft className="h-3.5 w-3.5 shrink-0 text-blue-600 dark:text-blue-400" />
                )}
              </button>
            )
          })}
        </div>

        <div className="flex items-center justify-between border-t border-slate-100 bg-slate-50/70 px-4 py-2 text-[11px] text-slate-500 dark:border-slate-800 dark:bg-slate-950/60 dark:text-slate-400">
          <span>Use ↑ ↓ to navigate · Enter to select</span>
          <span>Live catalog index: {products.length} items</span>
        </div>
      </div>
    </div>
  )
}
