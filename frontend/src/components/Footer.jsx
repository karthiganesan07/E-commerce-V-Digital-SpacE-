import { Link } from 'react-router-dom'
import { Layers, Tag, ShieldCheck, FileText, Sparkles } from 'lucide-react'
import { API_BASE_URL } from '../lib/api'
import { LEGAL_NAV_LINKS } from '../lib/legalConfig'
import { useStore } from '../context/StoreContext'

export default function Footer() {
  const store = useStore()
  const apiStatus = store?.apiStatus || 'online'

  return (
    <footer className="mt-14 border-t border-slate-200/80 bg-white dark:border-slate-800 dark:bg-slate-900">
      <div className="mx-auto max-w-7xl px-4 py-12 sm:px-6 sm:py-14 lg:px-8">
        <div className="grid gap-8 sm:gap-10 sm:grid-cols-2 lg:grid-cols-12">
          <div className="lg:col-span-4">
            <div className="flex items-center gap-2.5">
              <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-gradient-to-br from-slate-900 to-blue-700 text-white dark:from-blue-600 dark:to-indigo-600">
                <Layers className="h-4 w-4" />
              </span>
              <span className="font-display text-lg font-extrabold tracking-tight text-slate-900 dark:text-white">
                V DigitaL SpacE
              </span>
            </div>
            <p className="mt-3 max-w-sm text-xs leading-relaxed text-slate-500 dark:text-slate-400">
              Precision hardware, workstations, displays, and PC components backed by live PostgreSQL inventory, AI discovery, GST invoicing, and Saga-protected checkout.
            </p>
            <div className="mt-4 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-slate-50 px-3 py-1 text-[11px] font-medium text-slate-600 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300">
              <span className={`h-1.5 w-1.5 rounded-full ${apiStatus === 'online' ? 'bg-emerald-500' : 'bg-amber-400'}`} />
              Gateway:{' '}
              <code className="font-mono text-[10px] text-slate-800 dark:text-slate-200">
                {API_BASE_URL}
              </code>
            </div>
          </div>

          <div className="lg:col-span-2">
            <p className="font-display text-xs font-bold uppercase tracking-wider text-slate-900 dark:text-white">
              Storefront
            </p>
            <ul className="mt-3 space-y-2 text-xs text-slate-600 dark:text-slate-400">
              <li>
                <Link to="/products" className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                  Full Catalog
                </Link>
              </li>
              <li>
                <Link to="/products?minDiscount=25" className="inline-flex items-center gap-1 hover:text-blue-600 dark:hover:text-blue-400 transition">
                  <Tag className="h-3 w-3" />
                  Flash Deals
                </Link>
              </li>
              <li>
                <Link to="/products?newOnly=true" className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                  New Arrivals
                </Link>
              </li>
              <li>
                <Link to="/products?featured=true" className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                  Featured Gear
                </Link>
              </li>
              <li>
                <Link to="/cart" className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                  Cart &amp; Checkout
                </Link>
              </li>
            </ul>
          </div>

          <div className="lg:col-span-2">
            <p className="font-display text-xs font-bold uppercase tracking-wider text-slate-900 dark:text-white">
              Customer
            </p>
            <ul className="mt-3 space-y-2 text-xs text-slate-600 dark:text-slate-400">
              <li>
                <Link to="/account" className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                  Account &amp; Orders
                </Link>
              </li>
              <li>
                <Link to="/returns" className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                  Returns &amp; RMA
                </Link>
              </li>
              <li>
                <Link to="/wishlist" className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                  Saved Wishlist
                </Link>
              </li>
              <li>
                <Link to="/notifications" className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                  Notifications
                </Link>
              </li>
            </ul>
          </div>

          <div className="lg:col-span-2">
            <p className="font-display text-xs font-bold uppercase tracking-wider text-slate-900 dark:text-white">
              Legal &amp; Support
            </p>
            <ul className="mt-3 space-y-2 text-xs text-slate-600 dark:text-slate-400">
              {LEGAL_NAV_LINKS.map((item) => (
                <li key={item.to}>
                  <Link to={item.to} className="hover:text-blue-600 dark:hover:text-blue-400 transition">
                    {item.label}
                  </Link>
                </li>
              ))}
            </ul>
          </div>

          <div className="lg:col-span-2">
            <p className="font-display text-xs font-bold uppercase tracking-wider text-slate-900 dark:text-white">
              Enterprise Guarantees
            </p>
            <ul className="mt-3 space-y-2.5 text-xs text-slate-500 dark:text-slate-400">
              <li className="flex items-center gap-2">
                <ShieldCheck className="h-3.5 w-3.5 shrink-0 text-emerald-600 dark:text-emerald-400" />
                HMAC-SHA256 verified Razorpay Test Mode
              </li>
              <li className="flex items-center gap-2">
                <FileText className="h-3.5 w-3.5 shrink-0 text-blue-600 dark:text-blue-400" />
                Downloadable PDF GST invoices &amp; credit notes
              </li>
              <li className="flex items-center gap-2">
                <Sparkles className="h-3.5 w-3.5 shrink-0 text-amber-500" />
                Natural-Language AI search &amp; <kbd className="rounded bg-slate-100 px-1 text-[10px] text-slate-800 dark:bg-slate-800 dark:text-slate-200">Ctrl+K</kbd> command bar
              </li>
            </ul>
          </div>
        </div>

        <div className="mt-12 border-t border-slate-100 pt-7 text-center text-[11px] text-slate-600 dark:border-slate-800 dark:text-slate-400">
          © {new Date().getFullYear()} V DigitaL SpacE · Enterprise Hardware &amp; Microservices Storefront
        </div>
      </div>
    </footer>
  )
}
