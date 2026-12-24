import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { RotateCcw, RefreshCw, ArrowRight, CheckCircle2, Clock, FileImage } from 'lucide-react'
import { api } from '../lib/api'
import { RETURN_STATUS_META, formatCurrency, formatDateTime } from '../lib/constants'
import { EmptyState, ErrorBanner } from '../components/States'

export default function ReturnsPage() {
  const [returns, setReturns] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadReturns = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const data = await api.getMyReturns()
      setReturns(Array.isArray(data) ? data : [])
    } catch (err) {
      setError(err.message || 'Unable to load your return requests.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadReturns()
  }, [loadReturns])

  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8 animate-fade-in">
      <div className="mb-8 flex flex-wrap items-center justify-between gap-4">
        <div>
          <span className="text-xs font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
            Reverse Logistics &amp; RMA
          </span>
          <h1 className="mt-1 font-display text-2xl sm:text-3xl font-bold text-slate-900 dark:text-white">
            Returns, Replacements &amp; Exchanges
          </h1>
          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
            Track pickup schedules, warehouse QC inspection, stock restocking, and refund settlements.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <Link
            to="/account"
            className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
          >
            Request Return from Orders
            <ArrowRight className="h-3.5 w-3.5" />
          </Link>
          <button
            type="button"
            onClick={loadReturns}
            className="inline-flex items-center gap-1.5 rounded-full bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
        </div>
      </div>

      {loading ? (
        <div className="space-y-3">
          {[1, 2].map((i) => (
            <div key={i} className="h-36 animate-pulse rounded-2xl bg-slate-200 dark:bg-slate-800" />
          ))}
        </div>
      ) : error ? (
        <ErrorBanner message={error} onRetry={loadReturns} />
      ) : returns.length === 0 ? (
        <EmptyState
          icon={RotateCcw}
          title="No return requests yet"
          description="You can initiate a return, replacement, or exchange within 14 days of delivery from My Orders in your Account."
          action={
            <Link
              to="/account"
              className="rounded-full bg-slate-900 px-5 py-2.5 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600"
            >
              Go to My Orders
            </Link>
          }
        />
      ) : (
        <div className="space-y-5">
          {returns.map((ret) => {
            const meta = RETURN_STATUS_META[ret.status] || { label: ret.status, badgeClass: 'bg-slate-100 text-slate-700' }
            return (
              <div
                key={ret.id}
                className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 space-y-4 dark:border-slate-800 dark:bg-slate-900"
              >
                <div className="flex flex-wrap items-start justify-between gap-4">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-sm font-bold text-slate-900 dark:text-white">
                        {ret.rmaNumber}
                      </span>
                      <span className={`rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${meta.badgeClass}`}>
                        {meta.label}
                      </span>
                      <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-[11px] font-semibold text-slate-700 dark:bg-slate-800 dark:text-slate-300">
                        {ret.resolutionType}
                      </span>
                    </div>
                    <p className="mt-1 text-xs font-semibold text-slate-800 dark:text-slate-200">
                      {ret.productName || `Product #${ret.productId}`} · Qty {ret.quantity} · Order {ret.orderReference}
                    </p>
                    <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
                      Reason: {String(ret.reasonCode || '').replace(/_/g, ' ')}
                      {ret.reasonDetails ? ` — ${ret.reasonDetails}` : ''}
                    </p>
                  </div>

                  <div className="text-right">
                    <div className="font-display text-lg font-bold text-slate-900 dark:text-white tabular-nums">
                      {formatCurrency(ret.refundAmount)}
                    </div>
                    <div className="text-[11px] text-slate-500 dark:text-slate-400">
                      Filed {formatDateTime(ret.createdAt)}
                    </div>
                  </div>
                </div>

                {(ret.pickupLabel || ret.refundReferenceId || ret.creditNoteNumber || ret.qcResult !== 'PENDING' || ret.evidenceUrl) && (
                  <div className="grid gap-2 rounded-xl border border-slate-100 bg-slate-50/70 p-3 text-xs sm:grid-cols-2 dark:border-slate-800 dark:bg-slate-950/40">
                    {ret.pickupLabel && (
                      <div>
                        <span className="font-semibold text-slate-600 dark:text-slate-400">Pickup Label:</span>{' '}
                        <span className="font-mono font-bold text-slate-900 dark:text-white">{ret.pickupLabel}</span>
                        {ret.pickupCarrier ? ` (${ret.pickupCarrier})` : ''}
                      </div>
                    )}
                    {ret.qcResult && ret.qcResult !== 'PENDING' && (
                      <div>
                        <span className="font-semibold text-slate-600 dark:text-slate-400">QC Inspection:</span>{' '}
                        <span className="font-bold">{ret.qcResult}</span>
                        {ret.qcNotes ? ` · ${ret.qcNotes}` : ''}
                      </div>
                    )}
                    {ret.refundReferenceId && (
                      <div>
                        <span className="font-semibold text-slate-600 dark:text-slate-400">Refund Ref:</span>{' '}
                        <span className="font-mono font-semibold text-emerald-700 dark:text-emerald-300">{ret.refundReferenceId}</span>
                      </div>
                    )}
                    {ret.creditNoteNumber && (
                      <div>
                        <span className="font-semibold text-slate-600 dark:text-slate-400">Credit Note:</span>{' '}
                        <span className="font-mono font-semibold text-slate-900 dark:text-white">{ret.creditNoteNumber}</span>
                      </div>
                    )}
                    {ret.evidenceUrl && (
                      <div className="flex items-center gap-1.5">
                        <FileImage className="h-3.5 w-3.5 text-blue-600" />
                        <a
                          href={ret.evidenceUrl}
                          target="_blank"
                          rel="noreferrer"
                          className="font-semibold text-blue-600 hover:underline dark:text-blue-400"
                        >
                          View Uploaded Evidence
                        </a>
                      </div>
                    )}
                  </div>
                )}

                {Array.isArray(ret.timeline) && ret.timeline.length > 0 && (
                  <div className="border-t border-slate-100 pt-3 dark:border-slate-800">
                    <h2 className="text-[11px] font-bold uppercase tracking-wider text-slate-500">
                      Status Timeline
                    </h2>
                    <div className="mt-2 space-y-1.5">
                      {ret.timeline.map((step) => (
                        <div key={step.id} className="flex items-start gap-2 text-xs">
                          {step.toStatus === 'COMPLETED' || step.toStatus === 'REFUNDED' || step.toStatus === 'REPLACEMENT_SHIPPED' ? (
                            <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-600" />
                          ) : (
                            <Clock className="mt-0.5 h-3.5 w-3.5 shrink-0 text-blue-600" />
                          )}
                          <div>
                            <span className="font-semibold text-slate-900 dark:text-white">{step.toStatus}</span>
                            {step.notes && <span className="ml-1.5 text-slate-600 dark:text-slate-300">— {step.notes}</span>}
                            <span className="ml-2 text-[11px] text-slate-400">{formatDateTime(step.createdAt)}</span>
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}
