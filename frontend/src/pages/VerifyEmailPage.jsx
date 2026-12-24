import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { CheckCircle2, AlertCircle, Cpu, MailCheck } from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../context/AuthContext'

export default function VerifyEmailPage() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token') || ''
  const { isAuthenticated, refreshSession } = useAuth()

  const [status, setStatus] = useState(token ? 'verifying' : 'error')
  const [message, setMessage] = useState(token ? '' : 'Verification token is missing from the link.')
  const [resendEmail, setResendEmail] = useState('')
  const [resendMsg, setResendMsg] = useState('')

  useEffect(() => {
    if (!token) return
    let mounted = true
    api
      .verifyEmail(token)
      .then(async (res) => {
        if (!mounted) return
        setStatus('success')
        setMessage(res?.message || 'Your email address has been verified.')
        if (isAuthenticated && typeof refreshSession === 'function') {
          try {
            await refreshSession()
          } catch {
            // ignore silent refresh failure
          }
        }
      })
      .catch((err) => {
        if (!mounted) return
        setStatus('error')
        setMessage(err.message || 'Verification link is invalid or expired.')
      })
    return () => {
      mounted = false
    }
  }, [token, isAuthenticated, refreshSession])

  async function handleResend(e) {
    e.preventDefault()
    if (!resendEmail.trim()) return
    try {
      const res = await api.resendVerification({ email: resendEmail.trim() })
      setResendMsg(res?.message || 'Verification link sent if account is unverified.')
    } catch (err) {
      setResendMsg(err.message || 'Please wait before requesting another email.')
    }
  }

  return (
    <div className="flex min-h-[calc(100vh-140px)] items-center justify-center px-4 py-12 animate-fade-in">
      <div className="w-full max-w-md rounded-3xl border border-slate-200 bg-white p-8 shadow-xl dark:border-slate-800 dark:bg-slate-900">
        <div className="text-center">
          <div className="mx-auto inline-flex h-11 w-11 items-center justify-center rounded-2xl bg-slate-900 text-white dark:bg-blue-600">
            <Cpu className="h-5 w-5" />
          </div>
          <h1 className="mt-4 font-display text-2xl font-extrabold text-slate-900 dark:text-white">
            Email Verification
          </h1>
        </div>

        {status === 'verifying' && (
          <div className="mt-6 flex items-center justify-center gap-2 text-sm text-slate-600 dark:text-slate-300">
            <MailCheck className="h-5 w-5 animate-pulse text-blue-600" />
            Verifying your V DigitaL SpacE email address...
          </div>
        )}

        {status === 'success' && (
          <div className="mt-6 space-y-4 text-center">
            <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-xs text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/60 dark:text-emerald-200">
              <CheckCircle2 className="mx-auto mb-2 h-6 w-6" />
              {message}
            </div>
            <div className="flex gap-2">
              <Link
                to="/cart"
                className="flex-1 rounded-full bg-slate-900 py-2.5 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600"
              >
                Go to Checkout
              </Link>
              <Link
                to="/account"
                className="flex-1 rounded-full border border-slate-200 py-2.5 text-xs font-semibold text-slate-700 dark:border-slate-700 dark:text-slate-200"
              >
                My Account
              </Link>
            </div>
          </div>
        )}

        {status === 'error' && (
          <div className="mt-6 space-y-4">
            <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-center text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/60 dark:text-rose-200">
              <AlertCircle className="mx-auto mb-2 h-6 w-6" />
              {message}
            </div>
            <form onSubmit={handleResend} className="space-y-2.5 border-t border-slate-100 pt-4 dark:border-slate-800">
              <p className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                Request a fresh verification link
              </p>
              <div className="flex gap-2">
                <input
                  type="email"
                  required
                  value={resendEmail}
                  onChange={(e) => setResendEmail(e.target.value)}
                  placeholder="you@example.com"
                  className="flex-1 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <button
                  type="submit"
                  className="rounded-xl bg-slate-900 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
                >
                  Resend
                </button>
              </div>
              {resendMsg && (
                <p className="text-[11px] text-slate-600 dark:text-slate-300">{resendMsg}</p>
              )}
            </form>
          </div>
        )}
      </div>
    </div>
  )
}
