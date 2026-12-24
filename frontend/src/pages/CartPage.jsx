import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  Minus,
  Plus,
  Trash2,
  CreditCard,
  ShieldAlert,
  Tag,
  CheckCircle2,
  Lock,
  ShoppingBag,
  ArrowRight,
  AlertCircle,
  RefreshCw,
  Clock,
  Truck,
  FileText,
} from 'lucide-react'
import { useStore } from '../context/StoreContext'
import { useAuth } from '../context/AuthContext'
import { api } from '../lib/api'
import {
  PAYMENT_METHODS,
  formatCurrency,
  generateIdempotencyKey,
  getCategoryImage,
  getEffectivePrice,
  getProductImage,
} from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'
import { executeRazorpayPayment } from '../lib/razorpay'
import { EmptyState } from '../components/States'

export default function CartPage() {
  const store = useStore()
  const {
    cart,
    cartSubtotal,
    products,
    updateCartQuantity,
    removeFromCart,
    clearCart,
    refreshProducts,
    refreshMyOrders,
    refreshNotifications,
    notify,
  } = store
  const cartLoading = Boolean(store.cartLoading)
  const cartError = store.cartError || null
  const cartNotices = store.cartNotices || []
  const dismissCartNotice = store.dismissCartNotice
  const refreshCart = store.refreshCart
  const { user, isAuthenticated } = useAuth()
  const navigate = useNavigate()

  const [paymentMethod, setPaymentMethod] = useState('RAZORPAY')
  const [simulateFailure, setSimulateFailure] = useState(false)
  const [couponCode, setCouponCode] = useState('')
  const [couponPreview, setCouponPreview] = useState(null)
  const [couponError, setCouponError] = useState('')
  const [validatingCoupon, setValidatingCoupon] = useState(false)

  const [shipping, setShipping] = useState({
    street: user?.address?.street || '',
    houseNumber: user?.address?.houseNumber || '',
    zipCode: user?.address?.zipCode || '',
    fullName: user ? `${user.firstname || ''} ${user.lastname || ''}`.trim() : '',
    phone: '',
    city: '',
    state: '',
    country: 'India',
    landmark: '',
  })
  const [savedAddresses, setSavedAddresses] = useState([])
  const [selectedAddressId, setSelectedAddressId] = useState('')
  const [codElig, setCodElig] = useState(null)
  const [codConfirmed, setCodConfirmed] = useState(false)
  const [resendingVerify, setResendingVerify] = useState(false)

  useEffect(() => {
    if (!isAuthenticated || typeof api.getMyAddresses !== 'function') {
      setSavedAddresses([])
      return
    }
    api.getMyAddresses()
      .then((list) => {
        const arr = Array.isArray(list) ? list : []
        setSavedAddresses(arr)
        const def = arr.find((a) => a.isDefault) || arr[0]
        if (def) {
          setSelectedAddressId(def.id)
          setShipping((cur) => cur.street ? cur : {
            street: def.street || '',
            houseNumber: def.houseNumber || '',
            zipCode: def.zipCode || '',
            fullName: def.recipientName || def.fullName || '',
            phone: def.phone || '',
            city: def.city || '',
            state: def.state || '',
            country: def.country || 'India',
            landmark: def.addressLine2 || def.landmark || '',
          })
        }
      })
      .catch(() => {})
  }, [isAuthenticated])

  useEffect(() => {
    if (!isAuthenticated || paymentMethod !== 'COD' || cart.length === 0 || typeof api.checkCodEligibility !== 'function') {
      setCodElig(null)
      return
    }
    let mounted = true
    api.checkCodEligibility({
      amount: Math.max(0, Number(cartSubtotal) - (couponPreview?.valid ? Number(couponPreview.discountAmount || 0) : 0)),
      zipCode: shipping.zipCode || '',
      productIds: cart.map((c) => c.productId),
    })
      .then((res) => mounted && setCodElig(res))
      .catch(() => mounted && setCodElig(null))
    return () => {
      mounted = false
    }
  }, [isAuthenticated, paymentMethod, shipping.zipCode, cart, cartSubtotal, couponPreview])

  function applySavedAddress(addr) {
    if (!addr) return
    setSelectedAddressId(addr.id)
    setShipping({
      street: addr.street || '',
      houseNumber: addr.houseNumber || '',
      zipCode: addr.zipCode || '',
      fullName: addr.recipientName || addr.fullName || '',
      phone: addr.phone || '',
      city: addr.city || '',
      state: addr.state || '',
      country: addr.country || 'India',
      landmark: addr.addressLine2 || addr.landmark || '',
    })
  }

  async function handleResendVerifyEmail() {
    if (resendingVerify) return
    setResendingVerify(true)
    try {
      const res = await api.resendMyVerification()
      notify(res?.message || 'Verification email dispatched.')
    } catch (err) {
      notify(err.message || 'Unable to resend verification email right now.', 'error')
    } finally {
      setResendingVerify(false)
    }
  }

  const [submitting, setSubmitting] = useState(false)
  const [checkoutError, setCheckoutError] = useState(null)
  const [rzpState, setRzpState] = useState({
    phase: 'idle',
    order: null,
    rzpOrder: null,
    payment: null,
    message: '',
  })

  const idemKeyRef = useRef(generateIdempotencyKey())

  useEffect(() => {
    if (user?.address) {
      setShipping((prev) => ({
        street: prev.street || user.address.street || '',
        houseNumber: prev.houseNumber || user.address.houseNumber || '',
        zipCode: prev.zipCode || user.address.zipCode || '',
      }))
    }
  }, [user?.id])

  // Reset idempotency key & coupon preview only when basket parameters change
  useEffect(() => {
    idemKeyRef.current = generateIdempotencyKey()
    setCouponPreview(null)
    if (cart.length > 0) {
      setRzpState({ phase: 'idle', order: null, rzpOrder: null, payment: null, message: '' })
    }
  }, [cart.length, cartSubtotal, paymentMethod, simulateFailure])

  async function handleApplyCoupon(e) {
    e.preventDefault()
    if (!couponCode.trim()) return
    setValidatingCoupon(true)
    setCouponError('')
    try {
      const resp = await api.validateCoupon(couponCode.trim(), Number(cartSubtotal.toFixed(2)))
      if (resp.valid) {
        setCouponPreview(resp)
        notify(`Coupon ${resp.code} applied (-${formatCurrency(resp.discountAmount)})`)
      } else {
        setCouponPreview(null)
        setCouponError(resp.message || 'Coupon is not eligible for this cart.')
      }
    } catch (err) {
      setCouponPreview(null)
      setCouponError(err.message || 'Unable to validate coupon.')
    } finally {
      setValidatingCoupon(false)
    }
  }

  const discountAmount = couponPreview?.valid ? Number(couponPreview.discountAmount || 0) : 0
  const estimatedTotal = Math.max(0, cartSubtotal - discountAmount)
  const FREE_SHIP_TARGET = 999
  const remainingFreeShip = Math.max(0, FREE_SHIP_TARGET - cartSubtotal)
  const freeShipPct = Math.min(100, Math.round((cartSubtotal / FREE_SHIP_TARGET) * 100))
  const includedGst = estimatedTotal - estimatedTotal / 1.18

  async function launchRazorpayCheckout(activeOrder, isRetry) {
    const result = await executeRazorpayPayment({
      order: activeOrder,
      user,
      retry: isRetry,
      idempotencyKey: generateIdempotencyKey(),
      onPhaseChange: (phase, rzpOrder) => {
        setRzpState((prev) => ({
          ...prev,
          phase,
          order: activeOrder,
          rzpOrder: rzpOrder || prev.rzpOrder,
        }))
      },
    })

    if (result.outcome === 'succeeded') {
      setRzpState({
        phase: 'succeeded',
        order: activeOrder,
        rzpOrder: result.rzpOrder,
        payment: result.payment,
        message: `Payment verified (${result.payment?.razorpayPaymentId || result.payment?.transactionId || 'INR'}).`,
      })
      clearCart()
      setCouponCode('')
      setCouponPreview(null)
      idemKeyRef.current = generateIdempotencyKey()
      await Promise.all([
        refreshProducts({ silent: true }),
        refreshMyOrders({ silent: true }),
        refreshNotifications(),
      ])
      notify(`Order ${activeOrder.reference} paid and confirmed!`)
      return
    }

    setRzpState({
      phase: result.outcome === 'pending' ? 'pending' : 'failed',
      order: activeOrder,
      rzpOrder: result.rzpOrder,
      payment: result.payment || null,
      message: result.reason,
    })
    setCheckoutError({
      message: result.reason,
      correlationId: result.correlationId,
      status: result.status || 402,
    })
    await Promise.all([
      refreshProducts({ silent: true }),
      refreshMyOrders({ silent: true }),
      refreshNotifications(),
    ])
  }

  async function handleRetryRazorpay() {
    if (!rzpState.order || submitting) return
    setCheckoutError(null)
    setSubmitting(true)
    try {
      await launchRazorpayCheckout(rzpState.order, true)
    } catch (err) {
      setRzpState((prev) => ({
        ...prev,
        phase: 'failed',
        message: err.message || 'Unable to retry Razorpay checkout.',
      }))
      setCheckoutError({
        message: err.message || 'Unable to retry Razorpay checkout.',
        correlationId: err.correlationId,
        status: err.status,
      })
    } finally {
      setSubmitting(false)
    }
  }

  async function handleCheckout(e) {
    e.preventDefault()
    if (!isAuthenticated || cart.length === 0 || submitting) return
    setCheckoutError(null)
    setSubmitting(true)

    let createdOrderForRazorpay = null
    try {
      if (paymentMethod === 'RAZORPAY') {
        if (rzpState.order?.id) {
          await launchRazorpayCheckout(rzpState.order, true)
          return
        }

        const payload = {
          paymentMethod: 'RAZORPAY',
          products: cart.map((item) => ({
            productId: item.productId,
            quantity: item.quantity,
          })),
          couponCode: couponPreview?.valid ? couponPreview.code : undefined,
          shippingAddress:
            shipping.street || shipping.houseNumber || shipping.zipCode
              ? {
                  street: shipping.street.trim(),
                  houseNumber: shipping.houseNumber.trim(),
                  zipCode: shipping.zipCode.trim(),
                }
              : undefined,
          simulateFailure: false,
        }

        setRzpState({ phase: 'creating', order: null, rzpOrder: null, payment: null, message: '' })
        const order = await api.createOrder(payload, idemKeyRef.current)
        createdOrderForRazorpay = order
        setRzpState({ phase: 'creating', order, rzpOrder: null, payment: null, message: '' })
        await launchRazorpayCheckout(order, false)
        return
      }

      const payload = {
        paymentMethod,
        products: cart.map((item) => ({
          productId: item.productId,
          quantity: item.quantity,
        })),
        couponCode: couponPreview?.valid ? couponPreview.code : undefined,
        shippingAddress:
          shipping.street || shipping.houseNumber || shipping.zipCode || shipping.fullName
            ? {
                street: shipping.street.trim(),
                houseNumber: shipping.houseNumber.trim(),
                zipCode: shipping.zipCode.trim(),
                fullName: shipping.fullName?.trim() || undefined,
                phone: shipping.phone?.trim() || undefined,
                city: shipping.city?.trim() || undefined,
                state: shipping.state?.trim() || undefined,
                country: shipping.country?.trim() || undefined,
                landmark: shipping.landmark?.trim() || undefined,
              }
            : undefined,
        simulateFailure,
        codConfirmed: paymentMethod === 'COD' ? codConfirmed : false,
      }

      const order = await api.createOrder(payload, idemKeyRef.current)
      clearCart()
      setCouponCode('')
      setCouponPreview(null)
      idemKeyRef.current = generateIdempotencyKey()
      await Promise.all([
        refreshProducts({ silent: true }),
        refreshMyOrders({ silent: true }),
        refreshNotifications(),
      ])
      notify(`Order ${order.reference} confirmed!`)
      navigate('/account')
    } catch (err) {
      if (createdOrderForRazorpay) {
        setRzpState({
          phase: 'failed',
          order: createdOrderForRazorpay,
          rzpOrder: null,
          payment: null,
          message: err.message || 'Unable to start Razorpay checkout.',
        })
      }
      setCheckoutError({
        message: err.message || 'Checkout failed.',
        correlationId: err.correlationId,
        status: err.status,
      })
      // Refresh inventory & orders immediately so restored Saga stock & PAYMENT_FAILED record are visible
      refreshProducts({ silent: true })
      refreshMyOrders({ silent: true })
      refreshNotifications()
      // Rotate key after declined attempt so user can toggle simulateFailure off and retry cleanly
      idemKeyRef.current = generateIdempotencyKey()
    } finally {
      setSubmitting(false)
    }
  }

  if (rzpState.phase === 'succeeded' && rzpState.order) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-14 sm:px-6 animate-fade-in">
        <div className="rounded-3xl border border-emerald-200 bg-white p-5 sm:p-8 text-center shadow-sm dark:border-emerald-900/60 dark:bg-slate-900">
          <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-emerald-100 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
            <CheckCircle2 className="h-7 w-7" />
          </div>
          <span className="mt-4 inline-block rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300">
            Payment Verified &amp; Order Confirmed
          </span>
          <h1 className="mt-3 font-display text-2xl font-bold text-slate-900 dark:text-white">
            Thank you! Order {rzpState.order.reference} is confirmed.
          </h1>
          <p className="mt-2 text-sm text-slate-500 dark:text-slate-400">
            Your Razorpay Test Mode payment passed server-side HMAC-SHA256 verification.
          </p>

          <dl className="mt-6 grid grid-cols-1 gap-3 sm:grid-cols-2 rounded-2xl border border-slate-200 bg-slate-50/70 p-4 text-left text-xs dark:border-slate-800 dark:bg-slate-950/50">
            <div>
              <dt className="text-slate-500 dark:text-slate-400">Order Reference</dt>
              <dd className="mt-0.5 font-mono font-semibold text-slate-900 dark:text-white break-all">
                {rzpState.order.reference}
              </dd>
            </div>
            <div>
              <dt className="text-slate-500 dark:text-slate-400">Paid Amount ({rzpState.payment?.currency || 'INR'})</dt>
              <dd className="mt-0.5 font-bold text-slate-900 dark:text-white tabular-nums">
                {formatCurrency(rzpState.payment?.amount ?? rzpState.order.totalAmount)}
              </dd>
            </div>
            <div>
              <dt className="text-slate-500 dark:text-slate-400">Razorpay Payment ID</dt>
              <dd className="mt-0.5 font-mono text-slate-900 dark:text-white break-all">
                {rzpState.payment?.razorpayPaymentId || rzpState.payment?.transactionId || '—'}
              </dd>
            </div>
            <div>
              <dt className="text-slate-500 dark:text-slate-400">Status</dt>
              <dd className="mt-0.5 font-semibold text-emerald-700 dark:text-emerald-300">
                {rzpState.payment?.status || 'SUCCEEDED'}
              </dd>
            </div>
          </dl>

          <div className="mt-7 flex flex-wrap justify-center gap-3">
            <button
              type="button"
              onClick={() => navigate('/account')}
              className="inline-flex items-center gap-2 rounded-full bg-slate-900 px-6 py-2.5 text-sm font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
            >
              View Order History
              <ArrowRight className="h-4 w-4" />
            </button>
            <Link
              to="/products"
              className="inline-flex items-center gap-2 rounded-full border border-slate-200 px-6 py-2.5 text-sm font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200"
            >
              Continue Shopping
            </Link>
          </div>
        </div>
      </div>
    )
  }

  if (cart.length === 0) {
    return (
      <div className="mx-auto max-w-4xl px-4 py-14 sm:px-6 animate-fade-in">
        <EmptyState
          icon={ShoppingBag}
          title="Your shopping cart is empty"
          description="Add hardware from the V DigitaL SpacE catalog before proceeding to checkout."
          action={
            <Link
              to="/products"
              className="inline-flex items-center gap-2 rounded-full bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white dark:bg-blue-600"
            >
              Browse Catalog
              <ArrowRight className="h-4 w-4" />
            </Link>
          }
        />
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8 animate-fade-in">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <span className="text-xs font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
            Secure Checkout
          </span>
          <h1 className="mt-1 font-display text-3xl font-bold text-slate-900 dark:text-white">
            Cart &amp; Checkout
          </h1>
          <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
            Authoritative pricing, coupon validation, Idempotency-Key protection, and automatic Saga stock compensation.
          </p>
        </div>

        <ol aria-label="Checkout steps" className="flex items-center gap-2 text-xs font-semibold">
          {[
            { num: '1', label: 'Cart Review', active: true },
            { num: '2', label: 'Shipping & Coupon', active: isAuthenticated },
            { num: '3', label: 'Payment & GST', active: rzpState.phase === 'succeeded' },
          ].map((step, idx) => (
            <li key={step.num} className="flex items-center gap-2">
              {idx > 0 && <span className="h-px w-4 bg-slate-300 dark:bg-slate-700" />}
              <span
                className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 ${
                  step.active
                    ? 'bg-slate-900 text-white dark:bg-blue-600'
                    : 'border border-slate-200 bg-white text-slate-500 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-400'
                }`}
              >
                <span className="tabular-nums">{step.num}</span>
                <span className="hidden sm:inline">{step.label}</span>
              </span>
            </li>
          ))}
        </ol>
      </div>

      <div className="mt-6 rounded-2xl border border-slate-200 bg-white px-5 py-3.5 studio-surface dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between gap-2 text-xs">
          {remainingFreeShip > 0 ? (
            <span className="inline-flex items-center gap-1.5 font-medium text-slate-700 dark:text-slate-200">
              <Truck className="h-4 w-4 text-blue-600 dark:text-blue-400" />
              Add <strong className="tabular-nums text-slate-900 dark:text-white">{formatCurrency(remainingFreeShip)}</strong> more for <strong>FREE Express Shipping</strong>
            </span>
          ) : (
            <span className="inline-flex items-center gap-1.5 font-semibold text-emerald-700 dark:text-emerald-400">
              <CheckCircle2 className="h-4 w-4" />
              FREE Express Shipping unlocked on this order!
            </span>
          )}
          <span className="text-[11px] font-bold tabular-nums text-slate-500 dark:text-slate-400">{freeShipPct}%</span>
        </div>
        <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-slate-800">
          <div
            className={`h-full rounded-full transition-all duration-300 ${remainingFreeShip === 0 ? 'bg-emerald-500' : 'bg-blue-600'}`}
            style={{ width: `${freeShipPct}%` }}
          />
        </div>
      </div>

      <div className="mt-7 grid gap-8 lg:gap-10 lg:grid-cols-12">
        <div className="lg:col-span-7 space-y-5">
          {cartError && (
            <div className="flex items-start justify-between gap-3 rounded-2xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/60 dark:text-rose-200">
              <div className="flex items-start gap-2">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                <span>{cartError}</span>
              </div>
              {typeof refreshCart === 'function' && (
                <button
                  type="button"
                  onClick={() => refreshCart()}
                  className="inline-flex shrink-0 items-center gap-1 font-semibold underline cursor-pointer"
                >
                  <RefreshCw className="h-3.5 w-3.5" />
                  Retry
                </button>
              )}
            </div>
          )}
          {cartNotices.length > 0 && (
            <div className="space-y-2">
              {cartNotices.map((n, idx) => (
                <div
                  key={`${n.code}-${n.productId}-${idx}`}
                  className="flex items-start justify-between gap-2 rounded-2xl border border-amber-200 bg-amber-50/90 px-4 py-2.5 text-xs text-amber-900 dark:border-amber-900/60 dark:bg-amber-950/40 dark:text-amber-200"
                >
                  <span>{n.message}</span>
                  {typeof dismissCartNotice === 'function' && (
                    <button
                      type="button"
                      onClick={() => dismissCartNotice(idx)}
                      aria-label="Dismiss notice"
                      className="text-amber-700 hover:text-amber-950 dark:text-amber-300 cursor-pointer"
                    >
                      <AlertCircle className="h-3.5 w-3.5" />
                    </button>
                  )}
                </div>
              ))}
            </div>
          )}
          {cartLoading && cart.length === 0 && (
            <div className="h-24 animate-pulse rounded-2xl bg-slate-200 dark:bg-slate-800" />
          )}
          <div className="divide-y divide-slate-200 overflow-hidden rounded-2xl border border-slate-200 bg-white dark:divide-slate-800 dark:border-slate-800 dark:bg-slate-900">
            {cart.map((item) => {
              const live = products.find((p) => p.id === item.productId)
              const baseUnit = live ? getEffectivePrice(live) : getEffectivePrice(item)
              const unitPrice = item.bulkUnitPrice != null && Number(item.bulkUnitPrice) < baseUnit
                ? Number(item.bulkUnitPrice)
                : baseUnit
              const stock = live ? Number(live.availableQuantity) : item.quantity
              return (
                <div key={item.productId} className="flex flex-col sm:flex-row sm:items-center gap-4 p-4 sm:p-5">
                  <div className="flex items-center gap-3 sm:gap-4 min-w-0 flex-1">
                    <img
                      src={getProductImage(live || item)}
                      onError={(e) => handleProductImageError(e, live || item, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
                      alt={item.name}
                      className="h-20 w-20 shrink-0 rounded-xl border border-slate-100 bg-[#F4F5F7] p-1 object-contain dark:border-slate-800 dark:bg-slate-800"
                    />
                    <div className="min-w-0 flex-1">
                      <Link
                        to={`/products/${item.productId}`}
                        className="font-display text-sm font-bold text-slate-900 hover:text-blue-600 dark:text-white truncate block"
                      >
                        {item.name}
                      </Link>
                      <p className="text-xs text-slate-500 dark:text-slate-400">
                        {formatCurrency(unitPrice)} each · {stock} available
                      </p>
                      {Number(item.lineBulkSavings) > 0 && (
                        <span className="mt-1 inline-flex items-center rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-bold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                          {item.appliedBulkRuleName || 'Bulk Tier'}: -{formatCurrency(item.lineBulkSavings)}
                        </span>
                      )}
                      <div className="mt-2.5 flex flex-wrap items-center gap-3">
                        <div className="inline-flex items-center rounded-full border border-slate-200 bg-slate-50 dark:border-slate-700 dark:bg-slate-800">
                          <button
                            type="button"
                            onClick={() => updateCartQuantity(item.productId, item.quantity - 1)}
                            className="p-1.5 text-slate-600 dark:text-slate-300 cursor-pointer"
                            aria-label="Decrease quantity"
                          >
                            <Minus className="h-3.5 w-3.5" />
                          </button>
                          <span className="min-w-8 text-center text-xs font-bold tabular-nums dark:text-white">
                            {item.quantity}
                          </span>
                          <button
                            type="button"
                            disabled={item.quantity >= stock}
                            onClick={() => updateCartQuantity(item.productId, item.quantity + 1)}
                            className="p-1.5 text-slate-600 disabled:opacity-30 dark:text-slate-300 cursor-pointer"
                            aria-label="Increase quantity"
                          >
                            <Plus className="h-3.5 w-3.5" />
                          </button>
                        </div>
                        <button
                          type="button"
                          onClick={() => removeFromCart(item.productId)}
                          className="inline-flex items-center gap-1 text-xs text-rose-600 hover:underline dark:text-rose-400 cursor-pointer"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                          Remove
                        </button>
                      </div>
                    </div>
                  </div>
                  <div className="font-display text-base font-bold text-slate-900 dark:text-white tabular-nums self-end sm:self-center shrink-0">
                    {formatCurrency(unitPrice * item.quantity)}
                  </div>
                </div>
              )
            })}
          </div>

          {isAuthenticated && (
            <div className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 dark:border-slate-800 dark:bg-slate-900">
              <div className="flex items-center gap-2 text-sm font-bold text-slate-900 dark:text-white">
                <Tag className="h-4 w-4 text-blue-600 dark:text-blue-400" />
                Coupon Code
              </div>
              <form onSubmit={handleApplyCoupon} className="mt-3 flex flex-col sm:flex-row gap-2">
                <input
                  type="text"
                  value={couponCode}
                  onChange={(e) => setCouponCode(e.target.value.toUpperCase())}
                  placeholder="Enter code (e.g. WELCOME10, DESK25)"
                  className="flex-1 min-w-0 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm uppercase dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <button
                  type="submit"
                  disabled={validatingCoupon || !couponCode.trim()}
                  className="rounded-xl bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
                >
                  {validatingCoupon ? 'Checking...' : 'Apply'}
                </button>
              </form>
              {couponError && (
                <p className="mt-2 text-xs text-rose-600 dark:text-rose-400">{couponError}</p>
              )}
              {couponPreview?.valid && (
                <div className="mt-2.5 flex items-center gap-1.5 text-xs font-semibold text-emerald-700 dark:text-emerald-300">
                  <CheckCircle2 className="h-4 w-4" />
                  {couponPreview.code}: -{formatCurrency(couponPreview.discountAmount)} ({couponPreview.message})
                </div>
              )}
            </div>
          )}
        </div>

        <div className="lg:col-span-5 lg:sticky lg:top-24 lg:self-start">
          {!isAuthenticated ? (
            <div className="rounded-2xl border border-slate-200 bg-white p-6 text-center shadow-sm dark:border-slate-800 dark:bg-slate-900">
              <Lock className="mx-auto h-8 w-8 text-blue-600" />
              <h2 className="mt-3 font-display text-lg font-bold text-slate-900 dark:text-white">
                Sign in to Complete Checkout
              </h2>
              <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                Your cart stays saved locally. Authenticate to verify shipping, redeem coupons, and track your order.
              </p>
              <div className="mt-5 flex gap-3">
                <Link
                  to="/login"
                  state={{ from: '/cart' }}
                  className="flex-1 rounded-full bg-slate-900 py-2.5 text-xs font-semibold text-white dark:bg-blue-600"
                >
                  Sign in
                </Link>
                <Link
                  to="/register"
                  className="flex-1 rounded-full border border-slate-200 py-2.5 text-xs font-semibold text-slate-700 dark:border-slate-700 dark:text-slate-200"
                >
                  Register
                </Link>
              </div>
            </div>
          ) : (
            <form
              onSubmit={handleCheckout}
              className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-7 shadow-sm dark:border-slate-800 dark:bg-slate-900 space-y-5"
            >
              <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                Checkout Details
              </h2>

              {user?.emailVerified === false && (
                <div className="rounded-xl border border-amber-300 bg-amber-50 p-3.5 text-xs text-amber-900 dark:border-amber-800 dark:bg-amber-950/50 dark:text-amber-200">
                  <p className="font-bold">Email Verification Required for Checkout</p>
                  <p className="mt-0.5 text-[11px] opacity-90">
                    Please verify your registered email before placing orders.
                  </p>
                  <button
                    type="button"
                    disabled={resendingVerify}
                    onClick={handleResendVerifyEmail}
                    className="mt-2 rounded-full bg-amber-700 px-3 py-1 text-[11px] font-semibold text-white hover:bg-amber-800 disabled:opacity-50 cursor-pointer"
                  >
                    {resendingVerify ? 'Sending...' : 'Resend Verification Email'}
                  </button>
                </div>
              )}

              {checkoutError && (
                <div className="rounded-xl border border-rose-200 bg-rose-50 p-3.5 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/60 dark:text-rose-200">
                  <div className="flex items-start gap-2">
                    <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                    <div>
                      <p className="font-bold">Checkout Error ({checkoutError.status || 'Error'})</p>
                      <p className="mt-0.5">{checkoutError.message}</p>
                      {checkoutError.correlationId && (
                        <p className="mt-1 font-mono text-[10px] opacity-80">
                          Correlation ID: {checkoutError.correlationId}
                        </p>
                      )}
                    </div>
                  </div>
                </div>
              )}

              <div>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <p className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                    Shipping Address
                  </p>
                  {savedAddresses.length > 0 && (
                    <Link to="/account" className="text-[11px] font-semibold text-blue-600 hover:underline dark:text-blue-400">
                      Manage Address Book
                    </Link>
                  )}
                </div>
                {savedAddresses.length > 0 && (
                  <div className="mt-2 flex flex-wrap gap-1.5">
                    {savedAddresses.map((addr) => (
                      <button
                        key={addr.id}
                        type="button"
                        onClick={() => applySavedAddress(addr)}
                        className={`rounded-full border px-2.5 py-1 text-[11px] font-semibold transition cursor-pointer ${
                          selectedAddressId === addr.id
                            ? 'border-blue-600 bg-blue-50 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300'
                            : 'border-slate-200 bg-slate-50 text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300'
                        }`}
                      >
                        {addr.label || 'Saved'} · {addr.zipCode}
                      </button>
                    ))}
                  </div>
                )}
                <div className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-2">
                  <input
                    type="text"
                    placeholder="Full name"
                    value={shipping.fullName || ''}
                    onChange={(e) => setShipping((s) => ({ ...s, fullName: e.target.value }))}
                    className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                  />
                  <input
                    type="text"
                    placeholder="Phone"
                    value={shipping.phone || ''}
                    onChange={(e) => setShipping((s) => ({ ...s, phone: e.target.value }))}
                    className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                  />
                </div>
                <div className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-3">
                  <input
                    type="text"
                    placeholder="Street"
                    value={shipping.street}
                    onChange={(e) => setShipping((s) => ({ ...s, street: e.target.value }))}
                    className="sm:col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                  />
                  <input
                    type="text"
                    placeholder="No."
                    value={shipping.houseNumber}
                    onChange={(e) => setShipping((s) => ({ ...s, houseNumber: e.target.value }))}
                    className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                  />
                </div>
                <div className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-3">
                  <input
                    type="text"
                    placeholder="City"
                    value={shipping.city || ''}
                    onChange={(e) => setShipping((s) => ({ ...s, city: e.target.value }))}
                    className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                  />
                  <input
                    type="text"
                    placeholder="State"
                    value={shipping.state || ''}
                    onChange={(e) => setShipping((s) => ({ ...s, state: e.target.value }))}
                    className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                  />
                  <input
                    type="text"
                    placeholder="ZIP / Postal code"
                    value={shipping.zipCode}
                    onChange={(e) => setShipping((s) => ({ ...s, zipCode: e.target.value }))}
                    className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                  />
                </div>
              </div>

              <div>
                <p className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                  Payment Method
                </p>
                <div className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-2">
                  {PAYMENT_METHODS.map((pm) => (
                    <label
                      key={pm.value}
                      className={`flex items-center gap-2 rounded-xl border px-3 py-2 text-xs cursor-pointer transition ${
                        pm.value === 'RAZORPAY' ? 'sm:col-span-2' : ''
                      } ${
                        paymentMethod === pm.value
                          ? 'border-blue-500 bg-blue-50/70 text-blue-900 dark:bg-blue-950/50 dark:text-blue-200'
                          : 'border-slate-200 bg-slate-50/50 text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300'
                      }`}
                    >
                      <input
                        type="radio"
                        name="paymentMethod"
                        value={pm.value}
                        checked={paymentMethod === pm.value}
                        onChange={() => setPaymentMethod(pm.value)}
                      />
                      <CreditCard className="h-3.5 w-3.5 shrink-0" />
                      <span className="font-semibold flex-1">{pm.label}</span>
                      {pm.badge && (
                        <span className="rounded-full bg-blue-600 px-2 py-0.5 text-[10px] font-semibold text-white">
                          {pm.badge}
                        </span>
                      )}
                    </label>
                  ))}
                </div>
              </div>

              {paymentMethod === 'RAZORPAY' ? (
                <div className="rounded-xl border border-blue-200 bg-blue-50/60 p-3 text-xs text-blue-900 dark:border-blue-900/60 dark:bg-blue-950/30 dark:text-blue-200">
                  <p className="font-semibold flex items-center gap-1.5">
                    <Lock className="h-3.5 w-3.5" />
                    Razorpay Test Mode Checkout (INR)
                  </p>
                  <p className="mt-1 text-[11px] opacity-85">
                    Creates a verified backend Razorpay order in INR, opens Razorpay Checkout (UPI, Cards, NetBanking), and validates HMAC-SHA256 signatures server-side before confirming.
                  </p>
                </div>
              ) : paymentMethod === 'COD' ? (
                <div className="space-y-2.5 rounded-xl border border-slate-200 bg-slate-50/70 p-3 text-xs dark:border-slate-700 dark:bg-slate-800/70">
                  {codElig && !codElig.eligible ? (
                    <div className="text-rose-700 dark:text-rose-300 space-y-1">
                      <p className="font-bold">Cash on Delivery Unavailable:</p>
                      {(codElig.reasons || []).map((r, i) => (
                        <p key={i} className="text-[11px]">• {r}</p>
                      ))}
                    </div>
                  ) : (
                    <>
                      <p className="font-semibold text-emerald-700 dark:text-emerald-300">
                        Cash on Delivery eligible ({codElig?.activeUnpaidCodOrders ?? 0}/{codElig?.maxActiveUnpaidCodOrders ?? 2} active COD orders used)
                      </p>
                      <label className="flex items-start gap-2 cursor-pointer text-slate-700 dark:text-slate-200">
                        <input
                          type="checkbox"
                          checked={codConfirmed}
                          onChange={(e) => setCodConfirmed(e.target.checked)}
                          className="mt-0.5"
                        />
                        <span className="text-[11px]">
                          I confirm Cash on Delivery ({formatCurrency(estimatedTotal)} payable upon delivery; invoice issues once collected).
                        </span>
                      </label>
                    </>
                  )}
                </div>
              ) : (
                <label className="flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50/60 p-3 text-xs text-amber-900 dark:border-amber-900/60 dark:bg-amber-950/30 dark:text-amber-200 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={simulateFailure}
                    onChange={(e) => setSimulateFailure(e.target.checked)}
                    className="mt-0.5"
                  />
                  <span>
                    <strong className="flex items-center gap-1">
                      <ShieldAlert className="h-3.5 w-3.5" />
                      Simulate payment decline (Saga test)
                    </strong>
                    <span className="block text-[11px] opacity-80">
                      Triggers simulated decline in Payment Service and automatically restores reserved stock.
                    </span>
                  </span>
                </label>
              )}

              {(rzpState.phase === 'creating' || rzpState.phase === 'checkout_open' || rzpState.phase === 'verifying') && (
                <div className="rounded-xl border border-blue-200 bg-blue-50/70 p-3 text-xs text-blue-900 dark:border-blue-900 dark:bg-blue-950/50 dark:text-blue-200">
                  <div className="flex items-center gap-2 font-semibold">
                    <Clock className="h-4 w-4 animate-spin" />
                    {rzpState.phase === 'creating' && 'Creating V DigitaL SpacE & Razorpay Test Order...'}
                    {rzpState.phase === 'checkout_open' && 'Razorpay Checkout open — complete payment in modal...'}
                    {rzpState.phase === 'verifying' && 'Verifying HMAC-SHA256 payment signature on backend...'}
                  </div>
                </div>
              )}

              {(rzpState.phase === 'pending' || rzpState.phase === 'failed') && rzpState.order && (
                <div className="rounded-xl border border-amber-200 bg-amber-50/80 p-3.5 text-xs text-amber-900 dark:border-amber-900 dark:bg-amber-950/40 dark:text-amber-200 space-y-2">
                  <p className="font-bold">
                    {rzpState.phase === 'pending'
                      ? `Payment Pending — Order ${rzpState.order.reference}`
                      : `Payment Failed — Order ${rzpState.order.reference}`}
                  </p>
                  <p className="text-[11px] opacity-90">{rzpState.message}</p>
                  <button
                    type="button"
                    disabled={submitting}
                    onClick={handleRetryRazorpay}
                    className="inline-flex items-center gap-1.5 rounded-full bg-amber-700 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-amber-800 disabled:opacity-50 cursor-pointer"
                  >
                    <RefreshCw className="h-3.5 w-3.5" />
                    Retry Payment ({formatCurrency(rzpState.order.totalAmount ?? estimatedTotal)})
                  </button>
                </div>
              )}

              <div className="space-y-2 border-t border-slate-200 pt-4 text-sm dark:border-slate-800">
                <div className="flex justify-between text-slate-600 dark:text-slate-400">
                  <span>Subtotal</span>
                  <span className="tabular-nums">{formatCurrency(cartSubtotal)}</span>
                </div>
                {Number(store.cartMeta?.bulkDiscountTotal) > 0 && (
                  <div className="flex justify-between text-emerald-600 dark:text-emerald-400">
                    <span>Bulk Quantity Savings (incl. above)</span>
                    <span className="tabular-nums">-{formatCurrency(store.cartMeta.bulkDiscountTotal)}</span>
                  </div>
                )}
                {discountAmount > 0 && (
                  <div className="flex justify-between text-emerald-600 dark:text-emerald-400">
                    <span>Discount ({couponPreview.code})</span>
                    <span className="tabular-nums">-{formatCurrency(discountAmount)}</span>
                  </div>
                )}
                <div className="flex justify-between text-xs text-slate-500 dark:text-slate-400">
                  <span>Express Shipping</span>
                  <span className={remainingFreeShip === 0 ? 'font-semibold text-emerald-600 dark:text-emerald-400' : 'tabular-nums'}>
                    {remainingFreeShip === 0 ? 'FREE' : 'Calculated at dispatch'}
                  </span>
                </div>
                <div className="flex justify-between text-xs text-slate-500 dark:text-slate-400">
                  <span className="inline-flex items-center gap-1">
                    <FileText className="h-3 w-3" />
                    Incl. est. 18% GST
                  </span>
                  <span className="tabular-nums">{formatCurrency(includedGst)}</span>
                </div>
                <div className="flex justify-between font-display text-lg font-bold text-slate-900 dark:text-white pt-1.5 border-t border-dashed border-slate-200 dark:border-slate-800">
                  <span>Total</span>
                  <span className="tabular-nums">{formatCurrency(estimatedTotal)}</span>
                </div>
              </div>

              <button
                type="submit"
                disabled={submitting || (paymentMethod === 'COD' && (!codConfirmed || (codElig && !codElig.eligible)))}
                className="flex w-full items-center justify-center gap-2 rounded-full bg-slate-900 py-3.5 text-sm font-semibold text-white transition hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
              >
                {submitting
                  ? paymentMethod === 'RAZORPAY'
                    ? 'Processing Razorpay Payment...'
                    : 'Processing Order & Payment...'
                  : paymentMethod === 'RAZORPAY'
                    ? rzpState.order
                      ? `Retry Razorpay Payment (${formatCurrency(estimatedTotal)})`
                      : `Pay with Razorpay (${formatCurrency(estimatedTotal)})`
                    : `Place Order (${formatCurrency(estimatedTotal)})`}
                <ArrowRight className="h-4 w-4" />
              </button>

              <p className="text-center text-[11px] leading-relaxed text-slate-500 dark:text-slate-400">
                By placing an order, you acknowledge our{' '}
                <Link to="/terms" className="font-medium text-blue-600 hover:underline dark:text-blue-400">Terms</Link>,{' '}
                <Link to="/privacy" className="font-medium text-blue-600 hover:underline dark:text-blue-400">Privacy</Link>,{' '}
                <Link to="/refund-policy" className="font-medium text-blue-600 hover:underline dark:text-blue-400">Refund &amp; Cancellation</Link>, and{' '}
                <Link to="/shipping-policy" className="font-medium text-blue-600 hover:underline dark:text-blue-400">Shipping Policy</Link>.
              </p>
            </form>
          )}
        </div>
      </div>
    </div>
  )
}
