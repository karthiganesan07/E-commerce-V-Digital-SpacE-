import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Lock, CheckCircle2, AlertCircle, Cpu, Eye, EyeOff } from 'lucide-react'
import { api } from '../lib/api'

export default function ResetPasswordPage() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token') || ''

  const [checking, setChecking] = useState(Boolean(token))
  const [tokenValid, setTokenValid] = useState(false)
  const [tokenMsg, setTokenMsg] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [showPass, setShowPass] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState(false)

  useEffect(() => {
    if (!token) {
      setChecking(false)
      setTokenValid(false)
      setTokenMsg('Missing password reset token.')
      return
    }
    let mounted = true
    setChecking(true)
    api
      .validateResetToken(token)
      .then((res) => {
        if (!mounted) return
        setTokenValid(Boolean(res?.valid))
        setTokenMsg(res?.message || '')
      })
      .catch((err) => {
        if (!mounted) return
        setTokenValid(false)
        setTokenMsg(err.message || 'This reset link is invalid or has expired.')
      })
      .finally(() => mounted && setChecking(false))
    return () => {
      mounted = false
    }
  }, [token])

  async function handleSubmit(e) {
    e.preventDefault()
    setError('')
    if (password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }
    setSubmitting(true)
    try {
      await api.resetPassword({ token, newPassword: password })
      setDone(true)
    } catch (err) {
      setError(err.message || 'Failed to reset password.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="flex min-h-[calc(100vh-140px)] items-center justify-center px-4 py-12 animate-fade-in">
      <div className="w-full max-w-md">
        <div className="rounded-3xl border border-slate-200 bg-white p-8 shadow-xl shadow-slate-200/50 dark:border-slate-800 dark:bg-slate-900 dark:shadow-none">
          <div className="text-center">
            <div className="mx-auto inline-flex h-11 w-11 items-center justify-center rounded-2xl bg-slate-900 text-white dark:bg-blue-600">
              <Cpu className="h-5 w-5" />
            </div>
            <h1 className="mt-4 font-display text-2xl font-extrabold text-slate-900 dark:text-white">
              Reset Password
            </h1>
            <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
              Choose a strong new password for V DigitaL SpacE
            </p>
          </div>

          {checking ? (
            <p className="mt-6 text-center text-sm text-slate-500 dark:text-slate-400">
              Validating reset link...
            </p>
          ) : done ? (
            <div className="mt-6 space-y-4 text-center">
              <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-xs text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/60 dark:text-emerald-200">
                <CheckCircle2 className="mx-auto mb-2 h-6 w-6" />
                Password updated cleanly and prior sessions revoked. You can now sign in with your new password.
              </div>
              <Link
                to="/login"
                className="inline-flex w-full items-center justify-center rounded-full bg-slate-900 px-5 py-3 text-sm font-semibold text-white hover:bg-blue-600 dark:bg-blue-600"
              >
                Continue to Sign in
              </Link>
            </div>
          ) : !tokenValid ? (
            <div className="mt-6 space-y-4 text-center">
              <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/60 dark:text-rose-200">
                <AlertCircle className="mx-auto mb-2 h-6 w-6" />
                {tokenMsg || 'This reset link is invalid or has expired.'}
              </div>
              <Link
                to="/forgot-password"
                className="inline-flex w-full items-center justify-center rounded-full bg-slate-900 px-5 py-2.5 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600"
              >
                Request a New Reset Link
              </Link>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="mt-6 space-y-4">
              {error && (
                <div className="rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/60 dark:text-rose-200">
                  {error}
                </div>
              )}

              <div>
                <label htmlFor="reset-pass" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                  New password (min 8 chars, upper, lower &amp; number)
                </label>
                <div className="relative mt-1.5">
                  <input
                    id="reset-pass"
                    type={showPass ? 'text' : 'password'}
                    required
                    minLength={8}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    className="w-full rounded-xl border border-slate-200 bg-slate-50 py-2.5 pl-3.5 pr-10 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                  />
                  <button
                    type="button"
                    onClick={() => setShowPass((v) => !v)}
                    aria-label="Toggle password visibility"
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 cursor-pointer"
                  >
                    {showPass ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
              </div>

              <div>
                <label htmlFor="reset-confirm" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                  Confirm new password
                </label>
                <input
                  id="reset-confirm"
                  type={showPass ? 'text' : 'password'}
                  required
                  minLength={8}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  className="mt-1.5 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="flex w-full items-center justify-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
              >
                <Lock className="h-4 w-4" />
                {submitting ? 'Updating Password...' : 'Reset Password'}
              </button>
            </form>
          )}
        </div>
      </div>
    </div>
  )
}
