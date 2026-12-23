import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import AccountPage from '../pages/AccountPage'

const mocks = vi.hoisted(() => ({
  user: { id: 'cust-1', firstname: 'Asha', lastname: 'Rao', email: 'asha@example.com', role: 'CUSTOMER' },
  updateUser: vi.fn(),
  orders: [],
  getPaymentsByOrder: vi.fn().mockResolvedValue([]),
  getMyInvoices: vi.fn().mockResolvedValue([]),
  getInvoiceByOrder: vi.fn().mockResolvedValue(null),
  generateInvoice: vi.fn(),
  downloadInvoicePdf: vi.fn().mockResolvedValue('VDS-INV-2026-00406.pdf'),
  generateCreditNote: vi.fn(),
  downloadCreditNotePdf: vi.fn().mockResolvedValue('VDS-CN-2026-00406.pdf'),
  refreshMyOrders: vi.fn().mockResolvedValue([]),
  refreshProducts: vi.fn().mockResolvedValue([]),
  refreshNotifications: vi.fn().mockResolvedValue([]),
  notify: vi.fn(),
}))

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({ user: mocks.user, updateUser: mocks.updateUser }),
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
      getPaymentsByOrder: mocks.getPaymentsByOrder,
      getMyInvoices: mocks.getMyInvoices,
      getInvoiceByOrder: mocks.getInvoiceByOrder,
      generateInvoice: mocks.generateInvoice,
      downloadInvoicePdf: mocks.downloadInvoicePdf,
      generateCreditNote: mocks.generateCreditNote,
      downloadCreditNotePdf: mocks.downloadCreditNotePdf,
    },
  }
})

describe('AccountPage GST invoices & credit notes', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.orders = [
      {
        id: 406,
        reference: 'ORD-406',
        status: 'CANCELLED',
        refundStatus: 'REFUNDED',
        refundId: 'rfnd_406',
        refundAmount: 99.99,
        paymentMethod: 'RAZORPAY',
        totalAmount: 99.99,
        createdDate: '2026-12-22T10:00:00',
        orderLines: [],
      },
      {
        id: 453,
        reference: 'ORD-453',
        status: 'PENDING',
        refundStatus: 'NONE',
        paymentMethod: 'RAZORPAY',
        totalAmount: 129.99,
        createdDate: '2026-12-22T11:00:00',
        orderLines: [],
      },
    ]
  })

  it('shows empty state and error state in Invoices & Billing tab', async () => {
    mocks.getMyInvoices.mockResolvedValueOnce([])
    render(<MemoryRouter><AccountPage /></MemoryRouter>)

    fireEvent.click(screen.getByRole('button', { name: /Invoices & Billing/i }))
    await waitFor(() => {
      expect(screen.getByText(/No invoices generated yet/i)).toBeInTheDocument()
    })

    mocks.getMyInvoices.mockRejectedValueOnce(new Error('Invoice service unreachable'))
    fireEvent.click(screen.getByRole('button', { name: /Refresh Invoices/i }))
    await waitFor(() => {
      expect(screen.getByText(/Invoice service unreachable/i)).toBeInTheDocument()
    })
  })

  it('renders invoice history with GST breakdown, credit note, and triggers PDF downloads', async () => {
    mocks.getMyInvoices.mockResolvedValueOnce([
      {
        id: 11,
        invoiceNumber: 'VDS-INV-2026-00406',
        orderId: 406,
        orderReference: 'ORD-406',
        supplyType: 'INTRA_STATE',
        gstRate: 18,
        taxableAmount: 84.74,
        cgstAmount: 7.63,
        sgstAmount: 7.62,
        igstAmount: 0,
        totalTaxAmount: 15.25,
        grandTotal: 99.99,
        paymentStatus: 'REFUNDED',
        invoiceDate: '2026-12-22T10:00:00',
        creditNotes: [
          {
            id: 21,
            creditNoteNumber: 'VDS-CN-2026-00406',
            refundReferenceId: 'rfnd_406',
            totalTaxAdjustment: 15.25,
            refundAmount: 99.99,
            issuedDate: '2026-12-22T10:15:00',
          },
        ],
      },
    ])

    render(<MemoryRouter><AccountPage /></MemoryRouter>)
    fireEvent.click(screen.getByRole('button', { name: /Invoices & Billing/i }))

    await waitFor(() => {
      expect(screen.getByText('VDS-INV-2026-00406')).toBeInTheDocument()
      expect(screen.getByText('VDS-CN-2026-00406')).toBeInTheDocument()
    })

    expect(screen.getByText(/CGST \+ SGST · 18%/i)).toBeInTheDocument()
    expect(screen.getByText(/rfnd_406/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /^Download PDF$/i }))
    await waitFor(() => {
      expect(mocks.downloadInvoicePdf).toHaveBeenCalledWith(11, 'VDS-INV-2026-00406')
    })

    fireEvent.click(screen.getByRole('button', { name: /Credit Note PDF/i }))
    await waitFor(() => {
      expect(mocks.downloadCreditNotePdf).toHaveBeenCalledWith(21, 'VDS-CN-2026-00406')
    })
  })

  it('supports generating/downloading invoice and credit note from Order Details and blocks unpaid orders', async () => {
    mocks.generateInvoice.mockResolvedValueOnce({
      id: 11,
      orderId: 406,
      invoiceNumber: 'VDS-INV-2026-00406',
      invoiceDate: '2026-12-22T10:00:00',
    })
    mocks.generateCreditNote.mockResolvedValueOnce({
      id: 21,
      creditNoteNumber: 'VDS-CN-2026-00406',
    })

    render(<MemoryRouter><AccountPage /></MemoryRouter>)

    const detailButtons = screen.getAllByRole('button', { name: /Details/i })
    // Order #406 (refunded)
    fireEvent.click(detailButtons[0])
    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Download GST Invoice \(PDF\)/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /Download Credit Note \(PDF\)/i })).toBeInTheDocument()
    })

    fireEvent.click(screen.getByRole('button', { name: /Download GST Invoice \(PDF\)/i }))
    await waitFor(() => {
      expect(mocks.generateInvoice).toHaveBeenCalledWith(406)
      expect(mocks.downloadInvoicePdf).toHaveBeenCalledWith(11, 'VDS-INV-2026-00406')
    })

    fireEvent.click(screen.getByRole('button', { name: /Download Credit Note \(PDF\)/i }))
    await waitFor(() => {
      expect(mocks.generateCreditNote).toHaveBeenCalledWith(406)
      expect(mocks.downloadCreditNotePdf).toHaveBeenCalledWith(21, 'VDS-CN-2026-00406')
    })

    // Order #453 (PENDING - unpaid)
    fireEvent.click(detailButtons[1])
    await waitFor(() => {
      expect(screen.getByText(/GST invoice will be available once payment is confirmed/i)).toBeInTheDocument()
    })
    expect(screen.queryByRole('button', { name: /Download GST Invoice \(PDF\)/i })).not.toBeInTheDocument()
  })
})
