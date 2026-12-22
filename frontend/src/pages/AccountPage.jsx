import { useEffect, useState } from 'react'
import {
  Package,
  UserCheck,
  ChevronDown,
  ChevronUp,
  XCircle,
  CreditCard,
  RefreshCw,
} from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { useStore } from '../context/StoreContext'
import { api } from '../lib/api'
import {
  ORDER_STATUS_META,
  formatCurrency,
  formatDateTime,
  generateIdempotencyKey,
  getOrderPaymentStatus,
  getOrderPaymentStatusMeta,
  getPaymentDisplayMeta,
  getPaymentLabel,
  getRefundStatusMeta,
  sortPaymentAttempts,
} from '../lib/constants'
import { executeRazorpayPayment } from '../lib/razorpay'
import { EmptyState, ErrorBanner } from '../components/States'

const TIMELINE_STEPS = ['PENDING', 'CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED']

export default function AccountPage() {
  const { user, updateUser } = useAuth()
  const { orders, ordersLoading, ordersError, refreshMyOrders, refreshProducts, refreshNotifications, notify } = useStore()

  const [tab, setTab] = useState('orders')
  const [expandedOrderId, setExpandedOrderId] = useState(null)
  const [orderPayments, setOrderPayments] = useState({})
  const [cancellingId, setCancellingId] = useState(null)
  const [retryingOrderId, setRetryingOrderId] = useState(null)

  const [profile, setProfile] = useState({
    firstname: user?.firstname || '',
    lastname: user?.lastname || '',
    street: user?.address?.street || '',
    houseNumber: user?.address?.houseNumber || '',
    zipCode: user?.address?.zipCode || '',
  })
  const [savingProfile, setSavingProfile] = useState(false)

  useEffect(() => {
    refreshMyOrders({ silent: false })
  }, [refreshMyOrders])

  useEffect(() => {
    if (user) {
      setProfile({
        firstname: user.firstname || '',
        lastname: user.lastname || '',
        street: user.address?.street || '',
        houseNumber: user.address?.houseNumber || '',
        zipCode: user.address?.zipCode || '',
      })
    }
  }, [user])

  async function toggleOrderDetails(orderId) {
    if (expandedOrderId === orderId) {
      setExpandedOrderId(null)
      return
    }
    setExpandedOrderId(orderId)
    if (!orderPayments[orderId]) {
      try {
        const list = await api.getPaymentsByOrder(orderId)
        setOrderPayments((prev) => ({ ...prev, [orderId]: Array.isArray(list) ? list : [] }))
      } catch {
        setOrderPayments((prev) => ({ ...prev, [orderId]: [] }))
      }
    }
  }

  async function handleCancelOrder(orderId) {
    setCancellingId(orderId)
    try {
      const updated = await api.cancelOrder(orderId, 'Cancelled by customer')
      const refundStatus = String(updated?.refundStatus || '').toUpperCase()
      if (updated?.status === 'CANCELLED' && refundStatus === 'REFUNDED') {
        notify(`Order cancelled, refund confirmed${updated.refundId ? ` (${updated.refundId})` : ''}, and inventory restored.`)
      } else if (refundStatus === 'REFUND_PENDING' || refundStatus === 'REFUND_PROCESSING') {
        const label = refundStatus === 'REFUND_PROCESSING' ? 'Refund Processing' : 'Refund Pending'
        notify(`${label}${updated.refundId ? ` (${updated.refundId})` : ''}. Order will be marked refunded once Razorpay confirms.`)
      } else if (updated?.status === 'CANCELLED') {
        notify('Order cancelled and reserved inventory restored.')
      } else {
        notify('Order cancellation updated.')
      }
      await Promise.all([
        refreshMyOrders({ silent: true }),
        refreshProducts({ silent: true }),
        refreshNotifications(),
      ])
      const list = await api.getPaymentsByOrder(orderId).catch(() => [])
      setOrderPayments((prev) => ({ ...prev, [orderId]: Array.isArray(list) ? list : [] }))
    } catch (err) {
      notify(err.message || 'Unable to cancel order and process refund.', 'error')
      await Promise.all([
        refreshMyOrders({ silent: true }),
        refreshProducts({ silent: true }),
        refreshNotifications(),
      ])
      const list = await api.getPaymentsByOrder(orderId).catch(() => [])
      setOrderPayments((prev) => ({ ...prev, [orderId]: Array.isArray(list) ? list : [] }))
    } finally {
      setCancellingId(null)
    }
  }

  async function handleRetryRazorpayOrder(order) {
    if (!order?.id || retryingOrderId) return
    setRetryingOrderId(order.id)
    try {
      const result = await executeRazorpayPayment({
        order,
        user,
        retry: true,
        idempotencyKey: generateIdempotencyKey(),
      })
      if (result.outcome === 'succeeded') {
        notify(`Payment verified! Order ${order.reference} confirmed.`)
      } else {
        notify(result.reason || 'Razorpay payment was not completed.', 'error')
      }
      await Promise.all([
        refreshMyOrders({ silent: true }),
        refreshProducts({ silent: true }),
        refreshNotifications(),
      ])
      const list = await api.getPaymentsByOrder(order.id).catch(() => [])
      setOrderPayments((prev) => ({ ...prev, [order.id]: Array.isArray(list) ? list : [] }))
    } catch (err) {
      notify(err.message || 'Unable to retry Razorpay payment', 'error')
    } finally {
      setRetryingOrderId(null)
    }
  }

  async function handleSaveProfile(e) {
    e.preventDefault()
    setSavingProfile(true)
    try {
      const updated = await api.updateMe({
        firstname: profile.firstname.trim(),
        lastname: profile.lastname.trim(),
        address: {
          street: profile.street.trim(),
          houseNumber: profile.houseNumber.trim(),
          zipCode: profile.zipCode.trim(),
        },
      })
      updateUser(updated)
      notify('Profile & address updated cleanly')
    } catch (err) {
      notify(err.message || 'Failed to update profile', 'error')
    } finally {
      setSavingProfile(false)
    }
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6 lg:px-8 animate-fade-in">
      <div className="mb-8 flex flex-wrap items-end justify-between gap-4">
        <div>
          <span className="text-xs font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
            Personal Account
          </span>
          <h1 className="mt-1 font-display text-3xl font-bold text-slate-900 dark:text-white">
            {user?.firstname} {user?.lastname}
          </h1>
          <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
            {user?.email} · Role: <span className="font-semibold">{user?.role}</span>
          </p>
        </div>

        <div className="flex gap-2">
          {[
            { id: 'orders', label: `My Orders (${orders.length})`, icon: Package },
            { id: 'profile', label: 'Profile & Address', icon: UserCheck },
          ].map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => setTab(t.id)}
              className={`inline-flex items-center gap-1.5 rounded-full px-4 py-2 text-xs font-semibold transition cursor-pointer ${
                tab === t.id
                  ? 'bg-slate-900 text-white dark:bg-blue-600'
                  : 'border border-slate-200 bg-white text-slate-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200'
              }`}
            >
              <t.icon className="h-3.5 w-3.5" />
              {t.label}
            </button>
          ))}
        </div>
      </div>

      {tab === 'profile' ? (
        <form
          onSubmit={handleSaveProfile}
          className="max-w-xl rounded-2xl border border-slate-200 bg-white p-6 space-y-4 dark:border-slate-800 dark:bg-slate-900"
        >
          <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
            Profile &amp; Shipping Address
          </h2>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="prof-first" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                First name
              </label>
              <input
                id="prof-first"
                type="text"
                required
                value={profile.firstname}
                onChange={(e) => setProfile((p) => ({ ...p, firstname: e.target.value }))}
                className="mt-1 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
            <div>
              <label htmlFor="prof-last" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                Last name
              </label>
              <input
                id="prof-last"
                type="text"
                required
                value={profile.lastname}
                onChange={(e) => setProfile((p) => ({ ...p, lastname: e.target.value }))}
                className="mt-1 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div className="sm:col-span-2">
              <label htmlFor="prof-street" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                Street
              </label>
              <input
                id="prof-street"
                type="text"
                value={profile.street}
                onChange={(e) => setProfile((p) => ({ ...p, street: e.target.value }))}
                className="mt-1 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
            <div>
              <label htmlFor="prof-no" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
                No. / Apt
              </label>
              <input
                id="prof-no"
                type="text"
                value={profile.houseNumber}
                onChange={(e) => setProfile((p) => ({ ...p, houseNumber: e.target.value }))}
                className="mt-1 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
          </div>

          <div>
            <label htmlFor="prof-zip" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
              ZIP / Postal code
            </label>
            <input
              id="prof-zip"
              type="text"
              value={profile.zipCode}
              onChange={(e) => setProfile((p) => ({ ...p, zipCode: e.target.value }))}
              className="mt-1 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
          </div>

          <button
            type="submit"
            disabled={savingProfile}
            className="rounded-full bg-slate-900 px-6 py-2.5 text-sm font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
          >
            {savingProfile ? 'Saving...' : 'Save Changes'}
          </button>
        </form>
      ) : (
        <div className="space-y-4">
          <div className="flex justify-end">
            <button
              type="button"
              onClick={() => refreshMyOrders({ silent: false })}
              className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 cursor-pointer"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Refresh Orders
            </button>
          </div>

          {ordersLoading ? (
            <div className="h-48 animate-pulse rounded-2xl bg-slate-200 dark:bg-slate-800" />
          ) : ordersError ? (
            <ErrorBanner message={ordersError} onRetry={() => refreshMyOrders()} />
          ) : orders.length === 0 ? (
            <EmptyState
              icon={Package}
              title="No orders placed yet"
              description="Your order history, live fulfillment timeline, and payment receipts will appear here."
            />
          ) : (
            orders.map((order) => {
              const meta = ORDER_STATUS_META[order.status] || ORDER_STATUS_META.CONFIRMED
              const refundMeta = getRefundStatusMeta(order.refundStatus)
              const orderPaymentStatus = getOrderPaymentStatus(order)
              const orderPaymentMeta = !refundMeta ? getOrderPaymentStatusMeta(order) : null
              const cancellable = ['PENDING', 'CONFIRMED', 'PROCESSING'].includes(order.status)
              const refundInFlight = ['REFUND_PENDING', 'REFUND_PROCESSING'].includes(order.refundStatus)
              const refundFailed = order.refundStatus === 'REFUND_FAILED'
              const expanded = expandedOrderId === order.id
              const timelineIdx = TIMELINE_STEPS.indexOf(order.status)
              const payments = sortPaymentAttempts(orderPayments[order.id] || [], order.paymentId)
              const succeededCount = payments.filter((p) => p.status === 'SUCCEEDED').length
              const failedCount = payments.filter((p) => p.status === 'FAILED').length

              return (
                <div
                  key={order.id}
                  className="overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900"
                >
                  <div className="flex flex-wrap items-center justify-between gap-4 p-5">
                    <div>
                      <div className="flex flex-wrap items-center gap-2.5">
                        <span className="font-display text-base font-bold text-slate-900 dark:text-white">
                          {order.reference}
                        </span>
                        <span className={`rounded-full border px-2.5 py-0.5 text-xs font-semibold ${meta.badgeClass}`}>
                          {meta.label}
                        </span>
                        {orderPaymentMeta && orderPaymentStatus !== 'FAILED' && (
                          <span className={`rounded-full border px-2.5 py-0.5 text-xs font-semibold ${orderPaymentMeta.badgeClass}`}>
                            {orderPaymentMeta.label}
                          </span>
                        )}
                        {refundMeta && (
                          <span className={`rounded-full border px-2.5 py-0.5 text-xs font-semibold ${refundMeta.badgeClass}`}>
                            {refundMeta.label}
                          </span>
                        )}
                        {order.couponCode && (
                          <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-[11px] font-semibold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                            Coupon: {order.couponCode}
                          </span>
                        )}
                      </div>
                      <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                        Order #{order.id} · {formatDateTime(order.createdDate)} · {getPaymentLabel(order.paymentMethod)}
                      </p>
                      {order.refundId && (
                        <p className="mt-1 font-mono text-[11px] text-slate-600 dark:text-slate-300 break-all">
                          Refund ID: {order.refundId}
                          {order.refundAmount ? ` · ${formatCurrency(order.refundAmount)}` : ''}
                          {order.refundedAt ? ` · ${formatDateTime(order.refundedAt)}` : ''}
                        </p>
                      )}
                      {order.refundError && refundFailed && (
                        <p className="mt-1 text-xs font-medium text-rose-600 dark:text-rose-400">
                          Refund Error: {order.refundError}
                        </p>
                      )}
                      {order.failureReason && !refundFailed && (
                        <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">
                          Note: {order.failureReason}
                        </p>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-2 sm:gap-3">
                      <div className="text-right">
                        <div className="font-display text-lg font-bold text-slate-900 dark:text-white tabular-nums">
                          {formatCurrency(order.totalAmount ?? order.subtotalAmount)}
                        </div>
                        {Number(order.discountAmount) > 0 && (
                          <div className="text-[11px] text-emerald-600 dark:text-emerald-400">
                            Saved {formatCurrency(order.discountAmount)}
                          </div>
                        )}
                      </div>

                      {order.paymentMethod === 'RAZORPAY' && ['PENDING', 'PAYMENT_FAILED'].includes(order.status) && (
                        <button
                          type="button"
                          disabled={retryingOrderId === order.id}
                          onClick={() => handleRetryRazorpayOrder(order)}
                          className="inline-flex items-center gap-1 rounded-full bg-blue-600 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
                        >
                          <CreditCard className="h-3.5 w-3.5" />
                          {retryingOrderId === order.id
                            ? 'Opening Razorpay...'
                            : order.status === 'PAYMENT_FAILED'
                              ? 'Retry Payment'
                              : 'Complete Payment'}
                        </button>
                      )}

                      {cancellable && (
                        <button
                          type="button"
                          disabled={cancellingId === order.id}
                          onClick={() => handleCancelOrder(order.id)}
                          className={`inline-flex items-center gap-1 rounded-full border px-3.5 py-1.5 text-xs font-semibold disabled:opacity-50 cursor-pointer ${
                            refundInFlight
                              ? 'border-amber-300 text-amber-800 hover:bg-amber-50 dark:border-amber-800 dark:text-amber-300 dark:hover:bg-amber-950/40'
                              : 'border-rose-200 text-rose-700 hover:bg-rose-50 dark:border-rose-800 dark:text-rose-300 dark:hover:bg-rose-950/40'
                          }`}
                        >
                          {refundInFlight ? <RefreshCw className="h-3.5 w-3.5" /> : <XCircle className="h-3.5 w-3.5" />}
                          {cancellingId === order.id
                            ? refundInFlight
                              ? 'Checking...'
                              : 'Processing...'
                            : refundInFlight
                              ? 'Check Refund Status'
                              : refundFailed
                                ? 'Retry Refund'
                                : 'Cancel'}
                        </button>
                      )}

                      <button
                        type="button"
                        onClick={() => toggleOrderDetails(order.id)}
                        className="inline-flex items-center gap-1 rounded-full border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 cursor-pointer"
                      >
                        Details
                        {expanded ? <ChevronUp className="h-3.5 w-3.5" /> : <ChevronDown className="h-3.5 w-3.5" />}
                      </button>
                    </div>
                  </div>

                  {timelineIdx >= 0 && (
                    <div className="border-t border-slate-100 bg-slate-50/50 px-5 py-3 dark:border-slate-800 dark:bg-slate-950/40">
                      <div className="flex items-center justify-between gap-2 overflow-x-auto text-[11px]">
                        {TIMELINE_STEPS.map((st, idx) => {
                          const done = idx <= timelineIdx
                          return (
                            <div key={st} className="flex items-center gap-1.5 shrink-0">
                              <span
                                className={`h-2.5 w-2.5 rounded-full ${
                                  done ? 'bg-blue-600' : 'bg-slate-300 dark:bg-slate-700'
                                }`}
                              />
                              <span
                                className={
                                  done
                                    ? 'font-semibold text-slate-900 dark:text-white'
                                    : 'text-slate-400 dark:text-slate-500'
                                }
                              >
                                {st}
                              </span>
                            </div>
                          )
                        })}
                      </div>
                    </div>
                  )}

                  {expanded && (
                    <div className="border-t border-slate-200 bg-slate-50/40 p-5 space-y-4 dark:border-slate-800 dark:bg-slate-950/30">
                      <div>
                        <h3 className="text-xs font-bold uppercase tracking-wider text-slate-500">
                          Order Items
                        </h3>
                        <div className="mt-2 divide-y divide-slate-200 rounded-xl border border-slate-200 bg-white dark:divide-slate-800 dark:border-slate-800 dark:bg-slate-900">
                          {(order.orderLines || []).map((line) => (
                            <div key={line.id} className="flex items-center justify-between px-4 py-2.5 text-xs">
                              <div>
                                <span className="font-semibold text-slate-900 dark:text-white">
                                  {line.productName || `Product #${line.productId}`}
                                </span>
                                <span className="ml-2 text-slate-500">
                                  × {line.quantity} @ {formatCurrency(line.unitPrice)}
                                </span>
                              </div>
                              <span className="font-bold text-slate-900 dark:text-white tabular-nums">
                                {formatCurrency(line.lineTotal)}
                              </span>
                            </div>
                          ))}
                        </div>
                      </div>

                      <div>
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <h3 className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-slate-500">
                            <CreditCard className="h-3.5 w-3.5" />
                            Payment Attempts ({payments.length})
                          </h3>
                          {payments.length > 1 && (
                            <span className="text-[11px] text-slate-500 dark:text-slate-400">
                              {succeededCount} succeeded · {failedCount} failed
                            </span>
                          )}
                        </div>
                        {payments.length === 0 ? (
                          <p className="mt-1 text-xs text-slate-500">No payment records linked.</p>
                        ) : (
                          <div className="mt-2 grid gap-2 sm:grid-cols-2">
                            {payments.map((pay) => {
                              const payBadgeMeta = getPaymentDisplayMeta(pay)
                              const isActivePayment = (order.paymentId != null && pay.id === order.paymentId)
                                || (orderPaymentStatus === 'PAID' && pay.status === 'SUCCEEDED')
                              const isPriorFailed = orderPaymentStatus === 'PAID' && pay.status === 'FAILED'
                              return (
                                <div
                                  key={pay.id}
                                  className={`rounded-xl border bg-white p-3 text-xs dark:bg-slate-900 ${
                                    isActivePayment
                                      ? 'border-emerald-200 dark:border-emerald-900/70'
                                      : 'border-slate-200 dark:border-slate-800'
                                  }`}
                                >
                                  <div className="flex items-center justify-between gap-2">
                                    <span className="font-mono font-semibold text-slate-900 dark:text-white truncate">
                                      {pay.transactionId}
                                    </span>
                                    {payBadgeMeta ? (
                                      <span className={`rounded-full border px-2 py-0.5 text-[10px] font-bold shrink-0 ${payBadgeMeta.badgeClass}`}>
                                        {payBadgeMeta.label}
                                      </span>
                                    ) : (
                                      <span className="font-bold shrink-0">{pay.status}</span>
                                    )}
                                  </div>
                                  <p className="mt-1 text-slate-500 dark:text-slate-400">
                                    {formatCurrency(pay.amount)} · {pay.providerName} · {formatDateTime(pay.createdDate)}
                                    {isActivePayment && ' · Order payment'}
                                    {isPriorFailed && ' · Prior failed attempt'}
                                  </p>
                                  {pay.status === 'FAILED' && pay.failureReason && (
                                    <p className="mt-0.5 text-[11px] text-rose-600 dark:text-rose-400">
                                      {pay.failureReason}
                                    </p>
                                  )}
                                  {pay.refundId && (
                                    <p className="mt-0.5 font-mono text-[11px] text-slate-600 dark:text-slate-300">
                                      Refund: {pay.refundId}
                                      {pay.refundAmount ? ` (${formatCurrency(pay.refundAmount)})` : ''}
                                    </p>
                                  )}
                                  {pay.refundError && (
                                    <p className="mt-0.5 text-[11px] text-rose-600 dark:text-rose-400">
                                      Refund Error: {pay.refundError}
                                    </p>
                                  )}
                                  {pay.refundedAt && (
                                    <p className="mt-0.5 text-emerald-600 dark:text-emerald-400">
                                      Refunded: {formatDateTime(pay.refundedAt)}
                                    </p>
                                  )}
                                </div>
                              )
                            })}
                          </div>
                        )}
                      </div>
                    </div>
                  )}
                </div>
              )
            })
          )}
        </div>
      )}
    </div>
  )
}
