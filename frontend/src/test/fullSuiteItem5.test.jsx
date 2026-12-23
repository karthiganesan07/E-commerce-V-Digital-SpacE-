import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import LoginPage from '../pages/LoginPage'
import RegisterPage from '../pages/RegisterPage'
import Navbar from '../components/Navbar'
import AdminDashboardPage from '../pages/AdminDashboardPage'
import { ThemeProvider } from '../context/ThemeContext'

const mocks = vi.hoisted(() => ({
  auth: {
    user: { id: 'u-1', firstname: 'Asha', lastname: 'Rao', role: 'CUSTOMER' },
    isAuthenticated: true,
    isAdmin: false,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  },
  store: {
    cartCount: 2,
    setCartOpen: vi.fn(),
    setAiDrawerOpen: vi.fn(),
    wishlist: [{ id: 1 }],
    apiStatus: 'online',
    notifications: [],
    unreadCount: 0,
    refreshNotifications: vi.fn(),
    markNotificationRead: vi.fn(),
    markAllRead: vi.fn(),
    notify: vi.fn(),
    refreshProducts: vi.fn().mockResolvedValue([]),
    refreshCategories: vi.fn().mockResolvedValue([]),
  },
  api: {
    getAdminAnalytics: vi.fn().mockResolvedValue({
      totalRevenue: 12500.5,
      totalOrders: 39,
      averageOrderValue: 320.53,
      lowStockCount: 3,
      totalCustomers: 12,
      revenueByDate: [{ date: '2026-12-22', revenue: 12500.5 }],
      ordersByStatus: [{ status: 'CONFIRMED', count: 20 }],
    }),
    aiAdminSummary: vi.fn().mockResolvedValue({ mode: 'fallback', summary: 'Healthy sales velocity.' }),
    getProducts: vi.fn().mockResolvedValue([]),
    getCategories: vi.fn().mockResolvedValue([]),
    getOrders: vi.fn().mockResolvedValue([
      { id: 406, reference: 'ORD-406', customerId: 'cust-1', totalAmount: 99.99, status: 'CANCELLED', refundStatus: 'REFUNDED', refundId: 'rfnd_406', createdDate: '2026-12-22T10:00:00' },
    ]),
    getPayments: vi.fn().mockResolvedValue([]),
    getCoupons: vi.fn().mockResolvedValue([]),
    getAdminReviews: vi.fn().mockResolvedValue([]),
    getCustomers: vi.fn().mockResolvedValue([]),
    getAuditLogs: vi.fn().mockResolvedValue([
      { id: 'a1', timestamp: '2026-12-22T10:00:00', actorEmail: 'admin@deskforge.local', action: 'UPDATE_ORDER_STATUS', entityType: 'ORDER', entityId: '406', afterSummary: 'Status -> CANCELLED', correlationId: 'corr-1' },
    ]),
    getAdminInvoices: vi.fn().mockResolvedValue([
      {
        id: 11,
        invoiceNumber: 'VDS-INV-2026-00406',
        orderId: 406,
        orderReference: 'ORD-406',
        customerId: 'cust-1',
        customerName: 'Asha Rao',
        supplyType: 'INTRA_STATE',
        taxableAmount: 84.74,
        cgstAmount: 7.63,
        sgstAmount: 7.62,
        igstAmount: 0,
        grandTotal: 99.99,
        invoiceDate: '2026-12-22T10:00:00',
        creditNotes: [{ id: 21, creditNoteNumber: 'VDS-CN-2026-00406' }],
      },
    ]),
    downloadInvoicePdf: vi.fn().mockResolvedValue('VDS-INV-2026-00406.pdf'),
    downloadCreditNotePdf: vi.fn().mockResolvedValue('VDS-CN-2026-00406.pdf'),
    downloadExportCsv: vi.fn().mockResolvedValue(undefined),
    recordAuditLog: vi.fn().mockResolvedValue({}),
  },
}))

vi.mock('../context/AuthContext', () => ({
  useAuth: () => mocks.auth,
}))

vi.mock('../context/StoreContext', () => ({
  useStore: () => mocks.store,
}))

vi.mock('../components/NotificationBell', () => ({
  default: () => <button type="button" aria-label="Notifications">Bell</button>,
}))

vi.mock('../lib/api', async (importOriginal) => {
  const actual = await importOriginal()
  return { ...actual, api: { ...actual.api, ...mocks.api } }
})

vi.mock('recharts', () => ({
  ResponsiveContainer: ({ children }) => <div data-testid="chart">{children}</div>,
  AreaChart: ({ children }) => <div>{children}</div>,
  BarChart: ({ children }) => <div>{children}</div>,
  Area: () => null,
  Bar: () => null,
  XAxis: () => null,
  YAxis: () => null,
  Tooltip: () => null,
  CartesianGrid: () => null,
}))

