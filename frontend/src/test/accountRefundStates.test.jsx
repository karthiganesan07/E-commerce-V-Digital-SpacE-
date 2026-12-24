import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import AccountPage from '../pages/AccountPage'
import { getOrderPaymentStatus, getPaymentDisplayMeta } from '../lib/constants'

const mocks = vi.hoisted(() => ({
  user: { id: 'cust-1', firstname: 'Ada', lastname: 'Lovelace', email: 'ada@example.com', role: 'CUSTOMER' },
  updateUser: vi.fn(),
  orders: [],
  cancelOrder: vi.fn(),
  getPaymentsByOrder: vi.fn().mockResolvedValue([]),
  refreshMyOrders: vi.fn().mockResolvedValue([]),
  refreshProducts: vi.fn().mockResolvedValue([]),
  refreshNotifications: vi.fn().mockResolvedValue([]),
  notify: vi.fn(),
}))

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    user: mocks.user,
    updateUser: mocks.updateUser,
  }),
}))

vi.mock('../context/StoreContext', () => ({
  useStore: () => ({
    orders: mocks.orders,
    ordersLoading: false,
    ordersError: null,
    refreshMyOrders: mocks.refreshMyOrders,
    refreshProducts: mocks.refreshProducts,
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
      cancelOrder: mocks.cancelOrder,
      getPaymentsByOrder: mocks.getPaymentsByOrder,
    },
  }
})

describe('AccountPage refund states & retry UX', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.orders = [
      {
        id: 1,
        reference: 'ORD-PEND',
        status: 'CONFIRMED',
        refundStatus: 'REFUND_PENDING',
        refundId: 'rfnd_pend_1',
        refundAmount: 79.99,
        paymentMethod: 'RAZORPAY',
        totalAmount: 79.99,
        createdDate: '2026-12-21T10:00:00',
        orderLines: [],
      },
      {
        id: 2,
        reference: 'ORD-PROC',
        status: 'CONFIRMED',
        refundStatus: 'REFUND_PROCESSING',
        refundId: 'rfnd_proc_2',
        paymentMethod: 'RAZORPAY',
        totalAmount: 99.99,
        createdDate: '2026-12-21T10:05:00',
        orderLines: [],
      },
      {
        id: 3,
        reference: 'ORD-DONE',
        status: 'CANCELLED',
        refundStatus: 'REFUNDED',
        refundId: 'rfnd_done_3',
        refundAmount: 129.99,
        paymentMethod: 'RAZORPAY',
        totalAmount: 129.99,
        createdDate: '2026-12-21T10:10:00',
        refundedAt: '2026-12-21T10:11:00',
        orderLines: [],
      },
      {
        id: 4,
        reference: 'ORD-FAIL',
        status: 'CONFIRMED',
        refundStatus: 'REFUND_FAILED',
        refundError: 'Razorpay refund failed: invalid request sent',
        paymentMethod: 'RAZORPAY',
        totalAmount: 149.99,
        createdDate: '2026-12-21T10:15:00',
        orderLines: [],
      },
    ]
  })

  it('renders Refund Pending, Refund Processing, Refunded, and Refund Failed states with accurate actions', async () => {
    mocks.cancelOrder.mockResolvedValue({
      id: 4,
      reference: 'ORD-FAIL',
      status: 'CANCELLED',
      refundStatus: 'REFUNDED',
      refundId: 'rfnd_retry_4',
    })

    render(
      <MemoryRouter>
        <AccountPage />
      </MemoryRouter>
    )

    expect(screen.getByText('Refund Pending')).toBeInTheDocument()
    expect(screen.getByText('Refund Processing')).toBeInTheDocument()
    expect(screen.getByText('Refunded')).toBeInTheDocument()
    expect(screen.getByText('Refund Failed')).toBeInTheDocument()
    expect(screen.getByText(/Refund Error: Razorpay refund failed: invalid request sent/i)).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /Check Refund Status/i }).length).toBe(2)

    fireEvent.click(screen.getByRole('button', { name: /Retry Refund/i }))

    await waitFor(() => {
      expect(mocks.cancelOrder).toHaveBeenCalledWith(4, 'Cancelled by customer')
    })
    expect(mocks.notify).toHaveBeenCalledWith(expect.stringContaining('rfnd_retry_4'))
  })

  it('displays enriched insufficient merchant balance error and allows retry', async () => {
    mocks.orders = [
      {
        id: 2256,
        reference: 'ORD-261222184454-E8DC',
        status: 'CONFIRMED',
        refundStatus: 'REFUND_FAILED',
        refundError: 'Razorpay refund rejected due to insufficient Razorpay Test Mode merchant balance (available: ₹0.00, required: ₹129.99). Captured funds were likely settled out of the Razorpay account balance; add Refund Credits or complete a Razorpay Test Mode payment of at least ₹135.41 before clicking Retry Refund.',
        paymentMethod: 'RAZORPAY',
        totalAmount: 129.99,
        createdDate: '2026-12-22T18:44:54',
        orderLines: [],
      },
    ]
    mocks.cancelOrder.mockRejectedValue(new Error('Razorpay refund rejected due to insufficient Razorpay Test Mode merchant balance (available: ₹0.00, required: ₹129.99).'))

    render(
      <MemoryRouter>
        <AccountPage />
      </MemoryRouter>
    )

    expect(screen.getByText(/insufficient Razorpay Test Mode merchant balance \(available: ₹0\.00, required: ₹129\.99\)/i)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Retry Refund/i }))

    await waitFor(() => {
      expect(mocks.cancelOrder).toHaveBeenCalledWith(2256, 'Cancelled by customer')
    })
    expect(mocks.notify).toHaveBeenCalledWith(
      expect.stringContaining('insufficient Razorpay Test Mode merchant balance'),
      'error'
    )
  })

  it('displays failed payment attempts as Payment Failed instead of Refund Failed (Order #454 regression)', async () => {
    mocks.orders = [
      {
        id: 454,
        reference: 'ORD-261222100230-FA83',
        status: 'CONFIRMED',
        paymentStatus: 'PAID',
        paymentId: 505,
        refundStatus: 'NONE',
        paymentMethod: 'RAZORPAY',
        totalAmount: 99.99,
        createdDate: '2026-12-22T10:02:30',
        orderLines: [],
      },
    ]
    mocks.getPaymentsByOrder.mockResolvedValue([
      {
        id: 504,
        transactionId: 'pay_UExhR7YlRsFfYA',
        amount: 99.99,
        providerName: 'RAZORPAY',
        status: 'FAILED',
        failureReason: '[BAD_REQUEST_ERROR] International cards are not supported.',
        refundStatus: null,
        createdDate: '2026-12-22T10:02:30',
      },
      {
        id: 505,
        transactionId: 'pay_UEy0wyPpcfRyBz',
        amount: 99.99,
        providerName: 'RAZORPAY',
        status: 'SUCCEEDED',
        refundStatus: null,
        createdDate: '2026-12-22T10:21:33',
      },
    ])

    render(
      <MemoryRouter>
        <AccountPage />
      </MemoryRouter>
    )

    expect(screen.getByText('Confirmed')).toBeInTheDocument()
    expect(screen.getByText('Paid')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Details/i }))

    await waitFor(() => {
      expect(screen.getByText('pay_UEy0wyPpcfRyBz')).toBeInTheDocument()
      expect(screen.getByText('pay_UExhR7YlRsFfYA')).toBeInTheDocument()
    })

    expect(screen.getByText(/Payment Attempts \(2\)/i)).toBeInTheDocument()
    expect(screen.getByText(/1 succeeded · 1 failed/i)).toBeInTheDocument()
    expect(screen.getByText('Succeeded')).toBeInTheDocument()
    expect(screen.getByText('Payment Failed')).toBeInTheDocument()
    expect(screen.getByText(/Order payment/i)).toBeInTheDocument()
    expect(screen.getByText(/Prior failed attempt/i)).toBeInTheDocument()
    expect(screen.getByText(/International cards are not supported/i)).toBeInTheDocument()
    expect(screen.queryByText('Refund Failed')).not.toBeInTheDocument()
    expect(screen.queryByText('Refund Pending')).not.toBeInTheDocument()

    const bodyText = document.body.textContent || ''
    expect(bodyText.indexOf('pay_UEy0wyPpcfRyBz')).toBeLessThan(bodyText.indexOf('pay_UExhR7YlRsFfYA'))
  })

  it('maps payment and refund statuses distinctly via getPaymentDisplayMeta', () => {
    expect(getPaymentDisplayMeta({ status: 'FAILED', refundStatus: null })?.label).toBe('Payment Failed')
    expect(getPaymentDisplayMeta({ status: 'PENDING', refundStatus: null })?.label).toBe('Pending')
    expect(getPaymentDisplayMeta({ status: 'SUCCEEDED', refundStatus: null })?.label).toBe('Succeeded')
    expect(getPaymentDisplayMeta({ status: 'REFUND_FAILED', refundStatus: 'FAILED' })?.label).toBe('Refund Failed')
    expect(getPaymentDisplayMeta({ status: 'REFUND_PENDING', refundStatus: 'PENDING' })?.label).toBe('Refund Pending')
    expect(getPaymentDisplayMeta({ status: 'REFUND_PROCESSING', refundStatus: 'PROCESSING' })?.label).toBe('Refund Processing')
    expect(getPaymentDisplayMeta({ status: 'REFUNDED', refundStatus: 'PROCESSED' })?.label).toBe('Refunded')
    expect(getOrderPaymentStatus({ status: 'CONFIRMED', refundStatus: 'NONE' })).toBe('PAID')
    expect(getOrderPaymentStatus({ status: 'PAYMENT_FAILED', refundStatus: 'NONE' })).toBe('FAILED')
    expect(getOrderPaymentStatus({ status: 'PENDING', refundStatus: 'NONE' })).toBe('PENDING')
    expect(getOrderPaymentStatus({ status: 'CANCELLED', refundStatus: 'NONE' })).toBe('UNPAID')
    expect(getOrderPaymentStatus({ status: 'CANCELLED', refundStatus: 'REFUNDED' })).toBe('REFUNDED')
  })
})
