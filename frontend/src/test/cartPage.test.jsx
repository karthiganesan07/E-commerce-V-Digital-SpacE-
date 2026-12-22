import { describe, it, expect, vi } from 'vitest'
import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import CartPage from '../pages/CartPage'

const clearCartMock = vi.fn()
const refreshProductsMock = vi.fn()
const refreshMyOrdersMock = vi.fn()
const refreshNotificationsMock = vi.fn()

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    user: { id: 'c-1', firstname: 'Ada', lastname: 'Lovelace', role: 'CUSTOMER', address: {} },
    isAuthenticated: true,
  }),
}))

vi.mock('../context/StoreContext', () => ({
  useStore: () => ({
    cart: [{ productId: 1, name: 'Mechanical Keyboard 1', price: 99.99, quantity: 1, categoryName: 'Keyboards' }],
    cartSubtotal: 99.99,
    products: [{ id: 1, name: 'Mechanical Keyboard 1', price: 99.99, availableQuantity: 8, categoryName: 'Keyboards' }],
    updateCartQuantity: vi.fn(),
    removeFromCart: vi.fn(),
    clearCart: clearCartMock,
    refreshProducts: refreshProductsMock,
    refreshMyOrders: refreshMyOrdersMock,
    refreshNotifications: refreshNotificationsMock,
    notify: vi.fn(),
  }),
}))

vi.mock('../lib/api', async (importOriginal) => {
  const actual = await importOriginal()
  return {
    ...actual,
    api: {
      ...actual.api,
      validateCoupon: vi.fn().mockResolvedValue({
        valid: true,
        code: 'WELCOME10',
        discountAmount: 10.0,
        finalTotal: 89.99,
        message: '10% applied',
      }),
      createOrder: vi.fn().mockRejectedValue(
        new actual.ApiError('Simulated payment gateway decline triggered for testing. Reserved stock has been restored.', {
          status: 402,
          correlationId: 'corr-fail-402',
        })
      ),
    },
  }
})

describe('CartPage coupon validation & real error handling (no fake success)', () => {
  it('applies coupon and surfaces payment failure with correlationId without clearing cart', async () => {
    render(
      <MemoryRouter>
        <CartPage />
      </MemoryRouter>
    )

    fireEvent.change(screen.getByPlaceholderText(/WELCOME10/i), { target: { value: 'WELCOME10' } })
    fireEvent.click(screen.getByRole('button', { name: /Apply/i }))

    await waitFor(() => {
      expect(screen.getByText(/WELCOME10: -₹10\.00/i)).toBeInTheDocument()
    })

    fireEvent.click(screen.getByLabelText(/Credit Card/i))
    fireEvent.click(screen.getByLabelText(/Simulate payment decline/i))
    fireEvent.click(screen.getByRole('button', { name: /Place Order/i }))

    await waitFor(() => {
      expect(screen.getByText(/Checkout Error \(402\)/i)).toBeInTheDocument()
    })
    expect(screen.getByText(/corr-fail-402/i)).toBeInTheDocument()
    expect(clearCartMock).not.toHaveBeenCalled()
    expect(refreshProductsMock).toHaveBeenCalled()
  })
})
