import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { UserPlus, AlertCircle, ArrowRight, Eye, EyeOff, ShieldCheck } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { useStore } from '../context/StoreContext'

function getPasswordStrength(pw) {
  if (!pw) return { score: 0, label: '', color: 'bg-slate-200' }
  let score = 0
  if (pw.length >= 8) score += 1
  if (/[A-Z]/.test(pw) && /[a-z]/.test(pw)) score += 1
  if (/\d/.test(pw)) score += 1
  if (/[^A-Za-z0-9]/.test(pw)) score += 1
  if (score <= 1) return { score, label: 'Weak', color: 'bg-rose-500' }
  if (score === 2) return { score, label: 'Fair', color: 'bg-amber-500' }
  if (score === 3) return { score, label: 'Good', color: 'bg-blue-500' }
  return { score, label: 'Strong', color: 'bg-emerald-500' }
}

export default function RegisterPage() {
  const { register } = useAuth()
  const { notify } = useStore()
  const navigate = useNavigate()

  const [form, setForm] = useState({
    firstname: '',
    lastname: '',
    email: '',
    password: '',
    street: '',
    houseNumber: '',
    zipCode: '',
  })
  const [showPassword, setShowPassword] = useState(false)
  const [error, setError] = useState('')
  const [fieldErrors, setFieldErrors] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  function update(key, value) {
    setForm((prev) => ({ ...prev, [key]: value }))
  }

  const strength = getPasswordStrength(form.password)

  async function handleSubmit(e) {
    e.preventDefault()
    setError('')
    setFieldErrors(null)
    setSubmitting(true)
    try {
      const payload = {
        firstname: form.firstname.trim(),
        lastname: form.lastname.trim(),
        email: form.email.trim(),
        password: form.password,
        ...(form.street || form.houseNumber || form.zipCode
          ? {
              address: {
                street: form.street.trim(),
                houseNumber: form.houseNumber.trim(),
                zipCode: form.zipCode.trim(),
              },
            }
          : {}),
      }
      await register(payload)
      notify('Account created cleanly! You are now signed in.')
      navigate('/account', { replace: true })
    } catch (err) {
      setError(err.message || 'Registration failed.')
      setFieldErrors(err.fieldErrors || null)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="mx-auto max-w-5xl px-4 py-10 sm:px-6 sm:py-14 lg:px-8 animate-fade-in">
      <div className="grid overflow-hidden rounded-3xl border border-slate-200 bg-white studio-surface dark:border-slate-800 dark:bg-slate-900 lg:grid-cols-12">
        <div className="hidden lg:flex lg:col-span-5 flex-col justify-between relative overflow-hidden bg-gradient-to-br from-slate-950 via-slate-900 to-blue-900 p-8 lg:p-10 text-white">
          <div className="pointer-events-none absolute -right-16 -top-16 h-56 w-56 rounded-full bg-blue-500/20 blur-3xl" />
          <div className="pointer-events-none absolute -left-16 bottom-0 h-56 w-56 rounded-full bg-indigo-500/20 blur-3xl" />
          <div className="relative">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-blue-500/20 px-3 py-1 text-[11px] font-bold text-blue-300">
              <ShieldCheck className="h-3.5 w-3.5" />
              Customer Onboarding
            </span>
            <h2 className="mt-6 font-display text-2xl font-bold leading-snug">
              Join V DigitaL SpacE Studio
            </h2>
            <p className="mt-3 text-xs leading-relaxed text-slate-300">
              Track live deliveries, unlock verified buyer reviews, sync your wishlist, enjoy 1-click reorder, and download official GST invoices anytime.
            </p>
          </div>
          <p className="relative text-[11px] text-slate-400">
            Encrypted passwords (BCrypt) &amp; isolated customer profile storage.
          </p>
        </div>

        <div className="p-6 sm:p-10 lg:col-span-7">
          <div className="flex items-center gap-3">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-blue-600 text-white">
              <UserPlus className="h-5 w-5" />
            </span>
            <div>
              <h1 className="font-display text-xl sm:text-2xl font-bold text-slate-900 dark:text-white">
                Create V DigitaL SpacE Account
              </h1>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Shop curated desk hardware, track orders, save wishlists, and write reviews
              </p>
            </div>
          </div>

          {error && (
            <div className="mt-5 flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/50 dark:text-rose-300">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <div>
                <p className="font-semibold">{error}</p>
                {fieldErrors && (
                  <ul className="mt-1 list-disc pl-4">
                    {Object.entries(fieldErrors).map(([k, v]) => (
                      <li key={k}>{v}</li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          )}

          <form onSubmit={handleSubmit} className="mt-7 space-y-5">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <label htmlFor="reg-first" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                  First name
                </label>
                <input
                  id="reg-first"
                  type="text"
                  required
                  value={form.firstname}
                  onChange={(e) => update('firstname', e.target.value)}
                  className="mt-1 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
              </div>
              <div>
                <label htmlFor="reg-last" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                  Last name
                </label>
                <input
                  id="reg-last"
                  type="text"
                  required
                  value={form.lastname}
                  onChange={(e) => update('lastname', e.target.value)}
                  className="mt-1 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
              </div>
            </div>

            <div>
              <label htmlFor="reg-email" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                Email address
              </label>
              <input
                id="reg-email"
                type="email"
                required
                value={form.email}
                onChange={(e) => update('email', e.target.value)}
                className="mt-1 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>

            <div>
              <label htmlFor="reg-pass" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                Password (min 8 chars)
              </label>
              <div className="relative mt-1">
                <input
                  id="reg-pass"
                  type={showPassword ? 'text' : 'password'}
                  required
                  minLength={8}
                  value={form.password}
                  onChange={(e) => update('password', e.target.value)}
                  className="w-full rounded-xl border border-slate-200 bg-slate-50 py-2.5 pl-3.5 pr-10 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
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
              {form.password && (
                <div className="mt-1.5 flex items-center gap-2">
                  <div className="flex flex-1 gap-1">
                    {[1, 2, 3, 4].map((lvl) => (
                      <span
                        key={lvl}
                        className={`h-1 flex-1 rounded-full ${lvl <= strength.score ? strength.color : 'bg-slate-200 dark:bg-slate-700'}`}
                      />
                    ))}
                  </div>
                  <span className="text-[10px] font-semibold text-slate-500 dark:text-slate-400">
                    {strength.label}
                  </span>
                </div>
              )}
            </div>

            <div className="border-t border-slate-100 pt-4 dark:border-slate-800">
              <p className="text-xs font-semibold text-slate-600 dark:text-slate-400">
                Optional Shipping Address
              </p>
              <div className="mt-2.5 grid grid-cols-1 gap-3 sm:grid-cols-3">
                <input
                  type="text"
                  placeholder="Street"
                  value={form.street}
                  onChange={(e) => update('street', e.target.value)}
                  className="sm:col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <input
                  type="text"
                  placeholder="No. / Apt"
                  value={form.houseNumber}
                  onChange={(e) => update('houseNumber', e.target.value)}
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
              </div>
              <input
                type="text"
                placeholder="ZIP / Postal code"
                value={form.zipCode}
                onChange={(e) => update('zipCode', e.target.value)}
                className="mt-2.5 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="flex w-full items-center justify-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 dark:hover:bg-blue-500 cursor-pointer"
            >
              {submitting ? 'Creating account...' : 'Create Account'}
              <ArrowRight className="h-4 w-4" />
            </button>
          </form>

          <p className="mt-6 text-center text-xs text-slate-500 dark:text-slate-400">
            Already have an account?{' '}
            <Link to="/login" className="font-semibold text-blue-600 hover:underline dark:text-blue-400">
              Sign in
            </Link>
          </p>
        </div>
      </div>
    </div>
  )
}
