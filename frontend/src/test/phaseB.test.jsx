import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ForgotPasswordPage from '../pages/ForgotPasswordPage'
import ResetPasswordPage from '../pages/ResetPasswordPage'
import VerifyEmailPage from '../pages/VerifyEmailPage'
import ReturnsPage from '../pages/ReturnsPage'
import CartPage from '../pages/CartPage'
import ProductDetailPage from '../pages/ProductDetailPage'
import { api } from '../lib/api'
import { useAuth } from '../context/AuthContext'
import { useStore } from '../context/StoreContext'

vi.mock('../context/AuthContext', () => ({
  useAuth: vi.fn(),
}))

vi.mock('../context/StoreContext', () => ({
  useStore: vi.fn(),
}))

describe('Phase B Core E-Commerce UI Flows', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    useAuth.mockReturnValue({
      isAuthenticated: true,
      user: {
        id: 'cust-1',
        firstname: 'Asha',
        lastname: 'Rao',
        email: 'asha@gmail.com',
        role: 'CUSTOMER',
        emailVerified: true,
      },
      refreshSession: vi.fn(),
    })
    useStore.mockReturnValue({
      products: [
        {
          id: 70,
          sku: 'DF-LAN-01',
          name: 'Cat6 Shielded Cable Pack',
          brand: 'VDS',
          categoryName: 'Cables',
          price: 500,
          availableQuantity: 50,
          active: true,
        },
      ],
      cart: [
        {
          productId: 70,
          name: 'Cat6 Shielded Cable Pack',
          quantity: 10,
          price: 500,
          effectivePrice: 500,
          bulkUnitPrice: 400,
          lineBulkSavings: 1000,
          appliedBulkRuleName: 'Cable 10+',
          lineTotal: 4000,
        },
      ],
      cartSubtotal: 4000,
      cartMeta: { subtotal: 4000, bulkDiscountTotal: 1000 },
      updateCartQuantity: vi.fn(),
      removeFromCart: vi.fn(),
      clearCart: vi.fn(),
      refreshProducts: vi.fn().mockResolvedValue([]),
      refreshMyOrders: vi.fn().mockResolvedValue([]),
      refreshNotifications: vi.fn().mockResolvedValue([]),
      addToCart: vi.fn(),
      toggleWishlist: vi.fn(),
      isWishlisted: () => false,
      toggleCompare: vi.fn(),
      isCompared: () => false,
      recordProductView: vi.fn(),
      toggleRestockWatch: vi.fn(),
      isWatchingRestock: () => false,
      notify: vi.fn(),
    })
  })

  it('submits Forgot Password, validates Reset Password token, and verifies email', async () => {
    const forgotSpy = vi.spyOn(api, 'forgotPassword').mockResolvedValue({
      message: 'If an account exists, reset instructions have been sent.',
    })
    const validateSpy = vi.spyOn(api, 'validateResetToken').mockResolvedValue({ valid: true })
    const resetSpy = vi.spyOn(api, 'resetPassword').mockResolvedValue({ message: 'Updated' })
    const verifySpy = vi.spyOn(api, 'verifyEmail').mockResolvedValue({ message: 'Email verified!' })

    const user = userEvent.setup()

    const { unmount } = render(
      <MemoryRouter>
        <ForgotPasswordPage />
      </MemoryRouter>
    )
    await user.type(screen.getByLabelText(/registered email address/i), 'asha@gmail.com')
    await user.click(screen.getByRole('button', { name: /send reset link/i }))
    expect(forgotSpy).toHaveBeenCalledWith('asha@gmail.com')
    expect(await screen.findByText(/reset instructions have been sent/i)).toBeInTheDocument()
    unmount()

    const resetMount = render(
      <MemoryRouter initialEntries={['/reset-password?token=tok_123']}>
        <Routes>
          <Route path="/reset-password" element={<ResetPasswordPage />} />
        </Routes>
      </MemoryRouter>
    )
    await waitFor(() => expect(validateSpy).toHaveBeenCalledWith('tok_123'))
    await user.type(screen.getByLabelText(/new password \(min 8/i), 'Secret123!')
    await user.type(screen.getByLabelText(/confirm new password/i), 'Secret123!')
    await user.click(screen.getByRole('button', { name: /reset password/i }))
    expect(resetSpy).toHaveBeenCalledWith({ token: 'tok_123', newPassword: 'Secret123!' })
    expect(await screen.findByText(/password updated cleanly/i)).toBeInTheDocument()
    resetMount.unmount()

    render(
      <MemoryRouter initialEntries={['/verify-email?token=ver_999']}>
        <Routes>
          <Route path="/verify-email" element={<VerifyEmailPage />} />
        </Routes>
      </MemoryRouter>
    )
    await waitFor(() => expect(verifySpy).toHaveBeenCalledWith('ver_999'))
    expect(await screen.findByText(/email verified/i)).toBeInTheDocument()
  })

  it('displays Bulk Pricing tiers on Product Detail page', async () => {
    vi.spyOn(api, 'getProductById').mockResolvedValue({
      id: 70,
      sku: 'DF-LAN-01',
      name: 'Cat6 Shielded Cable Pack',
      brand: 'VDS',
      categoryName: 'Cables',
      price: 500,
      availableQuantity: 50,
      active: true,
      description: 'Enterprise Cat6 pack',
    })
    vi.spyOn(api, 'getProductReviews').mockResolvedValue([])
    vi.spyOn(api, 'aiRecommendations').mockResolvedValue({ products: [] })
    vi.spyOn(api, 'getProductBulkPricing').mockResolvedValue([
      {
        ruleId: 2,
        ruleName: 'Cable 10+',
        minQuantity: 10,
        maxQuantity: null,
        unitPrice: 400,
        savingsPerUnit: 100,
        discountPercent: 20,
      },
    ])

    render(
      <MemoryRouter initialEntries={['/products/70']}>
        <Routes>
          <Route path="/products/:id" element={<ProductDetailPage />} />
        </Routes>
      </MemoryRouter>
    )

    expect(await screen.findByText(/volume & bulk quantity pricing/i)).toBeInTheDocument()
    expect(screen.getByText(/10\+ units/i)).toBeInTheDocument()
    expect(screen.getByText(/save 20%/i)).toBeInTheDocument()
  })

  it('renders COD eligibility check, saved address selection, and Bulk Discount savings on Cart checkout', async () => {
    vi.spyOn(api, 'getMyAddresses').mockResolvedValue([
      {
        id: 'addr-1',
        label: 'Office',
        fullName: 'Asha Rao',
        phone: '9876543210',
        street: 'MG Road',
        houseNumber: '42',
        city: 'Bengaluru',
        state: 'KA',
        zipCode: '560001',
        country: 'India',
        isDefault: true,
      },
    ])
    const codSpy = vi.spyOn(api, 'checkCodEligibility').mockResolvedValue({
      eligible: true,
      reasons: [],
      activeUnpaidCodOrders: 0,
      maxActiveUnpaidCodOrders: 2,
    })

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <CartPage />
      </MemoryRouter>
    )

    expect(await screen.findByText(/Cable 10\+: -/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Office · 560001/i })).toBeInTheDocument()

    await user.click(screen.getByLabelText(/Cash on Delivery \(COD\)/i))
    await waitFor(() => expect(codSpy).toHaveBeenCalled())
    expect(await screen.findByText(/Cash on Delivery eligible \(0\/2/i)).toBeInTheDocument()
  })

  it('renders customer Return RMA tracking timeline', async () => {
    vi.spyOn(api, 'getMyReturns').mockResolvedValue([
      {
        id: 1,
        rmaNumber: 'RMA-2026-ABCD1234',
        orderId: 950,
        orderReference: 'ORD-RET-950',
        productId: 55,
        productName: 'Mechanical Keyboard',
        quantity: 1,
        refundAmount: 1999,
        resolutionType: 'REFUND',
        reasonCode: 'DEFECTIVE_OR_DAMAGED',
        status: 'QC_PASSED',
        qcResult: 'PASSED',
        qcNotes: 'Key switch fault confirmed',
        pickupLabel: 'LBL-RMA-2026-ABCD1234-REV',
        createdAt: '2026-12-24T09:00:00',
        timeline: [
          { id: 1, toStatus: 'REQUESTED', notes: 'Customer submitted REFUND request', createdAt: '2026-12-24T09:00:00' },
          { id: 2, toStatus: 'QC_PASSED', notes: 'Verified defect', createdAt: '2026-12-24T11:00:00' },
        ],
      },
    ])

    render(
      <MemoryRouter>
        <ReturnsPage />
      </MemoryRouter>
    )

    expect(await screen.findByText('RMA-2026-ABCD1234')).toBeInTheDocument()
    expect(screen.getByText(/LBL-RMA-2026-ABCD1234-REV/i)).toBeInTheDocument()
    expect(screen.getByText(/Verified defect/i)).toBeInTheDocument()
  })
})
