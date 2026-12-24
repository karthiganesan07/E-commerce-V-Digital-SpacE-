import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  ArrowRight,
  ShieldCheck,
  FileText,
  CreditCard,
  PackageCheck,
  Sparkles,
  Search,
  Zap,
  Scale,
  Eye,
  Plus,
  Clock,
  Tag,
  AlertTriangle,
  Boxes,
  Store,
  Flame,
  Truck,
  RotateCcw,
} from 'lucide-react'
import { useStore } from '../context/StoreContext'
import { useAuth } from '../context/AuthContext'
import { api } from '../lib/api'
import {
  formatCurrency,
  getCategoryImage,
  getDiscountPercent,
  getEffectivePrice,
  getProductImage,
  getStockMeta,
} from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'
import ProductCard from '../components/ProductCard'
import { ProductSkeletonGrid, ErrorBanner } from '../components/States'

const HIGHLIGHTS = [
  {
    icon: PackageCheck,
    title: 'Real-Time Live Stock',
    desc: 'Every checkout reserves live warehouse stock immediately and restores units automatically if payment fails.',
  },
  {
    icon: FileText,
    title: 'Instant GST Tax Invoices',
    desc: 'Download authoritative CGST/SGST or IGST tax invoices and verified refund credit notes as clean PDFs.',
  },
  {
    icon: CreditCard,
    title: 'Verified Razorpay INR Flow',
    desc: 'UPI, cards, and netbanking protected by server-side HMAC-SHA256 verification and idempotent retries.',
  },
  {
    icon: ShieldCheck,
    title: 'AI Hardware Discovery',
    desc: 'Natural-language budget search, spec comparisons, and daily verified flash deals across live stock.',
  },
]

function getTimeLeftToMidnightIST() {
  const now = new Date()
  const istOffsetMs = 5.5 * 60 * 60 * 1000
  const istNow = new Date(now.getTime() + istOffsetMs)
  const nextMidnightIst = new Date(istNow)
  nextMidnightIst.setUTCHours(24, 0, 0, 0)
  const diffSec = Math.max(0, Math.floor((nextMidnightIst.getTime() - istNow.getTime()) / 1000))
  const h = String(Math.floor(diffSec / 3600)).padStart(2, '0')
  const m = String(Math.floor((diffSec % 3600) / 60)).padStart(2, '0')
  const s = String(diffSec % 60).padStart(2, '0')
  return `${h}:${m}:${s}`
}

const AI_CHIPS = [
  'Laptops under ₹65000 in stock',
  '4K monitors for editing',
  'Mechanical keyboards under ₹8000',
  'NVMe SSD 1TB storage',
]

