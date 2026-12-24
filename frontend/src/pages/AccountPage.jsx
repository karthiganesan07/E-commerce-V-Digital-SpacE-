import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  Package,
  UserCheck,
  ChevronDown,
  ChevronUp,
  XCircle,
  CreditCard,
  RefreshCw,
  FileText,
  Download,
  Search,
  RotateCcw,
  MapPin,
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
  const store = useStore()
  const { orders, ordersLoading, ordersError, refreshMyOrders, refreshProducts, refreshNotifications, notify } = store
  const addManyToCart = store.addManyToCart
  const addToCart = store.addToCart
  const setCartOpen = store.setCartOpen
  const catalogProducts = store.products || []

  const [tab, setTab] = useState('orders')
  const [orderSearch, setOrderSearch] = useState('')
  const [orderFilter, setOrderFilter] = useState('ALL')
  const [expandedOrderId, setExpandedOrderId] = useState(null)
  const [orderPayments, setOrderPayments] = useState({})
  const [cancellingId, setCancellingId] = useState(null)
  const [retryingOrderId, setRetryingOrderId] = useState(null)
  const [invoices, setInvoices] = useState([])
  const [invoicesLoading, setInvoicesLoading] = useState(false)
  const [invoicesError, setInvoicesError] = useState(null)
  const [orderInvoices, setOrderInvoices] = useState({})
  const [invoiceBusyKey, setInvoiceBusyKey] = useState(null)

  async function refreshMyInvoices() {
    setInvoicesLoading(true)
    setInvoicesError(null)
    try {
      const list = await api.getMyInvoices()
      const arr = Array.isArray(list) ? list : []
      setInvoices(arr)
      const mapped = {}
      arr.forEach((inv) => {
        if (inv?.orderId != null) mapped[inv.orderId] = inv
      })
      setOrderInvoices((prev) => ({ ...prev, ...mapped }))
    } catch (err) {
      setInvoicesError(err.message || 'Unable to load invoices.')
    } finally {
      setInvoicesLoading(false)
    }
  }

  const [profile, setProfile] = useState({
    firstname: user?.firstname || '',
    lastname: user?.lastname || '',
    street: user?.address?.street || '',
    houseNumber: user?.address?.houseNumber || '',
    zipCode: user?.address?.zipCode || '',
  })
  const [savingProfile, setSavingProfile] = useState(false)
  const [addresses, setAddresses] = useState([])
  const [addressForm, setAddressForm] = useState({
    id: null, label: 'HOME', recipientName: '', phone: '', houseNumber: '',
    street: '', addressLine2: '', city: '', state: '', stateCode: '29', zipCode: '', country: 'India', isDefault: false,
  })
  const [savingAddress, setSavingAddress] = useState(false)
  const [restockAlerts, setRestockAlerts] = useState([])
  const [returnTarget, setReturnTarget] = useState(null)
  const [returnForm, setReturnForm] = useState({
    orderLineId: '', quantity: 1, resolutionType: 'REFUND', reasonCode: 'DEFECTIVE_OR_DAMAGED',
    reasonDetails: '', evidenceUrl: '',
  })
  const [uploadingEvidence, setUploadingEvidence] = useState(false)
  const [submittingReturn, setSubmittingReturn] = useState(false)

  useEffect(() => {
    if (typeof api.getMyAddresses === 'function') {
      api.getMyAddresses().then((l) => setAddresses(Array.isArray(l) ? l : [])).catch(() => {})
    }
    if (typeof api.getMyRestockAlerts === 'function') {
      api.getMyRestockAlerts().then((l) => setRestockAlerts(Array.isArray(l) ? l : [])).catch(() => {})
    }
  }, [])

  useEffect(() => {
    refreshMyOrders({ silent: false })
  }, [refreshMyOrders])

  useEffect(() => {
    if (tab === 'invoices') {
      refreshMyInvoices()
    }
  }, [tab])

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
    if (orderInvoices[orderId] === undefined) {
      try {
        const inv = await api.getInvoiceByOrder(orderId)
        setOrderInvoices((prev) => ({ ...prev, [orderId]: inv || null }))
      } catch {
        setOrderInvoices((prev) => ({ ...prev, [orderId]: null }))
      }
    }
  }

  async function handleDownloadOrderInvoice(orderId) {
    setInvoiceBusyKey(`inv-${orderId}`)
    try {
      let inv = orderInvoices[orderId]
      if (!inv?.id) {
        inv = await api.generateInvoice(orderId)
        setOrderInvoices((prev) => ({ ...prev, [orderId]: inv }))
        setInvoices((prev) => {
          const filtered = prev.filter((x) => x.id !== inv.id)
          return [inv, ...filtered]
        })
      }
      await api.downloadInvoicePdf(inv.id, inv.invoiceNumber)
      notify(`Downloaded GST Invoice ${inv.invoiceNumber}`)
    } catch (err) {
      notify(err.message || 'Unable to generate or download GST invoice.', 'error')
    } finally {
      setInvoiceBusyKey(null)
    }
  }

  async function handleDownloadOrderCreditNote(orderId) {
    setInvoiceBusyKey(`cn-${orderId}`)
    try {
      const cn = await api.generateCreditNote(orderId)
      await api.downloadCreditNotePdf(cn.id, cn.creditNoteNumber)
      notify(`Downloaded Credit Note ${cn.creditNoteNumber}`)
      refreshMyInvoices()
    } catch (err) {
      notify(err.message || 'Unable to generate or download credit note.', 'error')
    } finally {
      setInvoiceBusyKey(null)
    }
  }

  async function handleDownloadExistingInvoice(inv) {
    setInvoiceBusyKey(`inv-id-${inv.id}`)
    try {
      await api.downloadInvoicePdf(inv.id, inv.invoiceNumber)
      notify(`Downloaded ${inv.invoiceNumber}.pdf`)
    } catch (err) {
      notify(err.message || 'Invoice PDF download failed.', 'error')
    } finally {
      setInvoiceBusyKey(null)
    }
  }

  async function handleDownloadExistingCreditNote(cn) {
    setInvoiceBusyKey(`cn-id-${cn.id}`)
    try {
      await api.downloadCreditNotePdf(cn.id, cn.creditNoteNumber)
      notify(`Downloaded ${cn.creditNoteNumber}.pdf`)
    } catch (err) {
      notify(err.message || 'Credit note PDF download failed.', 'error')
    } finally {
      setInvoiceBusyKey(null)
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

  const safeOrders = Array.isArray(orders) ? orders : []

  const orderFilterCounts = useMemo(() => {
    const counts = { ALL: safeOrders.length, ACTIVE: 0, DELIVERED: 0, CANCELLED: 0 }
    safeOrders.forEach((o) => {
      if (o.status === 'DELIVERED') counts.DELIVERED += 1
      else if (o.status === 'CANCELLED') counts.CANCELLED += 1
      else counts.ACTIVE += 1
    })
    return counts
  }, [safeOrders])

  const filteredOrders = useMemo(() => {
    const q = orderSearch.trim().toLowerCase()
    return safeOrders.filter((o) => {
      if (orderFilter === 'DELIVERED' && o.status !== 'DELIVERED') return false
      if (orderFilter === 'CANCELLED' && o.status !== 'CANCELLED') return false
      if (orderFilter === 'ACTIVE' && (o.status === 'DELIVERED' || o.status === 'CANCELLED')) return false
      if (!q) return true
      const matchRef = String(o.reference || '').toLowerCase().includes(q)
      const matchId = String(o.id || '').includes(q)
      const matchItem = (o.orderLines || []).some((l) => String(l.productName || '').toLowerCase().includes(q))
      return matchRef || matchId || matchItem
    })
  }, [safeOrders, orderSearch, orderFilter])

  function handleBuyAgain(order) {
    const lines = order?.orderLines || []
    if (lines.length === 0) return
    const entries = lines.map((line) => {
      const live = catalogProducts.find((p) => Number(p.id) === Number(line.productId))
      return {
        product: live || {
          id: line.productId,
          name: line.productName || `Product #${line.productId}`,
          price: Number(line.unitPrice || 0),
          availableQuantity: Number(line.quantity || 1),
        },
        quantity: Number(line.quantity || 1),
      }
    })
    if (typeof addManyToCart === 'function') {
      const res = addManyToCart(entries)
      if (res?.skippedCount > 0) {
        notify?.(`Added ${res.addedCount} item(s); ${res.skippedCount} out of stock skipped.`, 'info')
      }
    } else if (typeof addToCart === 'function') {
      entries.forEach((e) => addToCart(e.product, e.quantity))
    }
    setCartOpen?.(true)
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8 animate-fade-in">
      <div className="mb-8 flex flex-wrap items-end justify-between gap-5">
        <div className="flex items-center gap-4">
          <div className="flex h-14 w-14 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-slate-900 to-blue-700 font-display text-xl font-extrabold text-white shadow-md dark:from-blue-600 dark:to-indigo-600">
            {`${user?.firstname?.[0] || ''}${user?.lastname?.[0] || ''}`.toUpperCase() || 'U'}
          </div>
          <div>
            <span className="text-xs font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
              Personal Account
            </span>
            <h1 className="mt-0.5 font-display text-2xl sm:text-3xl font-bold text-slate-900 dark:text-white">
              {user?.firstname} {user?.lastname}
            </h1>
            <p className="mt-0.5 flex flex-wrap items-center gap-2 text-xs sm:text-sm text-slate-500 dark:text-slate-400">
              <span>{user?.email}</span>
              <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider text-slate-700 dark:bg-slate-800 dark:text-slate-300">
                {user?.role}
              </span>
              {user?.emailVerified === false ? (
                <button
                  type="button"
                  onClick={async () => {
                    try {
                      const r = await api.resendMyVerification()
                      notify(r?.message || 'Verification email sent.')
                    } catch (err) {
                      notify(err.message || 'Unable to resend verification email.', 'error')
                    }
                  }}
                  className="rounded-full bg-amber-100 px-2.5 py-0.5 text-[10px] font-bold text-amber-800 hover:bg-amber-200 dark:bg-amber-950/60 dark:text-amber-300 cursor-pointer"
                >
                  Unverified · Resend Link
                </button>
              ) : (
                <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-bold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                  Verified Email
                </span>
              )}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          {[
            { id: 'orders', label: `My Orders (${(orders || []).length})`, icon: Package },
            { id: 'invoices', label: 'Invoices & Billing', icon: FileText },
            { id: 'addresses', label: `Addresses (${addresses.length})`, icon: MapPin },
            { id: 'alerts', label: `Stock Alerts (${restockAlerts.length})`, icon: RefreshCw },
            { id: 'profile', label: 'Profile', icon: UserCheck },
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

      {/* Account Overview KPI Strip */}
      <div className="mb-8 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-2xl border border-slate-200/80 bg-white/95 p-5 studio-surface transition hover:-translate-y-0.5 hover:border-blue-300 dark:border-slate-800 dark:bg-slate-900/90">
          <div className="flex items-center justify-between text-xs font-medium text-slate-500 dark:text-slate-400">
            <span>Order Count</span>
            <Package className="h-4 w-4 text-blue-600 dark:text-blue-400" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 dark:text-white tabular-nums">
            {(orders || []).length}
          </p>
        </div>
        <div className="rounded-2xl border border-slate-200/80 bg-white/95 p-5 studio-surface transition hover:-translate-y-0.5 hover:border-emerald-300 dark:border-slate-800 dark:bg-slate-900/90">
          <div className="flex items-center justify-between text-xs font-medium text-slate-500 dark:text-slate-400">
            <span>Active &amp; Completed</span>
            <UserCheck className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 dark:text-white tabular-nums">
            {(orders || []).filter((o) => !['CANCELLED', 'FAILED', 'PAYMENT_FAILED'].includes(String(o?.status || '').toUpperCase())).length}
          </p>
        </div>
        <div className="rounded-2xl border border-slate-200/80 bg-white/95 p-5 studio-surface transition hover:-translate-y-0.5 hover:border-amber-300 dark:border-slate-800 dark:bg-slate-900/90">
          <div className="flex items-center justify-between text-xs font-medium text-slate-500 dark:text-slate-400">
            <span>Cancelled Orders</span>
            <FileText className="h-4 w-4 text-amber-600 dark:text-amber-400" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 dark:text-white tabular-nums">
            {(orders || []).filter((o) => String(o?.status || '').toUpperCase() === 'CANCELLED').length}
          </p>
        </div>
        <div className="rounded-2xl border border-slate-200/80 bg-gradient-to-br from-slate-900 via-slate-900 to-blue-950 p-5 text-white studio-surface transition hover:-translate-y-0.5 dark:border-blue-900/60">
          <div className="flex items-center justify-between text-xs font-medium text-slate-300">
            <span>Total Spend</span>
            <span className="rounded-full bg-white/10 px-2 py-0.5 text-[10px] font-semibold">INR</span>
          </div>
          <p className="mt-2 font-display text-2xl font-bold tabular-nums">
            {formatCurrency(
              (orders || [])
                .filter((o) => String(o?.status || '').toUpperCase() !== 'CANCELLED')
                .reduce((sum, o) => sum + Number(o?.totalAmount ?? o?.amount ?? 0), 0)
            )}
          </p>
        </div>
      </div>

      {tab === 'invoices' ? (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                GST Invoices &amp; Credit Notes
              </h2>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Download official tax invoices for paid orders and credit notes for confirmed refunds.
              </p>
            </div>
            <button
              type="button"
              onClick={refreshMyInvoices}
              className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 cursor-pointer"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Refresh Invoices
            </button>
          </div>

          {invoicesLoading ? (
            <div className="h-44 animate-pulse rounded-2xl bg-slate-200 dark:bg-slate-800" />
          ) : invoicesError ? (
            <ErrorBanner message={invoicesError} onRetry={refreshMyInvoices} />
          ) : invoices.length === 0 ? (
            <EmptyState
              icon={FileText}
              title="No invoices generated yet"
              description="Open Details on any paid order in My Orders and click Download GST Invoice (PDF) to generate and save your invoice."
            />
          ) : (
            invoices.map((inv) => (
              <div
                key={inv.id}
                className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 space-y-4 dark:border-slate-800 dark:bg-slate-900"
              >
                <div className="flex flex-wrap items-start justify-between gap-4">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-sm font-bold text-slate-900 dark:text-white">
                        {inv.invoiceNumber}
                      </span>
                      <span className="rounded-full border border-blue-200 bg-blue-50 px-2.5 py-0.5 text-[11px] font-semibold text-blue-700 dark:border-blue-900 dark:bg-blue-950/60 dark:text-blue-300">
                        {inv.supplyType === 'INTER_STATE' ? 'IGST' : 'CGST + SGST'} · {inv.gstRate}%
                      </span>
                    </div>
                    <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                      Order {inv.orderReference} (#{inv.orderId}) · Issued {formatDateTime(inv.invoiceDate)}
                    </p>
                    <p className="mt-1 text-xs text-slate-600 dark:text-slate-300 tabular-nums">
                      Taxable: {formatCurrency(inv.taxableAmount)} ·{' '}
                      {inv.supplyType === 'INTER_STATE'
                        ? `IGST: ${formatCurrency(inv.igstAmount)}`
                        : `CGST: ${formatCurrency(inv.cgstAmount)} · SGST: ${formatCurrency(inv.sgstAmount)}`}{' '}
                      · Total Tax: {formatCurrency(inv.totalTaxAmount)}
                    </p>
                    {inv.sellerGstin && (
                      <p className="mt-0.5 font-mono text-[11px] text-slate-500 dark:text-slate-400">
                        Seller GSTIN: {inv.sellerGstin}
                      </p>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-3">
                    <div className="text-right">
                      <div className="font-display text-lg font-bold text-slate-900 dark:text-white tabular-nums">
                        {formatCurrency(inv.grandTotal)}
                      </div>
                      <div className="text-[11px] text-slate-500">{inv.paymentStatus}</div>
                    </div>
                    <button
                      type="button"
                      disabled={invoiceBusyKey === `inv-id-${inv.id}`}
                      onClick={() => handleDownloadExistingInvoice(inv)}
                      className="inline-flex items-center gap-1.5 rounded-full bg-slate-900 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
                    >
                      <Download className="h-3.5 w-3.5" />
                      {invoiceBusyKey === `inv-id-${inv.id}` ? 'Downloading...' : 'Download PDF'}
                    </button>
                  </div>
                </div>

                {Array.isArray(inv.creditNotes) && inv.creditNotes.length > 0 && (
                  <div className="space-y-2 border-t border-slate-100 pt-3 dark:border-slate-800">
                    <h3 className="text-[11px] font-bold uppercase tracking-wider text-rose-600 dark:text-rose-400">
                      Credit Notes ({inv.creditNotes.length})
                    </h3>
                    {inv.creditNotes.map((cn) => (
                      <div
                        key={cn.id}
                        className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50/50 px-3.5 py-2.5 text-xs dark:border-rose-900/70 dark:bg-rose-950/30"
                      >
                        <div>
                          <div className="font-mono font-bold text-slate-900 dark:text-white">
                            {cn.creditNoteNumber}
                          </div>
                          <div className="text-slate-600 dark:text-slate-300">
                            Refund Ref: <span className="font-mono">{cn.refundReferenceId}</span> · Issued {formatDateTime(cn.issuedDate)}
                          </div>
                          <div className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                            Tax Adj: {formatCurrency(cn.totalTaxAdjustment)} · Refund: {formatCurrency(cn.refundAmount)}
                          </div>
                        </div>
                        <button
                          type="button"
                          disabled={invoiceBusyKey === `cn-id-${cn.id}`}
                          onClick={() => handleDownloadExistingCreditNote(cn)}
                          className="inline-flex items-center gap-1 rounded-full border border-rose-300 bg-white px-3 py-1.5 font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50 dark:border-rose-800 dark:bg-slate-900 dark:text-rose-300 cursor-pointer"
                        >
                          <Download className="h-3.5 w-3.5" />
                          {invoiceBusyKey === `cn-id-${cn.id}` ? 'Downloading...' : 'Credit Note PDF'}
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      ) : tab === 'profile' ? (
        <form
          onSubmit={handleSaveProfile}
          className="max-w-xl rounded-2xl border border-slate-200 bg-white p-6 sm:p-7 space-y-5 dark:border-slate-800 dark:bg-slate-900"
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
      ) : tab === 'addresses' ? (
        <div className="grid gap-6 lg:grid-cols-12">
          <form
            onSubmit={async (e) => {
              e.preventDefault()
              setSavingAddress(true)
              try {
                if (addressForm.id) {
                  await api.updateAddress(addressForm.id, addressForm)
                  notify('Shipping address updated')
                } else {
                  await api.createAddress(addressForm)
                  notify('Shipping address added')
                }
                setAddressForm({
                  id: null, label: 'HOME', recipientName: '', phone: '', houseNumber: '',
                  street: '', addressLine2: '', city: '', state: '', stateCode: '29', zipCode: '', country: 'India', isDefault: false,
                })
                const list = await api.getMyAddresses().catch(() => [])
                setAddresses(Array.isArray(list) ? list : [])
              } catch (err) {
                notify(err.message || 'Failed to save address', 'error')
              } finally {
                setSavingAddress(false)
              }
            }}
            className="lg:col-span-5 rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 space-y-3.5 dark:border-slate-800 dark:bg-slate-900"
          >
            <h2 className="font-display text-base font-bold text-slate-900 dark:text-white">
              {addressForm.id ? 'Edit Shipping Address' : 'Add Shipping Address'}
            </h2>
            <div className="grid grid-cols-2 gap-2">
              <input type="text" required placeholder="Label (Home/Work)" value={addressForm.label}
                onChange={(e) => setAddressForm((f) => ({ ...f, label: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
              <input type="text" required placeholder="Phone (+91...)" value={addressForm.phone}
                onChange={(e) => setAddressForm((f) => ({ ...f, phone: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
            </div>
            <input type="text" required placeholder="Full recipient name" value={addressForm.recipientName || ''}
              onChange={(e) => setAddressForm((f) => ({ ...f, recipientName: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
            <div className="grid grid-cols-3 gap-2">
              <input type="text" required placeholder="Street / Locality" value={addressForm.street || ''}
                onChange={(e) => setAddressForm((f) => ({ ...f, street: e.target.value }))}
                className="col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
              <input type="text" placeholder="Flat / No." value={addressForm.houseNumber || ''}
                onChange={(e) => setAddressForm((f) => ({ ...f, houseNumber: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input type="text" required placeholder="City" value={addressForm.city || ''}
                onChange={(e) => setAddressForm((f) => ({ ...f, city: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
              <input type="text" required placeholder="State (e.g. Karnataka)" value={addressForm.state || ''}
                onChange={(e) => setAddressForm((f) => ({ ...f, state: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input type="text" required pattern="^(0[1-9]|[12][0-9]|3[0-8]|97)$" placeholder="GST State Code (e.g. 29)" value={addressForm.stateCode || ''}
                onChange={(e) => setAddressForm((f) => ({ ...f, stateCode: e.target.value.replace(/\D/g, '').slice(0, 2) }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
              <input type="text" required pattern="^[1-9][0-9]{5}$" placeholder="6-digit PIN" value={addressForm.zipCode || ''}
                onChange={(e) => setAddressForm((f) => ({ ...f, zipCode: e.target.value.replace(/\D/g, '').slice(0, 6) }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
            </div>
            <label className="flex items-center gap-2 text-xs text-slate-600 dark:text-slate-300 cursor-pointer">
              <input type="checkbox" checked={Boolean(addressForm.isDefault)}
                onChange={(e) => setAddressForm((f) => ({ ...f, isDefault: e.target.checked }))} />
              Set as default checkout address
            </label>
            <button type="submit" disabled={savingAddress}
              className="w-full rounded-full bg-slate-900 py-2.5 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer">
              {savingAddress ? 'Saving...' : addressForm.id ? 'Update Address' : 'Save Address'}
            </button>
          </form>

          <div className="lg:col-span-7 space-y-3.5">
            {addresses.length === 0 ? (
              <EmptyState icon={Package} title="No saved shipping addresses"
                description="Add multiple delivery addresses for one-click checkout and Cash on Delivery PIN verification." />
            ) : (
              addresses.map((a) => (
                <div key={a.id} className="flex flex-wrap items-start justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 dark:border-slate-800 dark:bg-slate-900">
                  <div className="text-xs space-y-1">
                    <div className="flex items-center gap-2">
                      <span className="font-bold text-slate-900 dark:text-white">{a.label}</span>
                      {a.isDefault && (
                        <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-bold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                          Default
                        </span>
                      )}
                    </div>
                    <p className="font-semibold text-slate-800 dark:text-slate-200">{a.recipientName || a.fullName || 'Recipient'} · {a.phone || '—'}</p>
                    <p className="text-slate-500 dark:text-slate-400">
                      {a.houseNumber ? `${a.houseNumber}, ` : ''}{a.street}{a.city ? `, ${a.city}` : ''}{a.state ? `, ${a.state}` : ''} — {a.zipCode}
                    </p>
                  </div>
                  <div className="flex gap-2 text-xs">
                    {!a.isDefault && (
                      <button type="button" onClick={async () => {
                        try {
                          const list = await api.setDefaultAddress(a.id)
                          setAddresses(Array.isArray(list) ? list : [])
                          notify('Default address updated')
                        } catch (err) { notify(err.message, 'error') }
                      }} className="rounded-lg border border-slate-200 px-2.5 py-1 font-semibold hover:bg-slate-50 dark:border-slate-700 cursor-pointer">
                        Make Default
                      </button>
                    )}
                    <button type="button" onClick={() => setAddressForm({ ...a })}
                      className="rounded-lg border border-slate-200 px-2.5 py-1 font-semibold text-blue-600 dark:border-slate-700 cursor-pointer">
                      Edit
                    </button>
                    <button type="button" onClick={async () => {
                      try {
                        const list = await api.deleteAddress(a.id)
                        setAddresses(Array.isArray(list) ? list : [])
                        notify('Address removed', 'info')
                      } catch (err) { notify(err.message, 'error') }
                    }} className="rounded-lg border border-rose-200 px-2.5 py-1 font-semibold text-rose-600 dark:border-rose-900 cursor-pointer">
                      Delete
                    </button>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      ) : tab === 'alerts' ? (
        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
              Back-in-Stock Subscriptions ({restockAlerts.length})
            </h2>
            <button type="button" onClick={() => api.getMyRestockAlerts().then((l) => setRestockAlerts(Array.isArray(l) ? l : []))}
              className="rounded-full border border-slate-200 px-3 py-1 text-xs font-semibold dark:border-slate-700 cursor-pointer">
              Refresh
            </button>
          </div>
          {restockAlerts.length === 0 ? (
            <EmptyState icon={RefreshCw} title="No restock alerts active"
              description="Click 'Stock Alert' on any product page to receive automatic in-app and email alerts when inventory replenishes." />
          ) : (
            restockAlerts.map((al) => (
              <div key={al.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-4 text-xs dark:border-slate-800 dark:bg-slate-900">
                <div>
                  <Link to={`/products/${al.productId}`} className="font-display text-sm font-bold text-slate-900 hover:text-blue-600 dark:text-white">
                    {al.productName || `Product #${al.productId}`}
                  </Link>
                  <p className="text-slate-500">SKU: {al.productSku || `#${al.productId}`} · Status: <strong>{al.status}</strong></p>
                </div>
                <button type="button" onClick={async () => {
                  await api.unsubscribeRestockAlert(al.productId)
                  setRestockAlerts((prev) => prev.filter((x) => x.productId !== al.productId))
                  notify('Restock alert removed', 'info')
                }} className="rounded-full border border-rose-200 px-3 py-1.5 font-semibold text-rose-600 hover:bg-rose-50 dark:border-rose-900 cursor-pointer">
                  Unsubscribe
                </button>
              </div>
            ))
          )}
        </div>
      ) : (
        <div className="space-y-4">
          <div className="flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 sm:flex-row sm:items-center sm:justify-between dark:border-slate-800 dark:bg-slate-900">
            <div className="relative flex-1 max-w-sm">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
              <input
                type="text"
                value={orderSearch}
                onChange={(e) => setOrderSearch(e.target.value)}
                placeholder="Search by order ID, reference, or item..."
                aria-label="Search orders"
                className="w-full rounded-full border border-slate-200 bg-slate-50 py-1.5 pl-9 pr-3 text-xs text-slate-900 focus:border-blue-500 focus:bg-white focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>

            <div className="flex flex-wrap items-center gap-1.5">
              {[
                { key: 'ALL', label: 'All' },
                { key: 'ACTIVE', label: 'Active' },
                { key: 'DELIVERED', label: 'Delivered' },
                { key: 'CANCELLED', label: 'Cancelled' },
              ].map((pill) => (
                <button
                  key={pill.key}
                  type="button"
                  onClick={() => setOrderFilter(pill.key)}
                  className={`rounded-full px-3 py-1 text-xs font-semibold transition cursor-pointer ${
                    orderFilter === pill.key
                      ? 'bg-slate-900 text-white dark:bg-blue-600'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300'
                  }`}
                >
                  {pill.label} ({orderFilterCounts[pill.key]})
                </button>
              ))}
              <button
                type="button"
                onClick={() => refreshMyOrders({ silent: false })}
                className="ml-1 inline-flex items-center gap-1 rounded-full border border-slate-200 bg-white px-3 py-1 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 cursor-pointer"
              >
                <RefreshCw className="h-3 w-3" />
                Refresh
              </button>
            </div>
          </div>

          {ordersLoading ? (
            <div className="h-48 animate-pulse rounded-2xl bg-slate-200 dark:bg-slate-800" />
          ) : ordersError ? (
            <ErrorBanner message={ordersError} onRetry={() => refreshMyOrders()} />
          ) : safeOrders.length === 0 ? (
            <EmptyState
              icon={Package}
              title="No orders placed yet"
              description="Your order history, live fulfillment timeline, and payment receipts will appear here."
            />
          ) : filteredOrders.length === 0 ? (
            <EmptyState
              icon={Search}
              title="No matching orders"
              description="Try clearing your search term or switching the order filter."
              action={
                <button
                  type="button"
                  onClick={() => {
                    setOrderSearch('')
                    setOrderFilter('ALL')
                  }}
                  className="rounded-full bg-slate-900 px-4 py-2 text-xs font-semibold text-white dark:bg-blue-600 cursor-pointer"
                >
                  Reset Order Filters
                </button>
              }
            />
          ) : (
            filteredOrders.map((order) => {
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
                  <div className="flex flex-wrap items-center justify-between gap-4 p-5 sm:p-6">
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
                        <p className="mt-1 max-w-2xl break-words text-xs font-medium text-rose-600 dark:text-rose-400">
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

                      {(order.orderLines || []).length > 0 && (
                        <button
                          type="button"
                          onClick={() => handleBuyAgain(order)}
                          className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50/70 px-3 py-1.5 text-xs font-semibold text-blue-700 hover:bg-blue-100 dark:border-blue-800 dark:bg-blue-950/60 dark:text-blue-300 cursor-pointer"
                        >
                          <RotateCcw className="h-3.5 w-3.5" />
                          Buy Again
                        </button>
                      )}

                      {order.status === 'DELIVERED' && (
                        <>
                          <button
                            type="button"
                            onClick={() => {
                              const firstLine = (order.orderLines || [])[0]
                              setReturnTarget(order)
                              setReturnForm({
                                orderLineId: firstLine ? String(firstLine.id) : '',
                                quantity: 1,
                                resolutionType: 'REFUND',
                                reasonCode: 'DEFECTIVE_OR_DAMAGED',
                                reasonDetails: '',
                                evidenceUrl: '',
                              })
                            }}
                            className="inline-flex items-center gap-1 rounded-full border border-amber-200 bg-amber-50/70 px-3 py-1.5 text-xs font-semibold text-amber-800 hover:bg-amber-100 dark:border-amber-800 dark:bg-amber-950/60 dark:text-amber-300 cursor-pointer"
                          >
                            <RotateCcw className="h-3.5 w-3.5" />
                            Request Return
                          </button>
                          <Link
                            to="/returns"
                            className="inline-flex items-center gap-1 rounded-full border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
                          >
                            Track Returns
                          </Link>
                        </>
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
                    <div className="border-t border-slate-100 bg-slate-50/60 px-5 py-3.5 dark:border-slate-800 dark:bg-slate-950/40">
                      <div className="relative flex items-center justify-between gap-1 overflow-x-auto text-[11px]">
                        <div className="absolute left-2 right-2 top-[9px] h-0.5 bg-slate-200 dark:bg-slate-800" />
                        <div
                          className="absolute left-2 top-[9px] h-0.5 bg-blue-600 transition-all duration-300"
                          style={{
                            width: `calc(${(timelineIdx / Math.max(1, TIMELINE_STEPS.length - 1)) * 100}% - 16px)`,
                          }}
                        />
                        {TIMELINE_STEPS.map((st, idx) => {
                          const done = idx <= timelineIdx
                          const current = idx === timelineIdx
                          return (
                            <div key={st} className="relative z-10 flex flex-col items-center gap-1 shrink-0 bg-transparent px-1">
                              <span
                                className={`h-5 w-5 rounded-full border-2 flex items-center justify-center transition ${
                                  current
                                    ? 'border-blue-600 bg-blue-600 ring-4 ring-blue-500/20'
                                    : done
                                      ? 'border-blue-600 bg-blue-600'
                                      : 'border-slate-300 bg-white dark:border-slate-700 dark:bg-slate-900'
                                }`}
                              >
                                {done && <span className="h-1.5 w-1.5 rounded-full bg-white" />}
                              </span>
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
                    <div className="border-t border-slate-200 bg-slate-50/40 p-5 sm:p-6 space-y-5 dark:border-slate-800 dark:bg-slate-950/30">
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
                            <FileText className="h-3.5 w-3.5" />
                            GST Invoice &amp; Credit Note
                          </h3>
                          {orderInvoices[order.id] && (
                            <span className="font-mono text-[11px] font-semibold text-slate-600 dark:text-slate-300">
                              {orderInvoices[order.id].invoiceNumber} · {formatDateTime(orderInvoices[order.id].invoiceDate)}
                            </span>
                          )}
                        </div>
                        {(() => {
                          const eligibleForInvoice =
                            (order.paymentMethod !== 'COD' || Boolean(order.codCollectedAt)) &&
                            (['CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED'].includes(order.status) ||
                            (order.status === 'CANCELLED' && order.refundStatus === 'REFUNDED' && Boolean(order.refundId)))
                          const eligibleForCreditNote =
                            order.refundStatus === 'REFUNDED' && Boolean(order.refundId)
                          if (!eligibleForInvoice) {
                            return (
                              <p className="mt-1.5 text-xs text-slate-500 dark:text-slate-400">
                                {order.paymentMethod === 'COD' && !order.codCollectedAt
                                  ? 'GST invoice will be issued once Cash on Delivery payment is collected.'
                                  : 'GST invoice will be available once payment is confirmed.'}
                              </p>
                            )
                          }
                          return (
                            <div className="mt-2 flex flex-wrap items-center gap-2">
                              <button
                                type="button"
                                disabled={invoiceBusyKey === `inv-${order.id}`}
                                onClick={() => handleDownloadOrderInvoice(order.id)}
                                className="inline-flex items-center gap-1.5 rounded-full bg-slate-900 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
                              >
                                <Download className="h-3.5 w-3.5" />
                                {invoiceBusyKey === `inv-${order.id}` ? 'Preparing PDF...' : 'Download GST Invoice (PDF)'}
                              </button>
                              {eligibleForCreditNote && (
                                <button
                                  type="button"
                                  disabled={invoiceBusyKey === `cn-${order.id}`}
                                  onClick={() => handleDownloadOrderCreditNote(order.id)}
                                  className="inline-flex items-center gap-1.5 rounded-full border border-rose-300 bg-white px-3.5 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50 dark:border-rose-800 dark:bg-slate-900 dark:text-rose-300 cursor-pointer"
                                >
                                  <Download className="h-3.5 w-3.5" />
                                  {invoiceBusyKey === `cn-${order.id}` ? 'Preparing PDF...' : 'Download Credit Note (PDF)'}
                                </button>
                              )}
                              {order.refundStatus === 'REFUND_FAILED' && (
                                <span className="text-[11px] font-medium text-rose-600 dark:text-rose-400">
                                  Credit note unavailable until refund succeeds.
                                </span>
                              )}
                            </div>
                          )
                        })()}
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
                          <div className="mt-2.5 grid gap-3 sm:grid-cols-2">
                            {payments.map((pay) => {
                              const payBadgeMeta = getPaymentDisplayMeta(pay)
                              const isActivePayment = (order.paymentId != null && pay.id === order.paymentId)
                                || (orderPaymentStatus === 'PAID' && pay.status === 'SUCCEEDED')
                              const isPriorFailed = orderPaymentStatus === 'PAID' && pay.status === 'FAILED'
                              return (
                                <div
                                  key={pay.id}
                                  className={`rounded-xl border bg-white p-3.5 sm:p-4 text-xs dark:bg-slate-900 ${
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

      {returnTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[2px]">
          <form
            onSubmit={async (e) => {
              e.preventDefault()
              setSubmittingReturn(true)
              try {
                const res = await api.createReturnRequest({
                  orderId: returnTarget.id,
                  orderLineId: Number(returnForm.orderLineId),
                  quantity: Number(returnForm.quantity || 1),
                  resolutionType: returnForm.resolutionType,
                  reasonCode: returnForm.reasonCode,
                  reasonDetails: returnForm.reasonDetails.trim(),
                  evidenceUrl: returnForm.evidenceUrl || undefined,
                })
                notify(`Return RMA ${res.rmaNumber} submitted!`)
                setReturnTarget(null)
              } catch (err) {
                notify(err.message || 'Unable to submit return request.', 'error')
              } finally {
                setSubmittingReturn(false)
              }
            }}
            className="w-full max-w-lg rounded-3xl border border-slate-200 bg-white p-6 space-y-4 shadow-2xl dark:border-slate-800 dark:bg-slate-900"
          >
            <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
              Request Return / Replacement — {returnTarget.reference}
            </h2>
            <select
              required
              value={returnForm.orderLineId}
              onChange={(e) => setReturnForm((f) => ({ ...f, orderLineId: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            >
              {(returnTarget.orderLines || []).map((l) => (
                <option key={l.id} value={l.id}>{l.productName} (Qty {l.quantity})</option>
              ))}
            </select>
            <div className="grid grid-cols-3 gap-2">
              <input type="number" min="1" step="1" required value={returnForm.quantity}
                onChange={(e) => setReturnForm((f) => ({ ...f, quantity: e.target.value }))}
                placeholder="Qty" className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
              <select value={returnForm.resolutionType}
                onChange={(e) => setReturnForm((f) => ({ ...f, resolutionType: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white">
                <option value="REFUND">Refund</option>
                <option value="REPLACEMENT">Replacement</option>
                <option value="EXCHANGE">Exchange</option>
              </select>
              <select value={returnForm.reasonCode}
                onChange={(e) => setReturnForm((f) => ({ ...f, reasonCode: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white">
                <option value="DEFECTIVE_OR_DAMAGED">Defective / Damaged</option>
                <option value="WRONG_ITEM_DELIVERED">Wrong Item</option>
                <option value="MISSING_PARTS_OR_ACCESSORIES">Missing Parts</option>
                <option value="SIZE_OR_COMPATIBILITY_MISMATCH">Compatibility Issue</option>
                <option value="QUALITY_NOT_AS_EXPECTED">Quality Issue</option>
                <option value="NO_LONGER_NEEDED">No Longer Needed</option>
              </select>
            </div>
            <textarea rows={3} placeholder="Describe the issue clearly..." value={returnForm.reasonDetails}
              onChange={(e) => setReturnForm((f) => ({ ...f, reasonDetails: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 bg-slate-50 p-3 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white" />
            <div>
              <label className="block text-[11px] font-semibold text-slate-600 dark:text-slate-300">
                Optional Evidence Photo (JPG/PNG/WebP, max 5 MB)
              </label>
              <input type="file" accept="image/jpeg,image/png,image/webp"
                onChange={async (e) => {
                  const f = e.target.files?.[0]
                  if (!f) return
                  setUploadingEvidence(true)
                  try {
                    const up = await api.uploadReturnEvidence(f)
                    setReturnForm((rf) => ({ ...rf, evidenceUrl: up.url }))
                    notify('Evidence photo uploaded')
                  } catch (err) { notify(err.message, 'error') } finally { setUploadingEvidence(false) }
                }}
                className="mt-1 text-xs" />
              {uploadingEvidence && <p className="text-[11px] text-blue-600">Uploading photo...</p>}
              {returnForm.evidenceUrl && <p className="text-[11px] text-emerald-600">Attached: {returnForm.evidenceUrl}</p>}
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setReturnTarget(null)}
                className="rounded-full border border-slate-200 px-4 py-2 text-xs font-semibold dark:border-slate-700 cursor-pointer">
                Cancel
              </button>
              <button type="submit" disabled={submittingReturn || uploadingEvidence}
                className="rounded-full bg-slate-900 px-5 py-2 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer">
                {submittingReturn ? 'Submitting...' : 'Submit Return Request'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  )
}
