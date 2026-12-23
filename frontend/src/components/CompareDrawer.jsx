import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { Scale, X, Trash2, ShoppingBag, Sparkles, Star } from 'lucide-react'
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

export default function CompareDrawer() {
  const store = useStore()
  const items = store.compareProducts || []
  const open = Boolean(store.compareOpen)
  const setOpen = store.setCompareOpen || (() => {})
  const toggleCompare = store.toggleCompare || (() => {})
  const clearCompare = store.clearCompare || (() => {})
  const addToCart = store.addToCart || (() => {})

  const [diffOnly, setDiffOnly] = useState(false)

  const parsedByProduct = useMemo(() => {
    const map = new Map()
    items.forEach((p) => {
      map.set(p.id, Object.fromEntries(parseSpecifications(p.specifications)))
    })
    return map
  }, [items])

  const specRows = useMemo(() => {
    const keys = []
    const seen = new Set()
    items.forEach((p) => {
      const entries = parseSpecifications(p.specifications)
      entries.forEach(([k]) => {
        if (!seen.has(k)) {
          seen.add(k)
          keys.push(k)
        }
      })
    })
    return keys
  }, [items])

  const minPriceId = useMemo(() => {
    if (items.length < 2) return null
    let best = items[0]
    items.forEach((p) => {
      if (getEffectivePrice(p) < getEffectivePrice(best)) best = p
    })
    return best.id
  }, [items])

  if (items.length === 0) return null

  const staticRows = [
    {
      label: 'Brand',
      getValue: (p) => p.brand || '—',
    },
    {
      label: 'Category',
      getValue: (p) => p.subcategoryName || p.categoryName || '—',
    },
    {
      label: 'Offer Price',
      getValue: (p) => formatCurrency(getEffectivePrice(p)),
    },
    {
      label: 'Discount',
      getValue: (p) => (getDiscountPercent(p) > 0 ? `${getDiscountPercent(p)}% OFF` : 'List Price'),
    },
    {
      label: 'Rating',
      getValue: (p) =>
        Number(p.reviewCount) > 0
          ? `${Number(p.averageRating).toFixed(1)}★ (${p.reviewCount})`
          : 'No reviews yet',
    },
    {
      label: 'Availability',
      getValue: (p) => getStockMeta(p.availableQuantity, p.lowStockThreshold).label,
    },
  ]

  function rowHasDifference(values) {
    return new Set(values.map((v) => String(v || '—').trim().toLowerCase())).size > 1
  }

  return (
    <>
      {/* Floating Compare Dock */}
      {!open && (
        <div className="fixed bottom-4 left-1/2 z-40 w-[calc(100%-1.5rem)] max-w-2xl -translate-x-1/2 animate-slide-up">
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white/95 px-4 py-2.5 shadow-xl backdrop-blur-md dark:border-slate-700 dark:bg-slate-900/95">
            <div className="flex items-center gap-2 min-w-0">
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-blue-600 text-white">
                <Scale className="h-4 w-4" />
              </span>
              <div className="flex -space-x-2">
                {items.map((p) => (
                  <img
                    key={p.id}
                    src={getProductImage(p)}
                    onError={(e) => handleProductImageError(e, p, (x) => getCategoryImage(x.subcategoryName || x.categoryName, x.categoryName))}
                    alt={p.name}
                    title={p.name}
                    className="h-8 w-8 rounded-lg border-2 border-white bg-[#F4F5F7] object-contain dark:border-slate-900 dark:bg-slate-800"
                  />
                ))}
              </div>
              <span className="text-xs font-semibold text-slate-800 dark:text-slate-100 truncate">
                Compare ({items.length}/4)
              </span>
            </div>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setOpen(true)}
                className="rounded-full bg-slate-900 px-4 py-1.5 text-xs font-semibold text-white transition hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
              >
                Compare Specs
              </button>
              <button
                type="button"
                onClick={clearCompare}
                aria-label="Clear compare list"
                className="rounded-full border border-slate-200 p-1.5 text-slate-500 hover:text-rose-600 dark:border-slate-700 dark:text-slate-400 cursor-pointer"
              >
                <Trash2 className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Side-by-Side Comparison Studio Modal */}
      {open && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-3 sm:p-6 backdrop-blur-xs"
          onClick={() => setOpen(false)}
        >
          <div
            role="dialog"
            aria-label="Side-by-Side Hardware Comparison"
            onClick={(e) => e.stopPropagation()}
            className="flex max-h-[90vh] w-full max-w-6xl flex-col overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-2xl dark:border-slate-700 dark:bg-slate-900 animate-slide-up"
          >
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 px-5 py-4 dark:border-slate-800">
              <div className="flex items-center gap-2.5">
                <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-600 text-white">
                  <Scale className="h-4 w-4" />
                </span>
                <div>
                  <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                    Side-by-Side Hardware Comparison
                  </h2>
                  <p className="text-xs text-slate-500 dark:text-slate-400">
                    Comparing {items.length} products across pricing, live stock, and parsed specs
                  </p>
                </div>
              </div>

              <div className="flex items-center gap-2.5">
                <label className="inline-flex items-center gap-2 rounded-full border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 dark:border-slate-700 dark:text-slate-300 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={diffOnly}
                    onChange={(e) => setDiffOnly(e.target.checked)}
                    className="rounded text-blue-600"
                  />
                  Highlight differences only
                </label>
                <button
                  type="button"
                  onClick={clearCompare}
                  className="rounded-full border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-600 hover:text-rose-600 dark:border-slate-700 dark:text-slate-300 cursor-pointer"
                >
                  Clear All
                </button>
                <button
                  type="button"
                  onClick={() => setOpen(false)}
                  aria-label="Close comparison"
                  className="rounded-full p-1.5 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                >
                  <X className="h-5 w-5" />
                </button>
              </div>
            </div>

            <div className="flex-1 overflow-auto p-5">
              <table className="w-full min-w-[640px] border-collapse text-left text-xs">
                <thead>
                  <tr className="border-b border-slate-200 dark:border-slate-800">
                    <th className="w-40 py-3 pr-4 align-top font-semibold uppercase tracking-wider text-slate-400">
                      Specification
                    </th>
                    {items.map((p) => (
                      <th key={p.id} className="min-w-[180px] px-3 pb-4 align-top">
                        <div className="relative rounded-2xl border border-slate-200 bg-slate-50/70 p-3 dark:border-slate-800 dark:bg-slate-950/50">
                          <button
                            type="button"
                            onClick={() => toggleCompare(p)}
                            aria-label={`Remove ${p.name} from comparison`}
                            className="absolute right-2 top-2 rounded-full bg-white p-1 text-slate-400 shadow-xs hover:text-rose-600 dark:bg-slate-800 cursor-pointer"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                          {p.id === minPriceId && (
                            <span className="mb-2 inline-flex items-center gap-1 rounded-full bg-emerald-600 px-2 py-0.5 text-[10px] font-bold text-white">
                              <Sparkles className="h-2.5 w-2.5" />
                              Best Value
                            </span>
                          )}
                          <Link to={`/products/${p.id}`} onClick={() => setOpen(false)}>
                            <img
                              src={getProductImage(p)}
                              onError={(e) => handleProductImageError(e, p, (x) => getCategoryImage(x.subcategoryName || x.categoryName, x.categoryName))}
                              alt={p.name}
                              className="mx-auto h-24 w-full object-contain"
                            />
                            <p className="mt-2 font-display text-sm font-bold text-slate-900 hover:text-blue-600 dark:text-white line-clamp-2">
                              {p.name}
                            </p>
                          </Link>
                          <div className="mt-2 flex items-center justify-between gap-2">
                            <span className="font-display text-base font-extrabold text-slate-900 dark:text-blue-300 tabular-nums">
                              {formatCurrency(getEffectivePrice(p))}
                            </span>
                            <button
                              type="button"
                              disabled={Number(p.availableQuantity) <= 0}
                              onClick={() => addToCart(p, 1)}
                              className="inline-flex items-center gap-1 rounded-full bg-slate-900 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
                            >
                              <ShoppingBag className="h-3 w-3" />
                              Add
                            </button>
                          </div>
                        </div>
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {staticRows.map((row) => {
                    const vals = items.map((p) => row.getValue(p))
                    const differs = rowHasDifference(vals)
                    if (diffOnly && !differs) return null
                    return (
                      <tr
                        key={row.label}
                        className={differs ? 'bg-blue-50/40 dark:bg-blue-950/20' : ''}
                      >
                        <td className="py-2.5 pr-4 font-semibold text-slate-600 dark:text-slate-400">
                          {row.label}
                        </td>
                        {vals.map((val, i) => (
                          <td key={items[i].id} className="px-3 py-2.5 font-medium text-slate-900 dark:text-slate-100">
                            {val}
                          </td>
                        ))}
                      </tr>
                    )
                  })}
                  {specRows.map((specKey) => {
                    const vals = items.map((p) => parsedByProduct.get(p.id)?.[specKey] || '—')
                    const differs = rowHasDifference(vals)
                    if (diffOnly && !differs) return null
                    return (
                      <tr
                        key={specKey}
                        className={differs ? 'bg-amber-50/50 dark:bg-amber-950/15' : ''}
                      >
                        <td className="py-2.5 pr-4 font-semibold text-slate-600 dark:text-slate-400">
                          {specKey}
                        </td>
                        {vals.map((val, i) => (
                          <td key={items[i].id} className="px-3 py-2.5 font-medium text-slate-900 dark:text-slate-100">
                            {val}
                          </td>
                        ))}
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </>
  )
}
