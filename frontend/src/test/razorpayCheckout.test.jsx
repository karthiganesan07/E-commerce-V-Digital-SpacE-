import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { render, screen, fireEvent, waitFor, act } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import CartPage from '../pages/CartPage'

const mocks = vi.hoisted(() => ({
  clearCart: vi.fn(),
  refreshProducts: vi.fn().mockResolvedValue([]),
  refreshMyOrders: vi.fn().mockResolvedValue([]),
  refreshNotifications: vi.fn().mockResolvedValue([]),
  notify: vi.fn(),
  createOrder: vi.fn(),
  createRazorpayOrder: vi.fn(),
  verifyRazorpayPayment: vi.fn(),
  failRazorpayPayment: vi.fn(),
  retryRazorpayPayment: vi.fn(),
  lastRzpOptions: null,
  rzpInstance: null,
}))

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    user: {
      id: 'c-1',
      firstname: 'Ada',
      lastname: 'Lovelace',
      email: 'ada@example.com',
      role: 'CUSTOMER',
      address: { street: '10 Downing St', houseNumber: '10', zipCode: '560001' },
    },
    isAuthenticated: true,
  }),
}))

vi.mock('../context/StoreContext', () => ({
  useStore: () => ({
    cart: [{ productId: 1, name: 'Keychron Q1', price: 2999.5, quantity: 1, categoryName: 'Keyboards' }],
    cartSubtotal: 2999.5,
    products: [{ id: 1, name: 'Keychron Q1', price: 2999.5, availableQuantity: 10, categoryName: 'Keyboards' }],
    updateCartQuantity: vi.fn(),
    removeFromCart: vi.fn(),
    clearCart: mocks.clearCart,
    refreshProducts: mocks.refreshProducts,
    refreshMyOrders: mocks.refreshMyOrders,
    refreshNotifications: mocks.refreshNotifications,
    notify: mocks.notify,
  }),
}))

vi.mock('../lib/api', async (importOriginal) => {
  const actual = await importOriginal()
  return {
    ...actual,
    api: {
      ...actual.api,
      createOrder: mocks.createOrder,
      createRazorpayOrder: mocks.createRazorpayOrder,
      verifyRazorpayPayment: mocks.verifyRazorpayPayment,
      failRazorpayPayment: mocks.failRazorpayPayment,
      retryRazorpayPayment: mocks.retryRazorpayPayment,
    },
  }
})

