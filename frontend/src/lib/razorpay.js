import { api } from './api'

const RAZORPAY_SCRIPT_URL = 'https://checkout.razorpay.com/v1/checkout.js'

let scriptPromise = null

export function getRazorpayPublicKeyId() {
  return (import.meta.env.VITE_RAZORPAY_KEY_ID || '').trim()
}

export function loadRazorpayCheckout() {
  if (typeof window !== 'undefined' && typeof window.Razorpay === 'function') {
    return Promise.resolve(window.Razorpay)
  }
  if (scriptPromise) {
    return scriptPromise
  }

  scriptPromise = new Promise((resolve, reject) => {
    const existing = document.querySelector(`script[src="${RAZORPAY_SCRIPT_URL}"]`)
    if (existing) {
      existing.addEventListener('load', () => {
        if (typeof window.Razorpay === 'function') {
          resolve(window.Razorpay)
        } else {
          scriptPromise = null
          reject(new Error('Razorpay Checkout SDK loaded without window.Razorpay.'))
        }
      })
      existing.addEventListener('error', () => {
        scriptPromise = null
        reject(new Error('Failed to load Razorpay Checkout script.'))
      })
      return
    }

    const script = document.createElement('script')
    script.src = RAZORPAY_SCRIPT_URL
    script.async = true
    script.onload = () => {
      if (typeof window.Razorpay === 'function') {
        resolve(window.Razorpay)
      } else {
        scriptPromise = null
        reject(new Error('Razorpay Checkout SDK unavailable after load.'))
      }
    }
    script.onerror = () => {
      scriptPromise = null
      reject(new Error('Unable to load Razorpay Checkout. Check internet connectivity or browser blockers.'))
    }
    document.body.appendChild(script)
  })

  return scriptPromise
}

export function __resetRazorpayLoaderForTests() {
  scriptPromise = null
}

export async function executeRazorpayPayment({
  order,
  user,
  retry = false,
  idempotencyKey,
  onPhaseChange,
}) {
  if (!order?.id) {
    throw new Error('V DigitaL SpacE order is missing before Razorpay checkout.')
  }

  onPhaseChange?.('creating')
  const rzpOrder = retry
    ? await api.retryRazorpayPayment(order.id, idempotencyKey)
    : await api.createRazorpayOrder(order.id, idempotencyKey)

  const key = getRazorpayPublicKeyId() || (rzpOrder.keyId || '').trim()
  if (!key) {
    throw new Error('Razorpay Test Mode Key ID is not configured.')
  }
  if (!key.startsWith('rzp_test_')) {
    throw new Error('Only Razorpay Test Mode keys (rzp_test_...) are permitted in this environment.')
  }

  const RazorpayConstructor = await loadRazorpayCheckout()
  onPhaseChange?.('checkout_open', rzpOrder)

  return new Promise((resolve) => {
    let settled = false
    const fullName = [user?.firstname, user?.lastname].filter(Boolean).join(' ').trim()

    const rzp = new RazorpayConstructor({
      key,
      amount: rzpOrder.amountInPaise,
      currency: rzpOrder.currency || 'INR',
      name: 'V DigitaL SpacE',
      description: `Order ${order.reference}`,
      order_id: rzpOrder.razorpayOrderId,
      prefill: {
        name: fullName || undefined,
        email: user?.email || undefined,
      },
      notes: {
        deskforge_order_id: String(order.id),
        deskforge_order_ref: String(order.reference || ''),
      },
      theme: {
        color: '#2563eb',
      },
      handler: async (response) => {
        if (settled) return
        settled = true
        onPhaseChange?.('verifying', rzpOrder)
        try {
          const verifiedPayment = await api.verifyRazorpayPayment({
            orderId: order.id,
            razorpayOrderId: response.razorpay_order_id,
            razorpayPaymentId: response.razorpay_payment_id,
            razorpaySignature: response.razorpay_signature,
          })
          resolve({
            outcome: 'succeeded',
            order,
            payment: verifiedPayment,
            rzpOrder,
          })
        } catch (err) {
          if (err?.status !== 409) {
            await api.failRazorpayPayment({
              orderId: order.id,
              razorpayOrderId: response.razorpay_order_id || rzpOrder.razorpayOrderId,
              razorpayPaymentId: response.razorpay_payment_id || '',
              errorCode: 'VERIFICATION_FAILED',
              errorDescription: err?.message || 'Backend Razorpay signature verification failed.',
            }).catch(() => {})
          }
          resolve({
            outcome: 'failed',
            dismissed: false,
            status: err?.status || 400,
            correlationId: err?.correlationId,
            reason: err?.message || 'Payment verification failed.',
            code: 'VERIFICATION_FAILED',
            order,
            rzpOrder,
          })
        }
      },
      modal: {
        ondismiss: async () => {
          if (settled) return
          settled = true
          onPhaseChange?.('pending', rzpOrder)
          const cancelledPayment = await api.failRazorpayPayment({
            orderId: order.id,
            razorpayOrderId: rzpOrder.razorpayOrderId,
            razorpayPaymentId: '',
            errorCode: 'CHECKOUT_DISMISSED',
            errorDescription: 'Razorpay Checkout was closed before payment completion.',
          }).catch(() => null)
          resolve({
            outcome: 'pending',
            dismissed: true,
            status: 402,
            reason: 'Checkout closed before payment completion. Reserved stock has been restored — you can retry payment anytime.',
            code: 'CHECKOUT_DISMISSED',
            payment: cancelledPayment,
            order,
            rzpOrder,
          })
        },
      },
    })

    if (typeof rzp.on === 'function') {
      rzp.on('payment.failed', async (failEvt) => {
        if (settled) return
        settled = true
        const code = failEvt?.error?.code || 'RAZORPAY_PAYMENT_FAILED'
        const desc = failEvt?.error?.description || failEvt?.error?.reason || 'Payment failed in Razorpay Checkout.'
        const rzpPid = failEvt?.error?.metadata?.payment_id || ''
        const rzpOid = failEvt?.error?.metadata?.order_id || rzpOrder.razorpayOrderId
        const failedPayment = await api.failRazorpayPayment({
          orderId: order.id,
          razorpayOrderId: rzpOid,
          razorpayPaymentId: rzpPid,
          errorCode: code,
          errorDescription: desc,
        }).catch(() => null)
        resolve({
          outcome: 'failed',
          dismissed: false,
          status: 402,
          reason: `${desc} Reserved stock has been restored.`,
          code,
          payment: failedPayment,
          order,
          rzpOrder,
        })
      })
    }

    rzp.open()
  })
}