export default function HomePage() {
  const store = useStore()
  const { products, categories, productsLoading, productsError, refreshProducts, addToCart } = store
  const openQuickView = store.openQuickView
  const toggleCompare = store.toggleCompare
  const recentProducts = (store.recentProducts || []).slice(0, 4)
  const { isAuthenticated } = useAuth()
  const navigate = useNavigate()

  const [nlQuery, setNlQuery] = useState('')
  const [recs, setRecs] = useState([])
  const [recStrategy, setRecStrategy] = useState('')
  const [spotlightIdx, setSpotlightIdx] = useState(0)
  const [countdown, setCountdown] = useState(() => getTimeLeftToMidnightIST())

  useEffect(() => {
    const id = setInterval(() => setCountdown(getTimeLeftToMidnightIST()), 1000)
    return () => clearInterval(id)
  }, [])

  useEffect(() => {
    let active = true
    api.aiRecommendations()
      .then((res) => {
        if (active && Array.isArray(res?.products)) {
          setRecs(res.products)
          setRecStrategy(res.strategy || '')
        }
      })
      .catch(() => {})
    return () => {
      active = false
    }
  }, [isAuthenticated])

  const featuredList = useMemo(() => products.filter((p) => p.featured), [products])
  const featured = useMemo(
    () => (featuredList.length > 0 ? featuredList : products).slice(0, 8),
    [featuredList, products]
  )
  const spotlightPool = useMemo(() => {
    const inStockFeatured = featured.filter((p) => Number(p.availableQuantity) > 0)
    return (inStockFeatured.length > 0 ? inStockFeatured : featured).slice(0, 4)
  }, [featured])

  const spotlight = spotlightPool[spotlightIdx % Math.max(1, spotlightPool.length)] || null

  const discountedDeals = useMemo(
    () =>
      products
        .filter((p) => getDiscountPercent(p) > 0 && Number(p.availableQuantity) > 0)
        .sort((a, b) => getDiscountPercent(b) - getDiscountPercent(a))
        .slice(0, 4),
    [products]
  )

  const activeTopCategories = categories.filter((c) => !c.parentId && Number(c.productCount ?? 1) > 0)
  const subCountByParent = categories.reduce((acc, c) => {
    if (c.parentId) acc[c.parentId] = (acc[c.parentId] || 0) + 1
    return acc
  }, {})
  const totalUnits = products.reduce((sum, p) => sum + Number(p.availableQuantity || 0), 0)
  const lowStockCount = useMemo(
    () => products.filter((p) => Number(p.availableQuantity) > 0 && Number(p.availableQuantity) <= Number(p.lowStockThreshold ?? 10)).length,
    [products]
  )
  const newStockArrivals = useMemo(
    () =>
      [...products]
        .filter((p) => String(p.sku || '').toUpperCase().startsWith('VDS-') && Number(p.availableQuantity) > 0)
        .sort((a, b) => Number(b.id) - Number(a.id))
        .slice(0, 4),
    [products]
  )
  const topBrands = useMemo(() => {
    const map = new Map()
    products.forEach((p) => {
      const b = String(p.brand || '').trim()
      if (!b || b === 'DeskForge Studio') return
      const cur = map.get(b) || { name: b, skus: 0, units: 0 }
      cur.skus += 1
      cur.units += Number(p.availableQuantity || 0)
      map.set(b, cur)
    })
    return [...map.values()].sort((a, b) => b.skus - a.skus || b.units - a.units).slice(0, 12)
  }, [products])
  const budgetZones = useMemo(() => {
    const zones = [
      { label: 'Under ₹499', hint: 'Cables, Guards & Holders', min: 0, max: 499, to: '/products?maxPrice=499' },
      { label: '₹500 – ₹1,499', hint: 'Cases, Audio & Plugs', min: 500, max: 1499, to: '/products?minPrice=500&maxPrice=1499' },
      { label: '₹1,500 – ₹3,999', hint: 'Power Banks & Speakers', min: 1500, max: 3999, to: '/products?minPrice=1500&maxPrice=3999' },
      { label: '₹4,000 – ₹9,999', hint: 'Smartwatches & Hubs', min: 4000, max: 9999, to: '/products?minPrice=4000&maxPrice=9999' },
      { label: 'Flagship ₹10,000+', hint: 'Smart Rings, PCs & GPUs', min: 10000, max: Infinity, to: '/products?minPrice=10000' },
    ]
    return zones.map((z) => ({
      ...z,
      count: products.filter((p) => {
        const eff = getEffectivePrice(p)
        return eff >= z.min && eff <= z.max
      }).length,
    }))
  }, [products])

  function handleSmartSearch(e) {
    e.preventDefault()
    if (!nlQuery.trim()) {
      navigate('/products')
      return
    }
    navigate(`/products?ai=${encodeURIComponent(nlQuery.trim())}`)
  }

  return (
    <div className="animate-fade-in">
      {/* Studio Architectural Hero */}
      <section className="relative overflow-hidden border-b border-slate-200/70 bg-studio-grid dark:border-slate-800/80">
        <div className="pointer-events-none absolute -left-24 -top-24 h-72 w-72 rounded-full bg-blue-500/10 blur-3xl dark:bg-blue-500/15" />
        <div className="pointer-events-none absolute -right-24 bottom-0 h-80 w-80 rounded-full bg-indigo-500/10 blur-3xl dark:bg-indigo-500/15" />

        <div className="relative mx-auto max-w-7xl px-4 pt-10 pb-12 sm:px-6 sm:pt-12 sm:pb-14 lg:px-8 lg:py-16">
          <div className="grid items-center gap-8 lg:gap-12 lg:grid-cols-12">
            <div className="lg:col-span-6">
              <span className="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white/90 px-3.5 py-1.5 text-xs font-semibold text-slate-700 shadow-xs backdrop-blur-xs dark:border-slate-700 dark:bg-slate-900/90 dark:text-slate-200">
                <span className="h-2 w-2 rounded-full bg-emerald-500 animate-pulse" />
                {productsLoading
                  ? 'Syncing live inventory…'
                  : `${products.length} products · ${totalUnits} units in stock now`}
              </span>

              <h1 className="mt-5 font-display text-3xl font-extrabold tracking-tight text-slate-950 dark:text-white sm:text-5xl lg:text-[3.4rem] lg:leading-[1.06]">
                Precision hardware for modern{' '}
                <span className="bg-gradient-to-r from-blue-600 to-indigo-600 bg-clip-text text-transparent dark:from-blue-400 dark:to-indigo-400">
                  workspaces.
                </span>
              </h1>

              <p className="mt-5 max-w-xl text-base leading-relaxed text-slate-600 dark:text-slate-300">
                Explore laptops, gaming desktops, 4K monitors, PC components, networking, storage, and power backup — with instant spec comparison, GST invoicing, and AI hardware matching.
              </p>

              <form onSubmit={handleSmartSearch} className="mt-6 flex max-w-lg flex-col gap-2 sm:flex-row sm:items-center">
                <div className="relative flex-1 min-w-0">
                  <Sparkles className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-blue-600 dark:text-blue-400" />
                  <input
                    type="text"
                    value={nlQuery}
                    onChange={(e) => setNlQuery(e.target.value)}
                    placeholder='Try: "laptops under ₹65000 in stock"'
                    className="w-full rounded-full border border-slate-300 bg-white py-3 pl-10 pr-4 text-sm text-slate-900 shadow-sm focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-white"
                  />
                </div>
                <button
                  type="submit"
                  className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-full bg-blue-600 px-5 py-3 text-sm font-semibold text-white whitespace-nowrap shadow-sm transition hover:bg-blue-700 cursor-pointer"
                >
                  <Search className="h-4 w-4" />
                  AI Find
                </button>
              </form>

              <div className="mt-3 flex flex-wrap gap-1.5">
                {AI_CHIPS.map((chip) => (
                  <button
                    key={chip}
                    type="button"
                    onClick={() => navigate(`/products?ai=${encodeURIComponent(chip)}`)}
                    className="rounded-full border border-slate-200/80 bg-white/80 px-2.5 py-1 text-[11px] font-medium text-slate-600 transition hover:border-blue-300 hover:text-blue-700 dark:border-slate-700 dark:bg-slate-900/70 dark:text-slate-300 cursor-pointer"
                  >
                    {chip}
                  </button>
                ))}
              </div>

              <div className="mt-7 flex flex-wrap items-center gap-3">
                <Link
                  to="/products"
                  className="inline-flex items-center gap-2 rounded-full bg-slate-900 px-6 py-3 text-sm font-semibold text-white shadow-sm transition hover:bg-blue-600 dark:bg-white dark:text-slate-900 dark:hover:bg-blue-400"
                >
                  Shop Full Catalog
                  <ArrowRight className="h-4 w-4" />
                </Link>
                <Link
                  to="/products?minDiscount=25"
                  className="inline-flex items-center gap-2 rounded-full border border-amber-300 bg-amber-50/90 px-5 py-3 text-sm font-semibold text-amber-800 transition hover:bg-amber-100 dark:border-amber-800 dark:bg-amber-950/60 dark:text-amber-300"
                >
                  <Flame className="h-4 w-4" />
                  Today&apos;s Flash Deals
                </Link>
                <Link
                  to={isAuthenticated ? '/account' : '/login'}
                  className="inline-flex items-center gap-2 rounded-full border border-slate-300 bg-white px-5 py-3 text-sm font-semibold text-slate-800 transition hover:border-slate-400 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
                >
                  {isAuthenticated ? 'Account & Orders' : 'Sign in'}
                </Link>
              </div>
            </div>

            {/* Interactive Live Spotlight Showcase */}
            <div className="lg:col-span-6">
              {spotlight ? (
                <div className="overflow-hidden rounded-3xl border border-slate-200 bg-white/95 p-5 sm:p-7 shadow-xl backdrop-blur-xs dark:border-slate-800 dark:bg-slate-900/95">
                  <div className="flex items-center justify-between gap-2 pb-3.5 border-b border-slate-100 dark:border-slate-800">
                    <span className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-blue-600 dark:text-blue-400">
                      <Zap className="h-3.5 w-3.5" />
                      Studio Spotlight
                    </span>
                    <div className="flex items-center gap-1.5">
                      {spotlightPool.map((sp, idx) => (
                        <button
                          key={sp.id}
                          type="button"
                          onClick={() => setSpotlightIdx(idx)}
                          aria-label={`Preview spotlight product ${idx + 1}`}
                          className={`h-2 rounded-full transition cursor-pointer ${
                            idx === spotlightIdx % spotlightPool.length
                              ? 'w-6 bg-blue-600'
                              : 'w-2 bg-slate-300 dark:bg-slate-700'
                          }`}
                        />
                      ))}
                    </div>
                  </div>

                  <div className="mt-5 grid items-center gap-5 sm:gap-6 sm:grid-cols-12">
                    <Link
                      to={`/products/${spotlight.id}`}
                      className="relative flex aspect-[4/3] items-center justify-center rounded-2xl bg-[#F4F5F7] p-5 dark:bg-slate-800/70 sm:col-span-6"
                    >
                      <img
                        src={getProductImage(spotlight)}
                        onError={(e) => handleProductImageError(e, spotlight, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
                        alt={spotlight.name}
                        className="max-h-48 w-full object-contain transition duration-300 hover:scale-105"
                      />
                      {getDiscountPercent(spotlight) > 0 && (
                        <span className="absolute left-3 top-3 rounded-full bg-emerald-600 px-2.5 py-0.5 text-[11px] font-bold text-white">
                          -{getDiscountPercent(spotlight)}%
                        </span>
                      )}
                    </Link>

                    <div className="sm:col-span-6 flex flex-col">
                      <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                        {spotlight.brand || spotlight.categoryName} · {spotlight.subcategoryName || spotlight.categoryName}
                      </span>
                      <Link
                        to={`/products/${spotlight.id}`}
                        className="mt-1 font-display text-lg font-extrabold text-slate-900 hover:text-blue-600 dark:text-white line-clamp-2"
                      >
                        {spotlight.name}
                      </Link>
                      <p className="mt-2 text-xs leading-relaxed text-slate-500 dark:text-slate-400 line-clamp-2">
                        {spotlight.description}
                      </p>

                      <div className="mt-3 flex items-baseline gap-2">
                        <span className="font-display text-2xl font-extrabold text-slate-950 dark:text-white tabular-nums">
                          {formatCurrency(getEffectivePrice(spotlight))}
                        </span>
                        {getDiscountPercent(spotlight) > 0 && (
                          <span className="text-xs text-slate-400 line-through tabular-nums">
                            {formatCurrency(spotlight.price)}
                          </span>
                        )}
                      </div>

                      <span className={`mt-2 self-start inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[11px] font-medium ${getStockMeta(spotlight.availableQuantity, spotlight.lowStockThreshold).badgeClass}`}>
                        {getStockMeta(spotlight.availableQuantity, spotlight.lowStockThreshold).shortLabel}
                      </span>

                      <div className="mt-4 flex flex-wrap gap-2">
                        <button
                          type="button"
                          onClick={() => addToCart(spotlight, 1)}
                          className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-full bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
                        >
                          <Plus className="h-3.5 w-3.5" />
                          Add to Cart
                        </button>
                        {typeof openQuickView === 'function' && (
                          <button
                            type="button"
                            onClick={() => openQuickView(spotlight)}
                            aria-label="Quick view spotlight product"
                            className="inline-flex items-center justify-center rounded-full border border-slate-200 p-2 text-slate-600 hover:border-blue-300 hover:text-blue-600 dark:border-slate-700 dark:text-slate-300 cursor-pointer"
                          >
                            <Eye className="h-4 w-4" />
                          </button>
                        )}
                        {typeof toggleCompare === 'function' && (
                          <button
                            type="button"
                            onClick={() => toggleCompare(spotlight)}
                            aria-label="Compare spotlight product"
                            className="inline-flex items-center justify-center rounded-full border border-slate-200 p-2 text-slate-600 hover:border-blue-300 hover:text-blue-600 dark:border-slate-700 dark:text-slate-300 cursor-pointer"
                          >
                            <Scale className="h-4 w-4" />
                          </button>
                        )}
                      </div>
                    </div>
                  </div>
                </div>
              ) : (
                <div className="grid grid-cols-12 gap-3 sm:gap-4">
                  <div className="col-span-7 overflow-hidden rounded-3xl border border-slate-200/80 bg-[#F3F4F6] shadow-sm dark:border-slate-800 dark:bg-slate-800">
                    <img
                      src="/images/keyboards.jpg"
                      alt="Mechanical workstation keyboards"
                      className="h-full min-h-[200px] sm:min-h-[260px] w-full object-cover"
                    />
                  </div>
                  <div className="col-span-5 flex flex-col gap-3 sm:gap-4">
                    <div className="overflow-hidden rounded-3xl border border-slate-200/80 bg-[#F3F4F6] shadow-sm dark:border-slate-800 dark:bg-slate-800">
                      <img
                        src="/images/monitors.jpg"
                        alt="Ultra-sharp studio monitor"
                        className="h-24 sm:h-36 w-full object-cover"
                      />
                    </div>
                    <div className="overflow-hidden rounded-3xl border border-slate-200/80 bg-[#F3F4F6] shadow-sm dark:border-slate-800 dark:bg-slate-800">
                      <img
                        src="/images/mice.jpg"
                        alt="Precision wireless ergonomic mouse"
                        className="h-24 sm:h-36 w-full object-cover"
                      />
                    </div>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>
      </section>

      {/* Daily Flash Deals Countdown Strip & Everyday Store Perks */}
      <section className="mx-auto max-w-7xl px-4 pt-8 sm:px-6 sm:pt-10 lg:px-8">
        <div className="flex flex-col justify-between gap-6 rounded-3xl border border-amber-200/80 bg-gradient-to-r from-slate-900 via-slate-900 to-amber-950 p-6 sm:p-8 text-white shadow-md lg:flex-row lg:items-center dark:border-amber-800/50">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-500/20 px-3 py-1 text-[11px] font-bold text-amber-300">
                <Flame className="h-3.5 w-3.5" />
                Daily Flash Deals
              </span>
              <span
                aria-label="Flash deal countdown timer"
                className="inline-flex items-center gap-1.5 rounded-full border border-white/15 bg-white/10 px-3 py-1 font-mono text-[11px] font-bold tracking-wider text-white tabular-nums"
              >
                <Clock className="h-3 w-3 text-amber-300" />
                Ends in {countdown} IST
              </span>
            </div>
            <h2 className="mt-2.5 font-display text-lg sm:text-xl font-bold">
              Instant Price Drops on Live-Stock Hardware &amp; Gadgets
            </h2>
            <div className="mt-2 flex flex-wrap items-center gap-3 text-[11px] text-slate-300">
              <span className="inline-flex items-center gap-1">
                <Truck className="h-3.5 w-3.5 text-emerald-400" />
                Free shipping on ₹999+
              </span>
              <span className="inline-flex items-center gap-1">
                <RotateCcw className="h-3.5 w-3.5 text-blue-300" />
                7-day easy replacement
              </span>
              <span className="inline-flex items-center gap-1">
                <FileText className="h-3.5 w-3.5 text-amber-300" />
                GST tax invoice included
              </span>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2 shrink-0">
            <Link
              to="/products?minDiscount=20"
              className="rounded-full border border-white/20 bg-white/10 px-4 py-2 text-xs font-semibold text-white transition hover:bg-white/20"
            >
              20%+ OFF
            </Link>
            <Link
              to="/products?minDiscount=40"
              className="rounded-full border border-amber-300/40 bg-amber-500/20 px-4 py-2 text-xs font-semibold text-amber-200 transition hover:bg-amber-500/30"
            >
              40%+ OFF
            </Link>
            <Link
              to="/products?minDiscount=25"
              className="inline-flex items-center gap-1.5 rounded-full bg-white px-5 py-2.5 text-xs font-bold text-slate-900 transition hover:bg-amber-100"
            >
              Shop All Deals
              <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
        </div>
      </section>

      {/* Live Stock Pulse Bar */}
      {products.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 pt-6 pb-2 sm:px-6 sm:pt-8 lg:px-8">
          <div className="grid grid-cols-2 gap-3.5 sm:gap-4 lg:grid-cols-4">
            <Link to="/products" className="rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 transition hover:border-blue-300 dark:border-slate-800 dark:bg-slate-900">
              <div className="flex items-center justify-between text-[11px] font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
                <span>Active SKUs</span>
                <PackageCheck className="h-4 w-4 text-blue-600 dark:text-blue-400" />
              </div>
              <p className="mt-1.5 font-display text-2xl font-extrabold text-slate-900 dark:text-white tabular-nums">
                {products.length.toLocaleString('en-IN')}
              </p>
            </Link>
            <div className="rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 dark:border-slate-800 dark:bg-slate-900">
              <div className="flex items-center justify-between text-[11px] font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
                <span>Units Ready to Ship</span>
                <Boxes className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
              </div>
              <p className="mt-1.5 font-display text-2xl font-extrabold text-slate-900 dark:text-white tabular-nums">
                {totalUnits.toLocaleString('en-IN')}
              </p>
            </div>
            <div className="rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 dark:border-slate-800 dark:bg-slate-900">
              <div className="flex items-center justify-between text-[11px] font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
                <span>Verified Brands</span>
                <Store className="h-4 w-4 text-indigo-600 dark:text-indigo-400" />
              </div>
              <p className="mt-1.5 font-display text-2xl font-extrabold text-slate-900 dark:text-white tabular-nums">
                {new Set(products.map((p) => p.brand).filter(Boolean)).size}
              </p>
            </div>
            <Link to="/products?stock=low_stock" className="rounded-2xl border border-amber-200/80 bg-amber-50/70 p-4 sm:p-5 transition hover:border-amber-400 dark:border-amber-900/60 dark:bg-amber-950/30">
              <div className="flex items-center justify-between text-[11px] font-semibold uppercase tracking-wide text-amber-800 dark:text-amber-300">
                <span>Low-Stock Alerts</span>
                <AlertTriangle className="h-4 w-4 text-amber-600 dark:text-amber-400" />
              </div>
              <p className="mt-1.5 font-display text-2xl font-extrabold text-amber-900 dark:text-amber-200 tabular-nums">
                {lowStockCount}
              </p>
            </Link>
          </div>
        </section>
      )}

      {activeTopCategories.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8">
          <div className="mb-6 flex items-end justify-between gap-4">
            <div>
              <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                Shop by Category
              </h2>
              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                Enterprise electronics &amp; IT hardware across {activeTopCategories.length} top categories loaded live from PostgreSQL
              </p>
            </div>
          </div>
          <div className="grid grid-cols-2 gap-4 sm:gap-5 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
            {activeTopCategories.map((cat) => (
              <Link
                key={cat.id || cat.name}
                to={`/products?category=${encodeURIComponent(cat.name)}`}
                className="group relative overflow-hidden rounded-2xl border border-slate-200 bg-white transition hover:-translate-y-0.5 hover:border-blue-400 hover:shadow-md dark:border-slate-800 dark:bg-slate-900"
              >
                <div className="aspect-[16/10] overflow-hidden bg-slate-100 dark:bg-slate-800">
                  <img
                    src={getCategoryImage(cat.name)}
                    alt={cat.name}
                    className="h-full w-full object-cover transition duration-500 group-hover:scale-105"
                  />
                </div>
                <div className="p-4">
                  <p className="font-display text-sm font-bold text-slate-900 dark:text-white">
                    {cat.name}
                  </p>
                  <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400 line-clamp-1">
                    {cat.productCount != null
                      ? `${cat.productCount} products${subCountByParent[cat.id] ? ` · ${subCountByParent[cat.id]} types` : ''}`
                      : cat.description}
                  </p>
                </div>
              </Link>
            ))}
          </div>
        </section>
      )}

      {budgetZones.some((z) => z.count > 0) && (
        <section className="mx-auto max-w-7xl px-4 py-6 sm:px-6 sm:py-8 lg:px-8">
          <div className="mb-5 flex items-center gap-2">
            <Tag className="h-5 w-5 text-blue-600 dark:text-blue-400" />
            <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
              Shop by Budget Zone
            </h2>
          </div>
          <div className="grid grid-cols-2 gap-3.5 sm:gap-4 sm:grid-cols-3 lg:grid-cols-5">
            {budgetZones.map((z) => (
              <Link
                key={z.label}
                to={z.to}
                className="group rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 transition hover:-translate-y-0.5 hover:border-blue-400 hover:shadow-sm dark:border-slate-800 dark:bg-slate-900"
              >
                <p className="font-display text-sm font-extrabold text-slate-900 group-hover:text-blue-600 dark:text-white dark:group-hover:text-blue-400">
                  {z.label}
                </p>
                <p className="mt-0.5 text-[11px] text-slate-500 dark:text-slate-400">{z.hint}</p>
                <span className="mt-2 inline-block rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-bold text-slate-700 tabular-nums dark:bg-slate-800 dark:text-slate-300">
                  {z.count} SKUs
                </span>
              </Link>
            ))}
          </div>
        </section>
      )}

      {topBrands.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-6 sm:px-6 sm:py-8 lg:px-8">
          <div className="mb-4 flex items-center justify-between gap-2">
            <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
              Explore Top Stocked Brands
            </h2>
            <Link to="/products" className="text-xs font-semibold text-blue-600 hover:underline dark:text-blue-400">
              View catalog →
            </Link>
          </div>
          <div className="flex flex-wrap gap-2.5">
            {topBrands.map((b) => (
              <Link
                key={b.name}
                to={`/products?brand=${encodeURIComponent(b.name)}`}
                className="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-800 transition hover:border-blue-400 hover:bg-blue-50 hover:text-blue-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-blue-950/50"
              >
                <span>{b.name}</span>
                <span className="rounded-full bg-slate-100 px-1.5 py-0.5 text-[10px] font-bold text-slate-700 tabular-nums dark:bg-slate-800 dark:text-slate-300">
                  {b.skus}
                </span>
              </Link>
            ))}
          </div>
        </section>
      )}

      {newStockArrivals.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8">
          <div className="mb-6 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Sparkles className="h-5 w-5 text-emerald-600 dark:text-emerald-400" />
              <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                Fresh Arrivals — Mobile &amp; Smart Gadgets
              </h2>
            </div>
            <Link
              to="/products?sort=newest"
              className="text-xs font-semibold text-blue-600 hover:underline dark:text-blue-400"
            >
              See newest stock →
            </Link>
          </div>
          <div className="grid grid-cols-1 gap-5 sm:gap-6 sm:grid-cols-2 lg:grid-cols-4">
            {newStockArrivals.map((np) => (
              <ProductCard key={`new-${np.id}`} product={np} />
            ))}
          </div>
        </section>
      )}

      {discountedDeals.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8">
          <div className="mb-6 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Zap className="h-5 w-5 text-emerald-600 dark:text-emerald-400" />
              <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                Top Price Drops &amp; Instant Savings
              </h2>
            </div>
            <Link
              to="/products?minDiscount=25"
              className="text-xs font-semibold text-blue-600 hover:underline dark:text-blue-400"
            >
              Browse all deals →
            </Link>
          </div>
          <div className="grid grid-cols-1 gap-5 sm:gap-6 sm:grid-cols-2 lg:grid-cols-4">
            {discountedDeals.map((deal) => {
              const savings = Math.max(0, Number(deal.price || 0) - getEffectivePrice(deal))
              return (
                <div key={`deal-${deal.id}`} className="flex flex-col gap-2">
                  <ProductCard product={deal} />
                  {savings > 0 && (
                    <span className="inline-flex items-center justify-center rounded-full bg-emerald-50 px-2.5 py-1 text-[11px] font-bold text-emerald-700 tabular-nums dark:bg-emerald-950/60 dark:text-emerald-300">
                      Save {formatCurrency(savings)} ({getDiscountPercent(deal)}% OFF)
                    </span>
                  )}
                </div>
              )
            })}
          </div>
        </section>
      )}

      {recs.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8">
          <div className="mb-6 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Sparkles className="h-5 w-5 text-blue-600 dark:text-blue-400" />
              <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                {isAuthenticated ? 'Recommended for You' : 'Trending & Top Rated'}
              </h2>
            </div>
            {recStrategy && (
              <span className="rounded-full bg-blue-50 px-3 py-1 text-[11px] font-semibold text-blue-700 dark:bg-blue-950/60 dark:text-blue-300">
                Strategy: {recStrategy}
              </span>
            )}
          </div>
          <div className="grid grid-cols-1 gap-5 sm:gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {recs.slice(0, 3).map((item) => (
              <ProductCard key={item.id} product={item} />
            ))}
          </div>
        </section>
      )}

      <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8">
        <div className="mb-6 flex flex-wrap items-end justify-between gap-2">
          <div>
            <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
              Featured Hardware
            </h2>
            <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
              Live pricing, ratings, and stock from Product Service
            </p>
          </div>
          <Link
            to="/products"
            className="inline-flex items-center gap-1.5 text-sm font-semibold text-blue-600 hover:underline dark:text-blue-400"
          >
            View all
            <ArrowRight className="h-4 w-4" />
          </Link>
        </div>

        {productsLoading ? (
          <ProductSkeletonGrid count={8} />
        ) : productsError ? (
          <ErrorBanner message={productsError} onRetry={() => refreshProducts()} />
        ) : (
          <div className="grid grid-cols-1 gap-5 sm:gap-6 sm:grid-cols-2 lg:grid-cols-4">
            {featured.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>
        )}
      </section>

      {recentProducts.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8">
          <div className="mb-6 flex items-center gap-2">
            <Clock className="h-5 w-5 text-slate-500 dark:text-slate-400" />
            <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
              Recently Viewed Hardware
            </h2>
          </div>
          <div className="grid grid-cols-1 gap-5 sm:gap-6 sm:grid-cols-2 lg:grid-cols-4">
            {recentProducts.map((rp) => (
              <ProductCard key={`recent-${rp.id}`} product={rp} />
            ))}
          </div>
        </section>
      )}

      <section className="mx-auto max-w-7xl px-4 pt-8 pb-4 sm:px-6 sm:pt-10 sm:pb-6 lg:px-8">
        <div className="grid gap-4 sm:gap-5 sm:grid-cols-2 lg:grid-cols-4">
          {HIGHLIGHTS.map((h) => (
            <div
              key={h.title}
              className="rounded-2xl border border-slate-200/80 bg-white p-6 transition hover:border-blue-300 dark:border-slate-800 dark:bg-slate-900"
            >
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-slate-900 text-white dark:bg-blue-600">
                <h.icon className="h-5 w-5" />
              </div>
              <h3 className="mt-4 font-display text-sm font-bold text-slate-900 dark:text-white">
                {h.title}
              </h3>
              <p className="mt-1.5 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
                {h.desc}
              </p>
            </div>
          ))}
        </div>
      </section>
    </div>
  )
}
