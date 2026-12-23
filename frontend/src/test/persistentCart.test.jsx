import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { StoreProvider, useStore } from '../context/StoreContext'
import CartDrawer from '../components/CartDrawer'

const { mockAuthState, mockApi } = vi.hoisted(() => ({
  mockAuthState: {
    isAuthenticated: false,
    authLoading: false,
    user: null,
  },
  mockApi: {
    getProducts: vi.fn(),
    getCategories: vi.fn(),
    getWishlist: vi.fn(),
    getNotifications: vi.fn(),
    getUnreadCount: vi.fn(),
    getMyOrders: vi.fn(),
    getCart: vi.fn(),
    addCartItem: vi.fn(),
    updateCartItem: vi.fn(),
    removeCartItem: vi.fn(),
    clearCart: vi.fn(),
    saveCartItemForLater: vi.fn(),
    moveSavedCartItemToCart: vi.fn(),
    mergeGuestCart: vi.fn(),
  },
}))

vi.mock('../context/AuthContext', () => ({
  useAuth: () => mockAuthState,
}))

vi.mock('../lib/api', () => ({
  api: mockApi,
}))

const PRODUCT_1 = {
  id: 1,
  name: 'Mechanical Keyboard 1',
  price: 1000,
  effectivePrice: 800,
  discountPrice: 800,
  categoryName: 'Accessories',
  availableQuantity: 5,
  active: true,
}

function Harness() {
  const s = useStore()
  return (
    <div>
      <div data-testid="cart-count">{s.cartCount}</div>
      <div data-testid="cart-subtotal">{s.cartSubtotal}</div>
      <div data-testid="saved-count">{s.savedForLater.length}</div>
      <div data-testid="cart-error">{s.cartError || ''}</div>
      <div data-testid="notice-count">{s.cartNotices.length}</div>
      <button onClick={() => s.addToCart(PRODUCT_1, 1)}>add-p1</button>
      <button onClick={() => s.updateCartQuantity(1, 2)}>qty-2</button>
      <button onClick={() => s.saveForLater(1)}>save-1</button>
      <button onClick={() => s.moveSavedToCart(1)}>move-1</button>
      <button onClick={() => s.removeFromCart(1)}>rm-1</button>
      <button onClick={() => s.clearCart()}>clear-all</button>
      <button onClick={() => s.setCartOpen(true)}>open-drawer</button>
      <CartDrawer />
    </div>
  )
}

function serverResp(items = [], savedItems = [], notices = []) {
  const subtotal = items.reduce((sum, i) => sum + i.effectivePrice * i.quantity, 0)
  return {
    cartId: 42,
    customerId: 'cust-99',
    status: 'ACTIVE',
    version: 1,
    items,
    savedItems,
    notices,
    itemCount: items.reduce((sum, i) => sum + i.quantity, 0),
    subtotal,
    totalSavings: 0,
    estimatedGst: Number((subtotal - subtotal / 1.18).toFixed(2)),
    freeShippingThreshold: 999,
    freeShippingRemaining: Math.max(0, 999 - subtotal),
    freeShippingUnlocked: subtotal >= 999,
  }
}