describe('CartPage Razorpay Test Mode Checkout.js flow', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.lastRzpOptions = null
    const handlers = {}

    window.Razorpay = function MockRazorpay(options) {
      mocks.lastRzpOptions = options
      mocks.rzpInstance = {
        on: (eventName, cb) => {
          handlers[eventName] = cb
        },
        emit: (eventName, payload) => handlers[eventName]?.(payload),
        open: vi.fn(),
      }
      return mocks.rzpInstance
    }

    mocks.createOrder.mockResolvedValue({
      id: 701,
      reference: 'ORD-RZP-701',
      totalAmount: 2999.5,
      paymentMethod: 'RAZORPAY',
      status: 'PENDING',
    })

    mocks.createRazorpayOrder.mockResolvedValue({
      paymentId: 91,
      orderId: 701,
      orderReference: 'ORD-RZP-701',
      razorpayOrderId: 'order_rzp_live_test_701',
      amount: 2999.5,
      amountInPaise: 299950,
      currency: 'INR',
      keyId: 'rzp_test_fallback123',
      status: 'PENDING',
      mode: 'TEST',
    })
  })

  afterEach(() => {
    delete window.Razorpay
  })

  it('opens Checkout.js in INR Test Mode, verifies signature via backend, and renders Success receipt', async () => {
    mocks.verifyRazorpayPayment.mockResolvedValue({
      id: 91,
      orderId: 701,
      amount: 2999.5,
      currency: 'INR',
      razorpayOrderId: 'order_rzp_live_test_701',
      razorpayPaymentId: 'pay_rzp_701',
      status: 'SUCCEEDED',
    })

    render(
      <MemoryRouter>
        <CartPage />
      </MemoryRouter>
    )

    fireEvent.click(screen.getByRole('button', { name: /Pay with Razorpay/i }))

    await waitFor(() => {
      expect(mocks.lastRzpOptions).not.toBeNull()
    })

    expect(mocks.lastRzpOptions.key).toMatch(/^rzp_test_/)
    expect(mocks.lastRzpOptions.currency).toBe('INR')
    expect(mocks.lastRzpOptions.amount).toBe(299950)
    expect(mocks.lastRzpOptions.order_id).toBe('order_rzp_live_test_701')
    expect(JSON.stringify(mocks.lastRzpOptions)).not.toMatch(/secret/i)

    await act(async () => {
      await mocks.lastRzpOptions.handler({
        razorpay_order_id: 'order_rzp_live_test_701',
        razorpay_payment_id: 'pay_rzp_701',
        razorpay_signature: 'valid_hmac_sig_701',
      })
    })

    await waitFor(() => {
      expect(screen.getByText(/Payment Verified & Order Confirmed/i)).toBeInTheDocument()
    })
    expect(screen.getByText(/pay_rzp_701/i)).toBeInTheDocument()
    expect(mocks.verifyRazorpayPayment).toHaveBeenCalledWith({
      orderId: 701,
      razorpayOrderId: 'order_rzp_live_test_701',
      razorpayPaymentId: 'pay_rzp_701',
      razorpaySignature: 'valid_hmac_sig_701',
    })
    expect(mocks.clearCart).toHaveBeenCalled()
  })

  it('handles Checkout payment failure, restores stock notice, and supports Retry Payment', async () => {
    mocks.failRazorpayPayment.mockResolvedValue({
      id: 91,
      orderId: 701,
      status: 'FAILED',
    })
    mocks.retryRazorpayPayment.mockResolvedValue({
      paymentId: 92,
      orderId: 701,
      orderReference: 'ORD-RZP-701',
      razorpayOrderId: 'order_rzp_retry_702',
      amount: 2999.5,
      amountInPaise: 299950,
      currency: 'INR',
      keyId: 'rzp_test_fallback123',
      status: 'PENDING',
      mode: 'TEST',
    })
    mocks.verifyRazorpayPayment.mockResolvedValue({
      id: 92,
      orderId: 701,
      amount: 2999.5,
      currency: 'INR',
      razorpayOrderId: 'order_rzp_retry_702',
      razorpayPaymentId: 'pay_rzp_retry_702',
      status: 'SUCCEEDED',
    })

    render(
      <MemoryRouter>
        <CartPage />
      </MemoryRouter>
    )

    fireEvent.click(screen.getByRole('button', { name: /Pay with Razorpay/i }))

    await waitFor(() => {
      expect(mocks.rzpInstance).not.toBeNull()
    })

    await act(async () => {
      await mocks.rzpInstance.emit('payment.failed', {
        error: {
          code: 'BAD_REQUEST_ERROR',
          description: 'Payment declined in test modal',
          metadata: { order_id: 'order_rzp_live_test_701', payment_id: 'pay_fail_701' },
        },
      })
    })

    await waitFor(() => {
      expect(screen.getByText(/Payment Failed — Order ORD-RZP-701/i)).toBeInTheDocument()
    })
    expect(mocks.clearCart).not.toHaveBeenCalled()
    expect(mocks.failRazorpayPayment).toHaveBeenCalledWith(
      expect.objectContaining({
        orderId: 701,
        razorpayOrderId: 'order_rzp_live_test_701',
        errorCode: 'BAD_REQUEST_ERROR',
      })
    )

    fireEvent.click(screen.getByRole('button', { name: /Retry Payment/i }))

    await waitFor(() => {
      expect(mocks.retryRazorpayPayment).toHaveBeenCalledWith(701, expect.any(String))
    })

    await act(async () => {
      await mocks.lastRzpOptions.handler({
        razorpay_order_id: 'order_rzp_retry_702',
        razorpay_payment_id: 'pay_rzp_retry_702',
        razorpay_signature: 'valid_retry_sig',
      })
    })

    await waitFor(() => {
      expect(screen.getByText(/Payment Verified & Order Confirmed/i)).toBeInTheDocument()
    })
    expect(mocks.clearCart).toHaveBeenCalled()
  })

  it('shows Pending state on modal dismiss and does not confirm when verification fails', async () => {
    mocks.failRazorpayPayment.mockResolvedValue({ id: 91, status: 'FAILED' })

    render(
      <MemoryRouter>
        <CartPage />
      </MemoryRouter>
    )

    fireEvent.click(screen.getByRole('button', { name: /Pay with Razorpay/i }))

    await waitFor(() => {
      expect(mocks.lastRzpOptions).not.toBeNull()
    })

    await act(async () => {
      await mocks.lastRzpOptions.modal.ondismiss()
    })

    await waitFor(() => {
      expect(screen.getByText(/Payment Pending — Order ORD-RZP-701/i)).toBeInTheDocument()
    })
    expect(mocks.clearCart).not.toHaveBeenCalled()

    const actualApiModule = await vi.importActual('../lib/api')
    mocks.retryRazorpayPayment.mockResolvedValue({
      paymentId: 93,
      orderId: 701,
      orderReference: 'ORD-RZP-701',
      razorpayOrderId: 'order_rzp_retry_703',
      amount: 2999.5,
      amountInPaise: 299950,
      currency: 'INR',
      keyId: 'rzp_test_fallback123',
      status: 'PENDING',
      mode: 'TEST',
    })
    mocks.verifyRazorpayPayment.mockRejectedValue(
      new actualApiModule.ApiError('Invalid Razorpay payment signature.', { status: 400 })
    )

    fireEvent.click(screen.getByRole('button', { name: /Retry Payment/i }))

    await waitFor(() => {
      expect(mocks.lastRzpOptions.order_id).toBe('order_rzp_retry_703')
    })

    await act(async () => {
      await mocks.lastRzpOptions.handler({
        razorpay_order_id: 'order_rzp_retry_703',
        razorpay_payment_id: 'pay_forged',
        razorpay_signature: 'bad_sig',
      })
    })

    await waitFor(() => {
      expect(screen.getAllByText(/Invalid Razorpay payment signature/i).length).toBeGreaterThan(0)
    })
    expect(mocks.clearCart).not.toHaveBeenCalled()
  })
})
