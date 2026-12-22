import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  ArrowRight,
  ShieldCheck,
  Database,
  CreditCard,
  PackageCheck,
  Sparkles,
  Search,
} from 'lucide-react'
import { useStore } from '../context/StoreContext'
import { useAuth } from '../context/AuthContext'
import { api } from '../lib/api'
import { getCategoryImage } from '../lib/constants'
import ProductCard from '../components/ProductCard'
import { ProductSkeletonGrid, ErrorBanner } from '../components/States'

const HIGHLIGHTS = [
  {
    icon: Database,
    title: 'Flyway + PostgreSQL & MongoDB',
    desc: 'Transactional inventory, orders, and payments in PostgreSQL alongside customer profiles & notifications in MongoDB.',
  },
  {
    icon: PackageCheck,
    title: 'Saga Stock Compensation',
    desc: 'Failed or declined payments automatically restore reserved inventory with full idempotency.',
  },
  {
    icon: CreditCard,
    title: 'Coupons & Payment Provider',
    desc: 'Server-computed coupon discounts, transaction IDs, declines, and admin refunds.',
  },
  {
    icon: ShieldCheck,
    title: 'JWT + Gateway RBAC',
    desc: 'In-memory access tokens, rotating HttpOnly refresh cookies, rate limiting, and Kafka DLQ reliability.',
  },
]

export default function HomePage() {
  const { products, categories, productsLoading, productsError, refreshProducts } = useStore()
  const { isAuthenticated } = useAuth()
  const navigate = useNavigate()

  const [nlQuery, setNlQuery] = useState('')
  const [recs, setRecs] = useState([])
  const [recStrategy, setRecStrategy] = useState('')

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

  const featuredList = products.filter((p) => p.featured)
  const featured = (featuredList.length > 0 ? featuredList : products).slice(0, 8)
  const activeTopCategories = categories.filter((c) => !c.parentId && Number(c.productCount ?? 1) > 0)
  const subCountByParent = categories.reduce((acc, c) => {
    if (c.parentId) acc[c.parentId] = (acc[c.parentId] || 0) + 1
    return acc
  }, {})
  const totalUnits = products.reduce((sum, p) => sum + Number(p.availableQuantity || 0), 0)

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
      <section className="mx-auto max-w-7xl px-4 pt-8 pb-12 sm:px-6 lg:px-8 lg:pt-12">
        <div className="grid items-center gap-10 lg:grid-cols-12">
          <div className="lg:col-span-6">
            <span className="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" />
              {productsLoading
                ? 'Syncing live catalog…'
                : `${products.length} products · ${totalUnits} units ready to ship`}
            </span>

            <h1 className="mt-5 font-display text-3xl font-extrabold tracking-tight text-slate-950 dark:text-white sm:text-5xl lg:text-[3.4rem] lg:leading-[1.08]">
              Precision hardware for modern workspaces.
            </h1>

            <p className="mt-5 max-w-xl text-base leading-relaxed text-slate-600 dark:text-slate-300">
              Explore laptops, gaming desktops, 4K monitors, PC components, networking, storage, and power backup — backed by real-time PostgreSQL inventory, AI natural-language discovery, and Saga-protected checkout.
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
                className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-full bg-blue-600 px-5 py-3 text-sm font-semibold text-white whitespace-nowrap transition hover:bg-blue-700 cursor-pointer"
              >
                <Search className="h-4 w-4" />
                AI Find
              </button>
            </form>

            <div className="mt-6 flex flex-wrap items-center gap-3">
              <Link
                to="/products"
                className="inline-flex items-center gap-2 rounded-full bg-slate-900 px-6 py-3 text-sm font-semibold text-white transition hover:bg-blue-600 dark:bg-white dark:text-slate-900 dark:hover:bg-blue-400"
              >
                Shop Full Catalog
                <ArrowRight className="h-4 w-4" />
              </Link>
              <Link
                to={isAuthenticated ? '/account' : '/login'}
                className="inline-flex items-center gap-2 rounded-full border border-slate-300 bg-white px-6 py-3 text-sm font-semibold text-slate-800 transition hover:border-slate-400 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
              >
                {isAuthenticated ? 'Account & Orders' : 'Sign in'}
              </Link>
            </div>
          </div>

          <div className="lg:col-span-6">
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
          </div>
        </div>
      </section>

      {activeTopCategories.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
          <div className="mb-5 flex items-end justify-between">
            <div>
              <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                Shop by Category
              </h2>
              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                Enterprise electronics &amp; IT hardware across {activeTopCategories.length} top categories loaded live from PostgreSQL
              </p>
            </div>
          </div>
          <div className="grid grid-cols-2 gap-3 sm:gap-4 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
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
                <div className="p-3.5">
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

      {recs.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
          <div className="mb-5 flex flex-wrap items-center justify-between gap-2">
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
          <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {recs.slice(0, 3).map((item) => (
              <ProductCard key={item.id} product={item} />
            ))}
          </div>
        </section>
      )}

      <section className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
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
          <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {featured.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>
        )}
      </section>

      <section className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {HIGHLIGHTS.map((h) => (
            <div
              key={h.title}
              className="rounded-2xl border border-slate-200/80 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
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