describe('Item 6 Persistent DB-Backed Cart (StoreContext & CartDrawer)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    mockAuthState.isAuthenticated = false
    mockAuthState.authLoading = false
    mockAuthState.user = null
    mockApi.getProducts.mockResolvedValue({ content: [PRODUCT_1] })
    mockApi.getCategories.mockResolvedValue([])
    mockApi.getWishlist.mockResolvedValue([])
    mockApi.getNotifications.mockResolvedValue([])
    mockApi.getUnreadCount.mockResolvedValue({ unreadCount: 0 })
    mockApi.getMyOrders.mockResolvedValue([])
  })

  it('guest cart stays in localStorage without hitting authenticated cart API', async () => {
    render(
      <MemoryRouter>
        <StoreProvider>
          <Harness />
        </StoreProvider>
      </MemoryRouter>
    )

    fireEvent.click(screen.getByText('add-p1'))
    await waitFor(() => {
      expect(screen.getByTestId('cart-count')).toHaveTextContent('1')
    })
    expect(mockApi.getCart).not.toHaveBeenCalled()
    expect(mockApi.addCartItem).not.toHaveBeenCalled()
    expect(JSON.parse(localStorage.getItem('deskforge_cart_v1'))).toHaveLength(1)
  })

  it('merges guest cart on login, surfaces notices, clears guest storage, and isolates on logout', async () => {
    localStorage.setItem(
      'deskforge_cart_v1',
      JSON.stringify([{ productId: 1, name: 'Mechanical Keyboard 1', price: 900, quantity: 2 }])
    )
    mockAuthState.isAuthenticated = true
    mockAuthState.user = { id: 'cust-99', firstname: 'Asha' }
    mockApi.mergeGuestCart.mockResolvedValue(
      serverResp(
        [{ ...PRODUCT_1, productId: 1, quantity: 1, lineTotal: 800, inStock: true, stockAdjusted: true, priceChanged: true }],
        [],
        [{ code: 'PRICE_CHANGED', productId: 1, productName: 'Mechanical Keyboard 1', message: 'Price updated from Rs.900 to Rs.800.' }]
      )
    )

    const { rerender } = render(
      <MemoryRouter>
        <StoreProvider>
          <Harness />
        </StoreProvider>
      </MemoryRouter>
    )

    await waitFor(() => {
      expect(mockApi.mergeGuestCart).toHaveBeenCalledWith({
        items: [{ productId: 1, quantity: 2, expectedUnitPrice: 900 }],
        savedItems: [],
      })
    })
    await waitFor(() => {
      expect(screen.getByTestId('cart-count')).toHaveTextContent('1')
      expect(screen.getByTestId('cart-subtotal')).toHaveTextContent('800')
      expect(screen.getByTestId('notice-count')).toHaveTextContent('1')
    })
    expect(localStorage.getItem('deskforge_cart_v1')).toBeNull()

    // Logout must immediately clear previous user's cart
    mockAuthState.isAuthenticated = false
    mockAuthState.user = null
    rerender(
      <MemoryRouter>
        <StoreProvider>
          <Harness />
        </StoreProvider>
      </MemoryRouter>
    )
    await waitFor(() => {
      expect(screen.getByTestId('cart-count')).toHaveTextContent('0')
    })
    expect(localStorage.getItem('deskforge_cart_v1')).toBe('[]')
  })

  it('performs authenticated add, update, save-for-later, move-to-cart, remove, clear, and error retry', async () => {
    mockAuthState.isAuthenticated = true
    mockAuthState.user = { id: 'cust-99', firstname: 'Asha' }
    const item = { ...PRODUCT_1, productId: 1, quantity: 1, lineTotal: 800, inStock: true }
    mockApi.getCart.mockResolvedValueOnce(serverResp([], []))
    mockApi.addCartItem.mockResolvedValue(serverResp([item]))
    mockApi.updateCartItem.mockResolvedValue(serverResp([{ ...item, quantity: 2, lineTotal: 1600 }]))
    mockApi.saveCartItemForLater.mockResolvedValue(serverResp([], [{ ...item, savedForLater: true }]))
    mockApi.moveSavedCartItemToCart.mockResolvedValue(serverResp([item], []))
    mockApi.removeCartItem.mockResolvedValue(serverResp([], []))
    mockApi.clearCart.mockResolvedValue(serverResp([], []))

    render(
      <MemoryRouter>
        <StoreProvider>
          <Harness />
        </StoreProvider>
      </MemoryRouter>
    )

    await waitFor(() => expect(mockApi.getCart).toHaveBeenCalledTimes(1))

    fireEvent.click(screen.getByText('add-p1'))
    await waitFor(() => expect(screen.getByTestId('cart-count')).toHaveTextContent('1'))

    fireEvent.click(screen.getByText('qty-2'))
    await waitFor(() => expect(screen.getByTestId('cart-subtotal')).toHaveTextContent('1600'))

    fireEvent.click(screen.getByText('save-1'))
    await waitFor(() => expect(screen.getByTestId('saved-count')).toHaveTextContent('1'))

    fireEvent.click(screen.getByText('move-1'))
    await waitFor(() => expect(screen.getByTestId('saved-count')).toHaveTextContent('0'))

    fireEvent.click(screen.getByText('rm-1'))
    await waitFor(() => expect(screen.getByTestId('cart-count')).toHaveTextContent('0'))

    fireEvent.click(screen.getByText('clear-all'))
    await waitFor(() => expect(mockApi.clearCart).toHaveBeenCalledWith(false))
  })

  it('surfaces backend cart error inside CartDrawer with working Retry button', async () => {
    mockAuthState.isAuthenticated = true
    mockAuthState.user = { id: 'cust-99', firstname: 'Asha' }
    mockApi.getCart
      .mockRejectedValueOnce(new Error('Cart database unavailable'))
      .mockResolvedValueOnce(serverResp([{ ...PRODUCT_1, productId: 1, quantity: 1, lineTotal: 800, inStock: true }]))

    render(
      <MemoryRouter>
        <StoreProvider>
          <Harness />
        </StoreProvider>
      </MemoryRouter>
    )

    fireEvent.click(screen.getByText('open-drawer'))
    await waitFor(() => expect(screen.getByTestId('cart-error')).toHaveTextContent('Cart database unavailable'))
    expect(screen.getByRole('complementary')).toHaveTextContent('Cart database unavailable')
    fireEvent.click(screen.getByRole('button', { name: /Retry/i }))
    await waitFor(() => expect(screen.getByTestId('cart-count')).toHaveTextContent('1'))
  })
})
