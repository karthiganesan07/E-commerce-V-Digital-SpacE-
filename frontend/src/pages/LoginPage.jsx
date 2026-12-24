import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { Lock, ArrowRight, AlertCircle, Layers, Eye, EyeOff, ShieldCheck, FileText, Cpu } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { useStore } from '../context/StoreContext'

export default function LoginPage() {
  const { login } = useAuth()
  const { notify } = useStore()
  const navigate = useNavigate()
  const location = useLocation()
  const from = location.state?.from

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(e) {
    e.preventDefault()
    setError('')
    setSubmitting(true)
    try {
      const resp = await login({ email: email.trim(), password })
      notify(`Welcome back, ${resp.user?.firstname || 'Customer'}!`)
      if (from) {
        navigate(from, { replace: true })
      } else if (resp.user?.role === 'ADMIN') {
        navigate('/admin', { replace: true })
      } else {
        navigate('/account', { replace: true })
      }
    } catch (err) {
      setError(err.message || 'Sign in failed. Verify your email and password.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="mx-auto max-w-5xl px-4 py-10 sm:px-6 sm:py-14 lg:px-8 animate-fade-in">
      <div className="grid overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-sm dark:border-slate-800 dark:bg-slate-900 lg:grid-cols-12">
        <div className="hidden lg:flex lg:col-span-5 flex-col justify-between relative overflow-hidden bg-gradient-to-br from-slate-950 via-slate-900 to-blue-900 p-8 lg:p-10 text-white">
          <div className="pointer-events-none absolute -right-16 -top-16 h-56 w-56 rounded-full bg-blue-500/20 blur-3xl" />
          <div className="pointer-events-none absolute -left-16 bottom-0 h-56 w-56 rounded-full bg-indigo-500/20 blur-3xl" />
          <div className="relative">
            <div className="flex items-center gap-2.5">
              <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-600 text-white shadow-lg shadow-blue-950/50">
                <Layers className="h-4 w-4" />
              </span>
              <span className="font-display text-lg font-extrabold tracking-tight">
                V DigitaL SpacE
              </span>
            </div>
            <h2 className="mt-8 font-display text-2xl font-bold leading-snug">
              Enterprise hardware access, unified in one workspace.
            </h2>
            <p className="mt-3 text-xs leading-relaxed text-slate-300">
              Sign in to manage orders, verify payments, download official GST invoices, and get AI recommendations tailored to your setup.
            </p>
          </div>

          <ul className="relative space-y-3 text-xs text-slate-300">
            <li className="flex items-center gap-2.5">
              <ShieldCheck className="h-4 w-4 text-emerald-400 shrink-0" />
              In-memory JWT + HttpOnly refresh cookie rotation
            </li>
            <li className="flex items-center gap-2.5">
              <FileText className="h-4 w-4 text-blue-400 shrink-0" />
              Instant GST tax invoices &amp; credit note PDFs
            </li>
            <li className="flex items-center gap-2.5">
              <Cpu className="h-4 w-4 text-amber-400 shrink-0" />
              Daily flash deals, saved wishlists &amp; 1-click reorder
            </li>
          </ul>
        </div>

        <div className="p-6 sm:p-10 lg:col-span-7">
          <div className="flex items-center gap-2.5">
            <span className="flex lg:hidden h-9 w-9 items-center justify-center rounded-xl bg-slate-900 text-white dark:bg-blue-600">
              <Layers className="h-4 w-4" />
            </span>
            <div>
              <h1 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
                Sign in
              </h1>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                In-memory JWT + HttpOnly refresh cookie session
              </p>
            </div>
          </div>

          {error && (
            <div className="mt-5 flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/50 dark:text-rose-300">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="mt-7 space-y-5">
            <div>
              <label htmlFor="login-email" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                Email address
              </label>
              <input
                id="login-email"
                type="email"
                required
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="ada@vdigitalspace.dev"
                className="mt-1.5 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-900 transition focus:border-blue-500 focus:bg-white focus:ring-4 focus:ring-blue-500/10 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>

            <div>
              <div className="flex items-center justify-between">
                <label htmlFor="login-password" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                  Password
                </label>
                <Link
                  to="/forgot-password"
                  className="text-xs font-semibold text-blue-600 hover:underline dark:text-blue-400"
                >
                  Forgot password?
                </Link>
              </div>
              <div className="relative mt-1.5">
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  required
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full rounded-xl border border-slate-200 bg-slate-50 py-2.5 pl-3.5 pr-10 text-sm text-slate-900 transition focus:border-blue-500 focus:bg-white focus:ring-4 focus:ring-blue-500/10 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  aria-label="Toggle character visibility"
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-700 dark:hover:text-slate-200 cursor-pointer"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="flex w-full items-center justify-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 dark:hover:bg-blue-500 cursor-pointer"
            >
              <Lock className="h-4 w-4" />
              {submitting ? 'Signing in...' : 'Sign in'}
              <ArrowRight className="h-4 w-4" />
            </button>
          </form>

          <p className="mt-6 text-center text-xs text-slate-500 dark:text-slate-400">
            New to V DigitaL SpacE?{' '}
            <Link to="/register" className="font-semibold text-blue-600 hover:underline dark:text-blue-400">
              Create an account
            </Link>
          </p>
        </div>
      </div>
    </div>
  )
}
