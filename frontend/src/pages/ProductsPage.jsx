import { useCallback, useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  Search,
  Sparkles,
  SlidersHorizontal,
  ChevronLeft,
  ChevronRight,
  Cpu,
  RotateCcw,
  X,
  LayoutGrid,
  List,
  Plus,
  Eye,
  Scale,
  Flame,
  Tag,
} from 'lucide-react'
import { api } from '../lib/api'
import { useStore } from '../context/StoreContext'
import ProductCard from '../components/ProductCard'
import { ProductSkeletonGrid, ErrorBanner, EmptyState } from '../components/States'
import {
  formatCurrency,
  getCategoryImage,
  getDiscountPercent,
  getEffectivePrice,
  getProductImage,
  getStockMeta,
} from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'

const PAGE_SIZE = 12

const AI_EXAMPLES = [
  'Laptops under ₹65000 in stock',
  'Gaming GPUs under ₹75000',
  'Mechanical keyboards under ₹8000',
  '4K monitors for coding',
]

export default function ProductsPage() {
  const store = useStore()
  const { categories, addToCart } = store
  const openQuickView = store.openQuickView
  const toggleCompare = store.toggleCompare
  const isCompared = store.isCompared
  const [searchParams, setSearchParams] = useSearchParams()

  const initialCategory = searchParams.get('category') || ''
  const initialSubcategory = searchParams.get('subcategory') || ''
  const initialBrand = searchParams.get('brand') || ''
  const initialFeatured = searchParams.get('featured') === 'true'
  const initialSort = searchParams.get('sort') || 'id_asc'
  const initialAi = searchParams.get('ai') || ''
  const initialMinPrice = searchParams.get('minPrice') || ''
  const initialMaxPrice = searchParams.get('maxPrice') || ''
  const initialStock = searchParams.get('stock') || ''
  const initialMinDiscount = Number(searchParams.get('minDiscount') || 0) || 0
  const initialNewOnly = searchParams.get('newOnly') === 'true'

  const [aiMode, setAiMode] = useState(Boolean(initialAi))
  const [search, setSearch] = useState(initialAi || searchParams.get('search') || '')
  const [category, setCategory] = useState(initialCategory)
  const [subcategory, setSubcategory] = useState(initialSubcategory)
  const [brand, setBrand] = useState(initialBrand)
  const [featuredOnly, setFeaturedOnly] = useState(initialFeatured)
  const [minPrice, setMinPrice] = useState(initialMinPrice)
  const [maxPrice, setMaxPrice] = useState(initialMaxPrice)
  const [stock, setStock] = useState(initialStock)
  const [minDiscount, setMinDiscount] = useState(initialMinDiscount)
  const [newOnly, setNewOnly] = useState(initialNewOnly)
  const [sort, setSort] = useState(initialSort)
  const [page, setPage] = useState(0)
  const [viewMode, setViewMode] = useState('grid')
  const allProducts = store.products || []

  const topCategories = categories.filter((c) => !c.parentId && Number(c.productCount ?? 1) > 0)
  const selectedTopCategory = topCategories.find(
    (c) => c.name.toLowerCase() === category.toLowerCase() || String(c.id) === String(category)
  )
  const visibleSubcategories = categories.filter(
    (c) =>
      c.parentId &&
      Number(c.productCount ?? 0) > 0 &&
      (!selectedTopCategory || c.parentId === selectedTopCategory.id)
  )

  const [items, setItems] = useState([])
  const [pageMeta, setPageMeta] = useState({ totalElements: 0, totalPages: 1, first: true, last: true })
  const [aiMeta, setAiMeta] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadCatalog = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      if (aiMode && search.trim()) {
        const res = await api.aiSearch(search.trim())
        setItems(res.products || [])
        setAiMeta(res)
        setPageMeta({
          totalElements: (res.products || []).length,
          totalPages: 1,
          first: true,
          last: true,
        })
      } else if ((minDiscount > 0 || newOnly) && allProducts.length > 0) {
        setAiMeta(null)
        const q = search.trim().toLowerCase()
        const b = brand.trim().toLowerCase()
        const minP = minPrice !== '' ? Number(minPrice) : null
        const maxP = maxPrice !== '' ? Number(maxPrice) : null
        let list = allProducts.filter((p) => {
          if (p.active === false) return false
          if (minDiscount > 0 && getDiscountPercent(p) < minDiscount) return false
          if (newOnly && !String(p.sku || '').toUpperCase().startsWith('VDS-')) return false
          if (category && String(p.categoryName || '').toLowerCase() !== category.toLowerCase()) return false
          if (subcategory && String(p.subcategoryName || '').toLowerCase() !== subcategory.toLowerCase()) return false
          if (b && !String(p.brand || '').toLowerCase().includes(b)) return false
          if (featuredOnly && !p.featured) return false
          const eff = getEffectivePrice(p)
          if (minP !== null && Number.isFinite(minP) && eff < minP) return false
          if (maxP !== null && Number.isFinite(maxP) && eff > maxP) return false
          const qty = Number(p.availableQuantity ?? 0)
          const low = Number(p.lowStockThreshold ?? 10)
          if (stock === 'in_stock' && qty <= 0) return false
          if (stock === 'low_stock' && !(qty > 0 && qty <= low)) return false
          if (stock === 'out_of_stock' && qty > 0) return false
          if (q) {
            const hay = `${p.name || ''} ${p.brand || ''} ${p.sku || ''} ${p.categoryName || ''} ${p.subcategoryName || ''}`.toLowerCase()
            if (!hay.includes(q)) return false
          }
          return true
        })
        if (sort === 'price_asc') {
          list.sort((a, b2) => getEffectivePrice(a) - getEffectivePrice(b2))
        } else if (sort === 'price_desc') {
          list.sort((a, b2) => getEffectivePrice(b2) - getEffectivePrice(a))
        } else if (sort === 'name_asc') {
          list.sort((a, b2) => String(a.name || '').localeCompare(String(b2.name || '')))
        } else if (sort === 'newest') {
          list.sort((a, b2) => Number(b2.id) - Number(a.id))
        } else if (sort === 'popular') {
          list.sort((a, b2) => Number(b2.salesCount || 0) - Number(a.salesCount || 0))
        } else if (sort === 'featured') {
          list.sort((a, b2) => Number(Boolean(b2.featured)) - Number(Boolean(a.featured)))
        } else if (minDiscount > 0) {
          list.sort((a, b2) => getDiscountPercent(b2) - getDiscountPercent(a))
        } else {
          list.sort((a, b2) => Number(b2.id) - Number(a.id))
        }
        const totalElements = list.length
        const totalPages = Math.max(1, Math.ceil(totalElements / PAGE_SIZE))
        const safePage = Math.min(page, totalPages - 1)
        setItems(list.slice(safePage * PAGE_SIZE, (safePage + 1) * PAGE_SIZE))
        setPageMeta({
          totalElements,
          totalPages,
          first: safePage <= 0,
          last: safePage >= totalPages - 1,
        })
      } else {
        setAiMeta(null)
        const res = await api.getProducts({
          search: search.trim() || undefined,
          category: category || undefined,
          subcategory: subcategory || undefined,
          brand: brand.trim() || undefined,
          featured: featuredOnly ? true : undefined,
          minPrice: minPrice || undefined,
          maxPrice: maxPrice || undefined,
          stock: stock || undefined,
          sort: sort || undefined,
          page,
          size: PAGE_SIZE,
        })
        if (Array.isArray(res)) {
          setItems(res)
          setPageMeta({ totalElements: res.length, totalPages: 1, first: true, last: true })
        } else {
          setItems(res?.content || [])
          setPageMeta({
            totalElements: res?.totalElements ?? 0,
            totalPages: Math.max(1, res?.totalPages ?? 1),
            first: res?.first ?? true,
            last: res?.last ?? true,
          })
        }
      }
    } catch (err) {
      setError(err.message || 'Unable to load catalog')
    } finally {
      setLoading(false)
    }
  }, [aiMode, search, category, subcategory, brand, featuredOnly, minPrice, maxPrice, stock, minDiscount, newOnly, sort, page, allProducts])

  useEffect(() => {
    const nextCat = searchParams.get('category') || ''
    const nextSub = searchParams.get('subcategory') || ''
    const nextBrand = searchParams.get('brand') || ''
    const nextFeatured = searchParams.get('featured') === 'true'
    const nextSort = searchParams.get('sort') || 'id_asc'
    const nextAi = searchParams.get('ai') || ''
    const nextSearch = searchParams.get('search') || ''
    if (nextAi) {
      setAiMode(true)
      setSearch(nextAi)
    } else {
      setAiMode(false)
      if (nextSearch !== search) setSearch(nextSearch)
    }
    setCategory(nextCat)
    setSubcategory(nextSub)
    setBrand(nextBrand)
    setFeaturedOnly(nextFeatured)
    setMinPrice(searchParams.get('minPrice') || '')
    setMaxPrice(searchParams.get('maxPrice') || '')
    setStock(searchParams.get('stock') || '')
    setMinDiscount(Number(searchParams.get('minDiscount') || 0) || 0)
    setNewOnly(searchParams.get('newOnly') === 'true')
    setSort(nextSort)
    setPage(0)
  }, [searchParams])

  useEffect(() => {
    loadCatalog()
  }, [loadCatalog])

  function handleSearchSubmit(e) {
    e.preventDefault()
    setPage(0)
    loadCatalog()
  }

  function resetFilters() {
    setAiMode(false)
    setSearch('')
    setCategory('')
    setSubcategory('')
    setBrand('')
    setFeaturedOnly(false)
    setMinPrice('')
    setMaxPrice('')
    setStock('')
    setMinDiscount(0)
    setNewOnly(false)
    setSort('id_asc')
    setPage(0)
    setSearchParams({})
  }

  const activeChips = [
    search.trim() && { key: 'search', label: `Search: "${search.trim()}"`, clear: () => { setSearch(''); setPage(0) } },
    category && { key: 'cat', label: `Category: ${category}`, clear: () => { setCategory(''); setSubcategory(''); setPage(0) } },
    subcategory && { key: 'sub', label: `Type: ${subcategory}`, clear: () => { setSubcategory(''); setPage(0) } },
    brand.trim() && { key: 'brand', label: `Brand: ${brand.trim()}`, clear: () => { setBrand(''); setPage(0) } },
    featuredOnly && { key: 'feat', label: 'Featured Only', clear: () => { setFeaturedOnly(false); setPage(0) } },
    minDiscount > 0 && { key: 'disc', label: `${minDiscount}%+ OFF Deals`, clear: () => { setMinDiscount(0); setPage(0) } },
    newOnly && { key: 'new', label: 'New Arrivals (VDS)', clear: () => { setNewOnly(false); setPage(0) } },
    (minPrice || maxPrice) && {
      key: 'price',
      label: `Price: ${minPrice ? `₹${minPrice}` : '₹0'} – ${maxPrice ? `₹${maxPrice}` : 'Any'}`,
      clear: () => { setMinPrice(''); setMaxPrice(''); setPage(0) },
    },
    stock && { key: 'stock', label: `Stock: ${stock.replace('_', ' ')}`, clear: () => { setStock(''); setPage(0) } },
  ].filter(Boolean)

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8 animate-fade-in">
      <div className="mb-7 flex flex-wrap items-end justify-between gap-4">
        <div>
          <span className="text-xs font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
            Live Inventory Catalog
          </span>
          <h1 className="mt-1 font-display text-3xl font-bold text-slate-900 dark:text-white">
            Explore Products
          </h1>
          <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
            Server-side filtering, sorting, pagination, quick-view specs, and AI Smart Search
          </p>
        </div>

        <div className="inline-flex w-full sm:w-auto rounded-full border border-slate-200 bg-white p-1 dark:border-slate-700 dark:bg-slate-900">
          <button
            type="button"
            onClick={() => {
              setAiMode(false)
              setPage(0)
            }}
            className={`inline-flex flex-1 sm:flex-initial justify-center items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-semibold whitespace-nowrap transition cursor-pointer ${
              !aiMode
                ? 'bg-slate-900 text-white dark:bg-blue-600'
                : 'text-slate-600 dark:text-slate-300'
            }`}
          >
            <SlidersHorizontal className="h-3.5 w-3.5" />
            Standard Filters
          </button>
          <button
            type="button"
            onClick={() => {
              setAiMode(true)
              setPage(0)
            }}
            className={`inline-flex flex-1 sm:flex-initial justify-center items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-semibold whitespace-nowrap transition cursor-pointer ${
              aiMode
                ? 'bg-blue-600 text-white'
                : 'text-slate-600 dark:text-slate-300'
            }`}
          >
            <Sparkles className="h-3.5 w-3.5" />
            AI Smart Search
          </button>
        </div>
      </div>

      <form
        onSubmit={handleSearchSubmit}
        className="mb-7 rounded-2xl border border-slate-200 bg-white p-4 sm:p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900"
      >
        <div className="flex flex-col sm:flex-row gap-3">
          <div className="relative flex-1 min-w-0">
            {aiMode ? (
              <Sparkles className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-blue-600" />
            ) : (
              <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            )}
            <input
              type="text"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value)
                setPage(0)
              }}
              placeholder={
                aiMode
                  ? 'Describe what you want, e.g. "laptops under ₹65000 in stock"...'
                  : 'Search by product name, brand, SKU, or category...'
              }
              className="w-full rounded-xl border border-slate-200 bg-slate-50 py-2.5 pl-10 pr-4 text-sm text-slate-900 focus:border-blue-500 focus:bg-white focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
          </div>

          <button
            type="submit"
            className="rounded-xl bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
          >
            {aiMode ? 'Ask AI Search' : 'Search'}
          </button>

          <button
            type="button"
            onClick={resetFilters}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-4 py-2.5 text-xs font-semibold text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800 cursor-pointer"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            Reset
          </button>
        </div>

        {aiMode && (
          <div className="mt-3 flex flex-wrap items-center gap-1.5 border-t border-slate-100 pt-3 dark:border-slate-800">
            <span className="text-[11px] font-semibold text-slate-400 mr-1">Try prompt:</span>
            {AI_EXAMPLES.map((ex) => (
              <button
                key={ex}
                type="button"
                onClick={() => {
                  setSearch(ex)
                  setPage(0)
                }}
                className="rounded-full border border-blue-200 bg-blue-50/70 px-2.5 py-1 text-[11px] font-medium text-blue-700 hover:bg-blue-100 dark:border-blue-800 dark:bg-blue-950/60 dark:text-blue-300 cursor-pointer"
              >
                {ex}
              </button>
            ))}
          </div>
        )}

        {!aiMode && (
          <div className="mt-4 space-y-4 border-t border-slate-100 pt-4 dark:border-slate-800">
            {topCategories.length > 0 && (
              <div className="flex flex-nowrap overflow-x-auto pb-1.5 sm:flex-wrap sm:overflow-visible sm:pb-0 items-center gap-2">
                <button
                  type="button"
                  onClick={() => {
                    setCategory('')
                    setSubcategory('')
                    setPage(0)
                  }}
                  className={`shrink-0 rounded-full px-3 py-1 text-xs font-semibold whitespace-nowrap transition cursor-pointer ${
                    !category
                      ? 'bg-slate-900 text-white dark:bg-blue-600'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300'
                  }`}
                >
                  All Categories
                </button>
                {topCategories.map((c) => (
                  <button
                    key={c.id || c.name}
                    type="button"
                    onClick={() => {
                      setCategory(c.name)
                      setSubcategory('')
                      setPage(0)
                    }}
                    className={`shrink-0 rounded-full px-3 py-1 text-xs font-semibold whitespace-nowrap transition cursor-pointer ${
                      category.toLowerCase() === c.name.toLowerCase()
                        ? 'bg-blue-600 text-white'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300'
                    }`}
                  >
                    {c.name}{c.productCount != null ? ` (${c.productCount})` : ''}
                  </button>
                ))}
              </div>
            )}

            {visibleSubcategories.length > 0 && selectedTopCategory && (
              <div className="flex flex-wrap items-center gap-2 rounded-xl bg-slate-50 px-3.5 py-2.5 dark:bg-slate-800/60">
                <span className="mr-1 text-[11px] font-semibold uppercase tracking-wide text-slate-600 dark:text-slate-400">
                  Subcategories:
                </span>
                <button
                  type="button"
                  onClick={() => {
                    setSubcategory('')
                    setPage(0)
                  }}
                  className={`rounded-full px-2.5 py-0.5 text-[11px] font-medium transition cursor-pointer ${
                    !subcategory
                      ? 'bg-slate-900 text-white dark:bg-blue-600'
                      : 'bg-white text-slate-600 hover:bg-slate-100 dark:bg-slate-900 dark:text-slate-300'
                  }`}
                >
                  All {selectedTopCategory.name}
                </button>
                {visibleSubcategories.map((sub) => (
                  <button
                    key={sub.id || sub.name}
                    type="button"
                    onClick={() => {
                      setSubcategory(sub.name)
                      setPage(0)
                    }}
                    className={`rounded-full px-2.5 py-0.5 text-[11px] font-medium transition cursor-pointer ${
                      subcategory.toLowerCase() === sub.name.toLowerCase()
                        ? 'bg-blue-600 text-white'
                        : 'bg-white text-slate-600 hover:bg-slate-100 dark:bg-slate-900 dark:text-slate-300'
                    }`}
                  >
                    {sub.name} ({sub.productCount})
                  </button>
                ))}
              </div>
            )}

            <div className="flex flex-wrap items-center gap-2 pt-1">
              <span className="mr-1 text-[11px] font-semibold uppercase tracking-wide text-slate-600 dark:text-slate-400">
                Quick Picks:
              </span>
              {[20, 40].map((pct) => (
                <button
                  key={pct}
                  type="button"
                  onClick={() => {
                    setMinDiscount((cur) => (cur === pct ? 0 : pct))
                    setPage(0)
                  }}
                  className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-[11px] font-semibold transition cursor-pointer ${
                    minDiscount === pct
                      ? 'border-amber-500 bg-amber-500 text-slate-950'
                      : 'border-amber-200 bg-amber-50/70 text-amber-800 hover:bg-amber-100 dark:border-amber-900/60 dark:bg-amber-950/40 dark:text-amber-300'
                  }`}
                >
                  <Flame className="h-3 w-3" />
                  {pct}%+ OFF
                </button>
              ))}
              <button
                type="button"
                onClick={() => {
                  setNewOnly((v) => !v)
                  setPage(0)
                }}
                className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-[11px] font-semibold transition cursor-pointer ${
                  newOnly
                    ? 'border-emerald-600 bg-emerald-600 text-white'
                    : 'border-emerald-200 bg-emerald-50/70 text-emerald-800 hover:bg-emerald-100 dark:border-emerald-900/60 dark:bg-emerald-950/40 dark:text-emerald-300'
                }`}
              >
                <Tag className="h-3 w-3" />
                New Arrivals
              </button>
              <button
                type="button"
                onClick={() => {
                  setStock((cur) => (cur === 'in_stock' ? '' : 'in_stock'))
                  setPage(0)
                }}
                className={`rounded-full border px-2.5 py-1 text-[11px] font-semibold transition cursor-pointer ${
                  stock === 'in_stock'
                    ? 'border-slate-900 bg-slate-900 text-white dark:bg-blue-600'
                    : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300'
                }`}
              >
                In Stock Only
              </button>
              <button
                type="button"
                onClick={() => {
                  setFeaturedOnly((v) => !v)
                  setPage(0)
                }}
                className={`rounded-full border px-2.5 py-1 text-[11px] font-semibold transition cursor-pointer ${
                  featuredOnly
                    ? 'border-blue-600 bg-blue-600 text-white'
                    : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300'
                }`}
              >
                Featured
              </button>
            </div>

            <div className="grid grid-cols-1 gap-3 sm:gap-3.5 sm:grid-cols-2 lg:grid-cols-12">
              <select
                value={category}
                onChange={(e) => {
                  setCategory(e.target.value)
                  setSubcategory('')
                  setPage(0)
                }}
                aria-label="Filter by category"
                className="lg:col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-medium dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              >
                <option value="">All Categories</option>
                {topCategories.map((c) => (
                  <option key={c.id || c.name} value={c.name}>
                    {c.name}{c.productCount != null ? ` (${c.productCount})` : ''}
                  </option>
                ))}
              </select>

              <select
                value={subcategory}
                onChange={(e) => {
                  const val = e.target.value
                  const parentHint = e.target.selectedOptions?.[0]?.dataset?.parent
                  setSubcategory(val)
                  if (val && !category) {
                    if (parentHint) {
                      setCategory(parentHint)
                    } else {
                      const matched = categories.find((c) => c.parentId && c.name === val) || categories.find((c) => c.name === val)
                      if (matched?.parentName) setCategory(matched.parentName)
                    }
                  }
                  setPage(0)
                }}
                aria-label="Filter by subcategory"
                className="lg:col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-medium dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              >
                <option value="">All Subcategories</option>
                {visibleSubcategories.map((c) => {
                  const hasDupName = !category && visibleSubcategories.filter((x) => x.name.toLowerCase() === c.name.toLowerCase()).length > 1
                  return (
                    <option key={c.id || c.name} value={c.name} data-parent={c.parentName || ''}>
                      {c.name}{hasDupName && c.parentName ? ` — ${c.parentName}` : ''}{c.productCount != null ? ` (${c.productCount})` : ''}
                    </option>
                  )
                })}
              </select>

              <input
                type="text"
                value={brand}
                onChange={(e) => {
                  setBrand(e.target.value)
                  setPage(0)
                }}
                placeholder="Brand (Dell, ASUS...)"
                aria-label="Filter by brand"
                className="lg:col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />

              <input
                type="number"
                min="0"
                step="1"
                value={minPrice}
                onChange={(e) => {
                  setMinPrice(e.target.value)
                  setPage(0)
                }}
                placeholder="Min ₹"
                aria-label="Minimum price"
                className="lg:col-span-1 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />

              <input
                type="number"
                min="0"
                step="1"
                value={maxPrice}
                onChange={(e) => {
                  setMaxPrice(e.target.value)
                  setPage(0)
                }}
                placeholder="Max ₹"
                aria-label="Maximum price"
                className="lg:col-span-1 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />

              <select
                value={stock}
                onChange={(e) => {
                  setStock(e.target.value)
                  setPage(0)
                }}
                aria-label="Stock filter"
                className="lg:col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-medium dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              >
                <option value="">All Stock States</option>
                <option value="in_stock">In Stock</option>
                <option value="low_stock">Low Stock</option>
                <option value="out_of_stock">Out of Stock</option>
              </select>

              <select
                value={sort}
                onChange={(e) => {
                  setSort(e.target.value)
                  setPage(0)
                }}
                aria-label="Sort products"
                className="lg:col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-medium dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              >
                <option value="featured">Featured First</option>
                <option value="relevance">Best Match (FTS Relevance)</option>
                <option value="popular">Popularity (Best Sellers)</option>
                <option value="id_asc">Catalog Order</option>
                <option value="price_asc">Price: Low to High</option>
                <option value="price_desc">Price: High to Low</option>
                <option value="name_asc">Name: A to Z</option>
                <option value="newest">Newest Added</option>
              </select>
            </div>
          </div>
        )}

        {aiMeta && (
          <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3 text-xs dark:border-slate-800">
            <span className="inline-flex items-center gap-1 rounded-full bg-blue-50 px-2.5 py-1 font-semibold text-blue-700 dark:bg-blue-950/60 dark:text-blue-300">
              <Cpu className="h-3.5 w-3.5" />
              {aiMeta.mode === 'gemini' ? 'Gemini AI' : 'Local AI Parser'}
            </span>
            <span className="text-slate-600 dark:text-slate-300">{aiMeta.parsedSummary}</span>
            {aiMeta.detectedCategory && (
              <span className="rounded-full bg-slate-100 px-2 py-0.5 font-medium text-slate-700 dark:bg-slate-800 dark:text-slate-200">
                Category: {aiMeta.detectedCategory}
              </span>
            )}
            {aiMeta.detectedMaxBudget != null && (
              <span className="rounded-full bg-emerald-50 px-2 py-0.5 font-medium text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                Max: ₹{aiMeta.detectedMaxBudget}
              </span>
            )}
          </div>
        )}
      </form>

      {activeChips.length > 0 && (
        <div className="mb-5 flex flex-wrap items-center gap-2">
          {activeChips.map((chip) => (
            <button
              key={chip.key}
              type="button"
              onClick={chip.clear}
              className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50/70 px-2.5 py-1 text-[11px] font-semibold text-blue-700 hover:bg-blue-100 dark:border-blue-800 dark:bg-blue-950/60 dark:text-blue-300 cursor-pointer"
            >
              {chip.label}
              <X className="h-3 w-3" />
            </button>
          ))}
        </div>
      )}

      {loading ? (
        <ProductSkeletonGrid count={8} />
      ) : error ? (
        <ErrorBanner message={error} onRetry={loadCatalog} />
      ) : items.length === 0 ? (
        <EmptyState
          title="No products matched your criteria"
          description="Try clearing filters or broadening your budget/search phrase."
          action={
            <button
              type="button"
              onClick={resetFilters}
              className="rounded-full bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white dark:bg-blue-600 cursor-pointer"
            >
              Reset All Filters
            </button>
          }
        />
      ) : (
        <>
          <div className="mb-5 flex items-center justify-between gap-3 text-xs text-slate-500 dark:text-slate-400">
            <span>
              Showing <strong className="text-slate-800 dark:text-white">{items.length}</strong> of{' '}
              <strong className="text-slate-800 dark:text-white">{pageMeta.totalElements}</strong> items
            </span>
            <div className="hidden sm:inline-flex items-center rounded-lg border border-slate-200 bg-white p-0.5 dark:border-slate-700 dark:bg-slate-900">
              <button
                type="button"
                onClick={() => setViewMode('grid')}
                aria-label="Grid view"
                className={`rounded-md p-1.5 cursor-pointer ${viewMode === 'grid' ? 'bg-slate-900 text-white dark:bg-blue-600' : 'text-slate-500'}`}
              >
                <LayoutGrid className="h-3.5 w-3.5" />
              </button>
              <button
                type="button"
                onClick={() => setViewMode('list')}
                aria-label="List view"
                className={`rounded-md p-1.5 cursor-pointer ${viewMode === 'list' ? 'bg-slate-900 text-white dark:bg-blue-600' : 'text-slate-500'}`}
              >
                <List className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>

          {viewMode === 'list' ? (
            <div className="space-y-4">
              {items.map((product) => {
                const st = getStockMeta(product.availableQuantity, product.lowStockThreshold)
                const oos = Number(product.availableQuantity) <= 0
                const compared = typeof isCompared === 'function' ? isCompared(product.id) : false
                return (
                  <div
                    key={product.id}
                    className="flex flex-col sm:flex-row sm:items-center gap-4 sm:gap-5 rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 transition hover:border-blue-300 dark:border-slate-800 dark:bg-slate-900"
                  >
                    <Link
                      to={`/products/${product.id}`}
                      className="flex h-24 w-28 shrink-0 items-center justify-center rounded-xl bg-[#F4F5F7] p-2 dark:bg-slate-800"
                    >
                      <img
                        src={getProductImage(product)}
                        onError={(e) => handleProductImageError(e, product, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
                        alt={product.name}
                        className="max-h-full w-full object-contain"
                      />
                    </Link>
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-1.5 text-[11px]">
                        {product.brand && <span className="font-bold text-blue-600 dark:text-blue-400">{product.brand}</span>}
                        <span className="text-slate-400">· {product.subcategoryName || product.categoryName}</span>
                        <span className={`ml-auto sm:ml-2 rounded-full border px-2 py-0.5 text-[10px] font-medium ${st.badgeClass}`}>
                          {st.shortLabel}
                        </span>
                      </div>
                      <Link
                        to={`/products/${product.id}`}
                        className="mt-1 block font-display text-base font-bold text-slate-900 hover:text-blue-600 dark:text-white"
                      >
                        {product.name}
                      </Link>
                      <p className="mt-1 text-xs text-slate-500 dark:text-slate-400 line-clamp-1">
                        {product.description}
                      </p>
                    </div>
                    <div className="flex sm:flex-col sm:items-end justify-between gap-2 shrink-0">
                      <div className="text-right">
                        <span className="font-display text-lg font-extrabold text-slate-900 dark:text-white tabular-nums">
                          {formatCurrency(getEffectivePrice(product))}
                        </span>
                        {getDiscountPercent(product) > 0 && (
                          <span className="ml-1.5 text-xs text-emerald-600 font-bold">
                            -{getDiscountPercent(product)}%
                          </span>
                        )}
                      </div>
                      <div className="flex items-center gap-1.5">
                        {typeof openQuickView === 'function' && (
                          <button
                            type="button"
                            onClick={() => openQuickView(product)}
                            className="rounded-full border border-slate-200 p-2 text-slate-600 hover:text-blue-600 dark:border-slate-700 dark:text-slate-300 cursor-pointer"
                            aria-label={`Quick view ${product.name}`}
                          >
                            <Eye className="h-3.5 w-3.5" />
                          </button>
                        )}
                        {typeof toggleCompare === 'function' && (
                          <button
                            type="button"
                            onClick={() => toggleCompare(product)}
                            className={`rounded-full border p-2 cursor-pointer ${compared ? 'border-blue-500 bg-blue-600 text-white' : 'border-slate-200 text-slate-600 dark:border-slate-700 dark:text-slate-300'}`}
                            aria-label={`Compare ${product.name}`}
                          >
                            <Scale className="h-3.5 w-3.5" />
                          </button>
                        )}
                        <button
                          type="button"
                          disabled={oos}
                          onClick={() => addToCart(product, 1)}
                          className="inline-flex items-center gap-1 rounded-full bg-slate-900 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
                        >
                          <Plus className="h-3.5 w-3.5" />
                          {oos ? 'Unavailable' : 'Add'}
                        </button>
                      </div>
                    </div>
                  </div>
                )
              })}
            </div>
          ) : (
            <div className="grid grid-cols-1 gap-5 sm:gap-6 sm:grid-cols-2 lg:grid-cols-4">
              {items.map((product) => (
                <ProductCard key={product.id} product={product} />
              ))}
            </div>
          )}

          {!aiMode && pageMeta.totalPages > 1 && (
            <div className="mt-10 flex items-center justify-center gap-3">
              <button
                type="button"
                disabled={pageMeta.first}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="inline-flex items-center gap-1 rounded-full border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-700 disabled:opacity-40 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 cursor-pointer"
              >
                <ChevronLeft className="h-4 w-4" />
                Previous
              </button>
              <span className="text-xs font-semibold text-slate-600 dark:text-slate-300 tabular-nums">
                Page {page + 1} of {pageMeta.totalPages}
              </span>
              <button
                type="button"
                disabled={pageMeta.last}
                onClick={() => setPage((p) => p + 1)}
                className="inline-flex items-center gap-1 rounded-full border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-700 disabled:opacity-40 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 cursor-pointer"
              >
                Next
                <ChevronRight className="h-4 w-4" />
              </button>
            </div>
          )}
        </>
      )}
    </div>
  )
}
