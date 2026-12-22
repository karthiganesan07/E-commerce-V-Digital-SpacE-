import { Link } from 'react-router-dom'
import { Layers } from 'lucide-react'
import { API_BASE_URL } from '../lib/api'

export default function Footer() {
  return (
    <footer className="mt-20 border-t border-slate-200/80 bg-white dark:border-slate-800 dark:bg-slate-900">
      <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
        <div className="flex flex-col gap-6 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <span className="flex h-7 w-7 items-center justify-center rounded-lg bg-slate-900 text-white dark:bg-blue-600">
                <Layers className="h-3.5 w-3.5" />
              </span>
              <span className="font-display text-base font-bold text-slate-900 dark:text-white">
                V DigitaL SpacE
              </span>
            </div>
            <p className="mt-2 text-xs text-slate-500 dark:text-slate-400">
              Enterprise E-Commerce storefront powered by Spring Boot Microservices &middot; API Gateway:{' '}
              <code className="rounded bg-slate-100 px-1.5 py-0.5 text-[11px] text-slate-700 dark:bg-slate-800 dark:text-slate-300">
                {API_BASE_URL}
              </code>
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-5 text-sm text-slate-600 dark:text-slate-400">
            <Link to="/products" className="hover:text-slate-900 dark:hover:text-white transition">
              Catalog
            </Link>
            <Link to="/cart" className="hover:text-slate-900 dark:hover:text-white transition">
              Checkout
            </Link>
            <Link to="/wishlist" className="hover:text-slate-900 dark:hover:text-white transition">
              Wishlist
            </Link>
            <Link to="/account" className="hover:text-slate-900 dark:hover:text-white transition">
              Account &amp; Orders
            </Link>
          </div>
        </div>
      </div>
    </footer>
  )
}