describe('Item 5 Frontend E2E-style Suite', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    document.documentElement.classList.remove('dark')
    mocks.auth.isAuthenticated = true
    mocks.auth.isAdmin = false
    mocks.auth.user = { id: 'u-1', firstname: 'Asha', lastname: 'Rao', role: 'CUSTOMER' }
  })

  it('LoginPage displays error on failure and routes ADMIN users to /admin', async () => {
    mocks.auth.login.mockRejectedValueOnce(new Error('Invalid email or password'))
    render(
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/admin" element={<div>ADMIN HOME</div>} />
          <Route path="/account" element={<div>ACCOUNT HOME</div>} />
        </Routes>
      </MemoryRouter>
    )

    fireEvent.change(screen.getByLabelText(/Email address/i), { target: { value: 'wrong@example.com' } })
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'BadPass123' } })
    fireEvent.click(screen.getByRole('button', { name: /Sign in/i }))

    await waitFor(() => {
      expect(screen.getByText(/Invalid email or password/i)).toBeInTheDocument()
    })

    mocks.auth.login.mockResolvedValueOnce({ user: { firstname: 'Boss', role: 'ADMIN' } })
    fireEvent.click(screen.getByRole('button', { name: /Sign in/i }))
    await waitFor(() => {
      expect(screen.getByText('ADMIN HOME')).toBeInTheDocument()
    })
  })

  it('RegisterPage surfaces backend fieldErrors and navigates to /account on success', async () => {
    const err = new Error('Validation failed.')
    err.fieldErrors = { email: 'Email already exists' }
    mocks.auth.register.mockRejectedValueOnce(err)

    render(
      <MemoryRouter initialEntries={['/register']}>
        <Routes>
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/account" element={<div>WELCOME ACCOUNT</div>} />
        </Routes>
      </MemoryRouter>
    )

    fireEvent.change(screen.getByLabelText(/First name/i), { target: { value: 'Asha' } })
    fireEvent.change(screen.getByLabelText(/Last name/i), { target: { value: 'Rao' } })
    fireEvent.change(screen.getByLabelText(/Email address/i), { target: { value: 'asha@example.com' } })
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'StrongPass1!' } })
    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }))

    await waitFor(() => {
      expect(screen.getByText(/Email already exists/i)).toBeInTheDocument()
    })

    mocks.auth.register.mockResolvedValueOnce({ user: { firstname: 'Asha', role: 'CUSTOMER' } })
    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }))
    await waitFor(() => {
      expect(screen.getByText('WELCOME ACCOUNT')).toBeInTheDocument()
    })
  })

  it('Navbar renders V DigitaL SpacE branding, toggles Dark/Light mode, hides Admin from CUSTOMER, and toggles mobile menu', () => {
    render(
      <ThemeProvider>
        <MemoryRouter>
          <Navbar />
        </MemoryRouter>
      </ThemeProvider>
    )

    expect(screen.getByText('V DigitaL SpacE')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /^Admin$/i })).not.toBeInTheDocument()

    const themeBtn = screen.getByRole('button', { name: /Switch to dark mode/i })
    fireEvent.click(themeBtn)
    expect(document.documentElement.classList.contains('dark')).toBe(true)
    expect(localStorage.getItem('deskforge_theme_v1')).toBe('dark')

    fireEvent.click(screen.getByRole('button', { name: /Switch to light mode/i }))
    expect(document.documentElement.classList.contains('dark')).toBe(false)

    fireEvent.click(screen.getByRole('button', { name: /Toggle navigation menu/i }))
    expect(screen.getByRole('link', { name: /Wishlist \(1\)/i })).toBeInTheDocument()
  })

  it('AdminDashboardPage renders analytics, exports CSV, searches Invoices, downloads PDFs, and displays Audit Logs', async () => {
    mocks.auth.isAdmin = true
    mocks.auth.user = { id: 'adm-1', firstname: 'Admin', lastname: 'User', role: 'ADMIN' }

    render(
      <MemoryRouter>
        <AdminDashboardPage />
      </MemoryRouter>
    )

    await waitFor(() => {
      expect(screen.getByText('V DigitaL SpacE Command Center')).toBeInTheDocument()
      expect(screen.getByText('Healthy sales velocity.')).toBeInTheDocument()
      expect(screen.getByText('39')).toBeInTheDocument()
    })

    fireEvent.click(screen.getByRole('button', { name: /Orders CSV/i }))
    await waitFor(() => {
      expect(mocks.api.downloadExportCsv).toHaveBeenCalledWith('orders')
    })

    fireEvent.click(screen.getByRole('button', { name: /^Invoices$/i }))
    await waitFor(() => {
      expect(screen.getByText('VDS-INV-2026-00406')).toBeInTheDocument()
      expect(screen.getByText('VDS-CN-2026-00406')).toBeInTheDocument()
    })

    fireEvent.change(screen.getByPlaceholderText(/Order ID/i), { target: { value: '406' } })
    fireEvent.click(screen.getByRole('button', { name: /Lookup Invoices/i }))
    await waitFor(() => {
      expect(mocks.api.getAdminInvoices).toHaveBeenCalledWith({
        orderId: '406',
        invoiceNumber: undefined,
        customerId: undefined,
      })
    })

    fireEvent.click(screen.getByRole('button', { name: /^PDF$/i }))
    await waitFor(() => {
      expect(mocks.api.downloadInvoicePdf).toHaveBeenCalledWith(11, 'VDS-INV-2026-00406')
    })

    fireEvent.click(screen.getByRole('button', { name: /VDS-CN-2026-00406/i }))
    await waitFor(() => {
      expect(mocks.api.downloadCreditNotePdf).toHaveBeenCalledWith(21, 'VDS-CN-2026-00406')
    })

    fireEvent.click(screen.getByRole('button', { name: /Audit Log/i }))
    await waitFor(() => {
      expect(screen.getByText(/UPDATE_ORDER_STATUS/i)).toBeInTheDocument()
    })
  })
})
