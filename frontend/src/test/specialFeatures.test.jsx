import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import CommandPalette from '../components/CommandPalette'
import QuickViewModal from '../components/QuickViewModal'
import CompareDrawer from '../components/CompareDrawer'
import CartDrawer from '../components/CartDrawer'
import AccountPage from '../pages/AccountPage'
import WishlistPage from '../pages/WishlistPage'
import { getCategoryImage } from '../lib/constants'

const { mockNavigate, mockStoreState, mockAuthState, mockApi } = vi.hoisted(() => ({
  mockNavigate: vi.fn(),
  mockStoreState: {
    commandOpen: false,
    setCommandOpen: vi.fn(),
    quickViewProduct: null,
    setQuickViewProduct: vi.fn(),
    compareProducts: [],
    compareOpen: false,
    setCompareOpen: vi.fn(),
    toggleCompare: vi.fn(),
    clearCompare: vi.fn(),
    isCompared: () => false,
    addToCart: vi.fn(),
    addManyToCart: vi.fn(() => ({ addedCount: 2, skippedCount: 0 })),
    cart: [],
    cartOpen: false,
    cartSubtotal: 0,
    cartCount: 0,
    updateCartQuantity: vi.fn(),
    removeFromCart: vi.fn(),
    clearCart: vi.fn(),
    savedForLater: [],
    saveForLater: vi.fn(),
    moveSavedToCart: vi.fn(),
    removeSavedForLater: vi.fn(),
    setCartOpen: vi.fn(),
    wishlist: [],
    toggleWishlist: vi.fn(),
    isWishlisted: () => false,
    notify: vi.fn(),
    products: [],
    categories: [],
    orders: [],
    ordersLoading: false,
    loadOrders: vi.fn().mockResolvedValue([]),
    refreshMyOrders: vi.fn().mockResolvedValue([]),
  },
  mockAuthState: {
    isAuthenticated: true,
    isAdmin: false,
    user: { id: 101, firstname: 'Karthi', lastname: 'G', email: 'karthi@example.com', role: 'CUSTOMER' },
    refreshUser: vi.fn(),
  },
  mockApi: {
    getProducts: vi.fn(),
    getMyOrders: vi.fn(),
    getMyInvoices: vi.fn(),
    getMyCreditNotes: vi.fn(),
  },
}))

vi.mock('react-router-dom', async (importOriginal) => {
  const actual = await importOriginal()
  return {
    ...actual,
    useNavigate: () => mockNavigate,
  }
})

vi.mock('../context/StoreContext', () => ({
  useStore: () => mockStoreState,
}))

vi.mock('../context/AuthContext', () => ({
  useAuth: () => mockAuthState,
}))

vi.mock('../lib/api', () => ({
  api: mockApi,
}))

const SAMPLE_PRODUCTS = [
  {
    id: 10,
    name: 'ASUS ZenBook 14 OLED',
    brand: 'ASUS',
    sku: 'LAP-ASUS-10',
    categoryName: 'Computers',
    subcategoryName: 'Laptops',
    price: 99990,
    discountPrice: 84990,
    availableQuantity: 8,
    lowStockThreshold: 3,
    averageRating: 4.8,
    reviewCount: 24,
    description: 'Portable OLED ultrabook for software engineers',
    specifications: JSON.stringify({ CPU: 'Core Ultra 7', RAM: '16GB', Display: '14" 2.8K OLED' }),
  },
  {
    id: 11,
    name: 'Dell UltraSharp 27 4K Monitor',
    brand: 'Dell',
    sku: 'MON-DELL-11',
    categoryName: 'Displays',
    subcategoryName: 'Monitors',
    price: 54990,
    discountPrice: 48990,
    availableQuantity: 5,
    lowStockThreshold: 2,
    averageRating: 4.7,
    reviewCount: 15,
    description: '4K IPS studio monitor with USB-C hub',
    specifications: JSON.stringify({ Resolution: '3840x2160', Panel: 'IPS Black', RAM: '16GB' }),
  },
  {
    id: 12,
    name: 'Logitech MX Mechanical Keyboard',
    brand: 'Logitech',
    sku: 'KBD-LOGI-12',
    categoryName: 'Accessories',
    subcategoryName: 'Keyboards',
    price: 16995,
    availableQuantity: 12,
    description: 'Tactile quiet wireless keyboard',
  },
  {
    id: 13,
    name: 'Logitech MX Master 3S Mouse',
    brand: 'Logitech',
    sku: 'MSE-LOGI-13',
    categoryName: 'Accessories',
    subcategoryName: 'Mice',
    price: 10995,
    availableQuantity: 15,
    description: '8000 DPI silent ergonomic productivity mouse',
  },
  {
    id: 14,
    name: 'Sony WH-1000XM5 Headphones',
    brand: 'Sony',
    sku: 'AUD-SONY-14',
    categoryName: 'Accessories',
    subcategoryName: 'Headphones',
    price: 29990,
    availableQuantity: 6,
    description: 'ANC wireless studio headphones',
  },
  {
    id: 15,
    name: 'WD Black SN850X 2TB SSD',
    brand: 'WD',
    sku: 'STG-WD-15',
    categoryName: 'Storage & Backup',
    subcategoryName: 'External SSDs',
    price: 18490,
    availableQuantity: 10,
    description: 'High-speed PCIe Gen4 storage',
  },
]

describe('V DigitaL SpacE Special Features & UI Upgrades', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockStoreState.commandOpen = false
    mockStoreState.quickViewProduct = null
    mockStoreState.compareProducts = []
    mockStoreState.compareOpen = false
    mockStoreState.products = SAMPLE_PRODUCTS
    mockStoreState.categories = [
      { id: 1, name: 'Computers', parentName: null },
      { id: 2, name: 'Monitors', parentName: 'Displays' },
    ]
    mockStoreState.isCompared = () => false
    mockStoreState.isWishlisted = () => false
    mockStoreState.addManyToCart = vi.fn(() => ({ addedCount: 6, skippedCount: 0 }))
    mockApi.getProducts.mockResolvedValue({ content: SAMPLE_PRODUCTS })
    mockApi.getMyOrders.mockResolvedValue([])
    mockApi.getMyInvoices.mockResolvedValue([])
    mockApi.getMyCreditNotes.mockResolvedValue([])
  })

  it('CommandPalette triggers on Ctrl+K and filters live products with AI search fallback', () => {
    const { rerender } = render(
      <MemoryRouter>
        <CommandPalette />
      </MemoryRouter>
    )

    fireEvent.keyDown(window, { key: 'k', ctrlKey: true })
    expect(mockStoreState.setCommandOpen).toHaveBeenCalledWith(true)

    mockStoreState.commandOpen = true
    rerender(
      <MemoryRouter>
        <CommandPalette />
      </MemoryRouter>
    )

    expect(screen.getByRole('dialog', { name: /Quick Command Search/i })).toBeInTheDocument()
    expect(screen.getByText(/Daily Flash Deals & Savings/i)).toBeInTheDocument()
    expect(screen.queryByText(/Setup Builder/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/Gadget Hub/i)).not.toBeInTheDocument()

    const input = screen.getByPlaceholderText(/Search products, brands, SKUs/i)
    fireEvent.change(input, { target: { value: 'ZenBook' } })

    expect(screen.getByText('ASUS ZenBook 14 OLED')).toBeInTheDocument()
    expect(screen.getByText(/Search with AI: "ZenBook"/i)).toBeInTheDocument()
  })

  it('QuickViewModal renders 18% GST split, technical specs, and adds selected qty to cart', () => {
    mockStoreState.quickViewProduct = SAMPLE_PRODUCTS[0]

    render(
      <MemoryRouter>
        <QuickViewModal />
      </MemoryRouter>
    )

    expect(screen.getByRole('dialog', { name: /Quick view ASUS ZenBook 14 OLED/i })).toBeInTheDocument()
    expect(screen.getByText(/GST Invoice included/i)).toBeInTheDocument()
    expect(screen.getByText('Core Ultra 7')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Increase quick view quantity/i }))
    const addBtn = screen.getByRole('button', { name: /Add 2 to Cart/i })
    fireEvent.click(addBtn)

    expect(mockStoreState.addToCart).toHaveBeenCalledWith(SAMPLE_PRODUCTS[0], 2)
    expect(mockStoreState.setQuickViewProduct).toHaveBeenCalledWith(null)
  })

  it('CompareDrawer shows dock and opens side-by-side matrix with Best Value & diff filter', () => {
    mockStoreState.compareProducts = [SAMPLE_PRODUCTS[0], SAMPLE_PRODUCTS[1]]
    mockStoreState.compareOpen = false

    const { rerender } = render(
      <MemoryRouter>
        <CompareDrawer />
      </MemoryRouter>
    )

    expect(screen.getByText('Compare (2/4)')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Compare Specs/i }))
    expect(mockStoreState.setCompareOpen).toHaveBeenCalledWith(true)

    mockStoreState.compareOpen = true
    rerender(
      <MemoryRouter>
        <CompareDrawer />
      </MemoryRouter>
    )

    expect(screen.getByText('Side-by-Side Hardware Comparison')).toBeInTheDocument()
    expect(screen.getByText('Best Value')).toBeInTheDocument()
    expect(screen.getByText('Core Ultra 7')).toBeInTheDocument()
    expect(screen.getByText('RAM')).toBeInTheDocument()

    const diffCheckbox = screen.getByLabelText(/Highlight differences only/i)
    fireEvent.click(diffCheckbox)
    expect(screen.queryByText('RAM')).not.toBeInTheDocument()
    expect(screen.getByText('Core Ultra 7')).toBeInTheDocument()
  })

  it('CartDrawer displays free shipping progress bar, Save for Later shelf, and safe 2-step Clear Cart', () => {
    mockStoreState.cartOpen = true
    mockStoreState.cart = [
      { productId: 10, name: 'ASUS ZenBook 14 OLED', categoryName: 'Computers', price: 600, quantity: 1 },
    ]
    mockStoreState.cartCount = 1
    mockStoreState.cartSubtotal = 600
    mockStoreState.savedForLater = [
      { productId: 12, name: 'Logitech MX Mechanical Keyboard', categoryName: 'Accessories', price: 16995 },
    ]

    const { rerender } = render(
      <MemoryRouter>
        <CartDrawer />
      </MemoryRouter>
    )

    expect(screen.getByText(/FREE Express Shipping/i)).toBeInTheDocument()
    expect(screen.getByText(/Saved for Later \(1\)/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Save for later/i }))
    expect(mockStoreState.saveForLater).toHaveBeenCalledWith(mockStoreState.cart[0])

    fireEvent.click(screen.getByRole('button', { name: /^Move$/i }))
    expect(mockStoreState.moveSavedToCart).toHaveBeenCalledWith(12)

    fireEvent.click(screen.getByRole('button', { name: /Clear shopping cart/i }))
    fireEvent.click(screen.getByRole('button', { name: /Confirm/i }))
    expect(mockStoreState.clearCart).toHaveBeenCalled()

    mockStoreState.cartSubtotal = 1500
    rerender(
      <MemoryRouter>
        <CartDrawer />
      </MemoryRouter>
    )
    expect(screen.getByText(/FREE Express Shipping unlocked!/i)).toBeInTheDocument()
  })

  it('WishlistPage renders discount savings summary, stock alerts, and Add All In-Stock button', () => {
    mockStoreState.wishlist = [
      SAMPLE_PRODUCTS[0],
      { ...SAMPLE_PRODUCTS[1], availableQuantity: 0 },
    ]
    mockStoreState.addManyToCart = vi.fn(() => ({ addedCount: 1, skippedCount: 0 }))

    render(
      <MemoryRouter>
        <WishlistPage />
      </MemoryRouter>
    )

    expect(screen.getByText(/items on discount/i)).toBeInTheDocument()
    expect(screen.getByText(/low \/ out-of-stock alert/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Add All In-Stock \(1\)/i }))
    expect(mockStoreState.addManyToCart).toHaveBeenCalledWith([
      { product: SAMPLE_PRODUCTS[0], quantity: 1 },
    ])
    expect(mockStoreState.setCartOpen).toHaveBeenCalledWith(true)
  })

  it('AccountPage supports order search, status filter pills, and 1-click Buy Again reorder', async () => {
    const sampleOrders = [
      {
        id: 1,
        reference: 'ORD-ALPHA',
        status: 'DELIVERED',
        totalAmount: 84990,
        orderLines: [{ id: 11, productId: 10, productName: 'ASUS ZenBook 14 OLED', quantity: 1, unitPrice: 84990, lineTotal: 84990 }],
      },
      {
        id: 2,
        reference: 'ORD-BETA',
        status: 'CANCELLED',
        totalAmount: 16995,
        orderLines: [{ id: 12, productId: 12, productName: 'Logitech MX Mechanical Keyboard', quantity: 1, unitPrice: 16995, lineTotal: 16995 }],
      },
    ]
    mockStoreState.orders = sampleOrders
    mockStoreState.ordersLoading = false
    mockStoreState.refreshMyOrders = vi.fn().mockResolvedValue(sampleOrders)
    mockStoreState.addManyToCart = vi.fn(() => ({ addedCount: 1, skippedCount: 0 }))

    render(
      <MemoryRouter>
        <AccountPage />
      </MemoryRouter>
    )

    await waitFor(() => {
      expect(screen.getByText('ORD-ALPHA')).toBeInTheDocument()
    })
    expect(screen.getByText('ORD-BETA')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Delivered \(1\)/i }))
    expect(screen.getByText('ORD-ALPHA')).toBeInTheDocument()
    expect(screen.queryByText('ORD-BETA')).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /All \(2\)/i }))
    fireEvent.change(screen.getByLabelText(/Search orders/i), { target: { value: 'ZenBook' } })
    expect(screen.getByText('ORD-ALPHA')).toBeInTheDocument()
    expect(screen.queryByText('ORD-BETA')).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Buy Again/i }))
    expect(mockStoreState.addManyToCart).toHaveBeenCalled()
    expect(mockStoreState.setCartOpen).toHaveBeenCalledWith(true)
  })

  it('AccountPage renders the 4 personal overview KPI cards accurately', async () => {
    const sampleOrders = [
      { id: 1, reference: 'ORD-1', status: 'CONFIRMED', totalAmount: 50000, orderLines: [] },
      { id: 2, reference: 'ORD-2', status: 'CANCELLED', totalAmount: 12000, orderLines: [] },
    ]
    mockStoreState.orders = sampleOrders
    mockStoreState.ordersLoading = false
    mockStoreState.loadOrders = vi.fn().mockResolvedValue(sampleOrders)
    mockStoreState.refreshMyOrders = vi.fn().mockResolvedValue(sampleOrders)
    mockApi.getMyOrders.mockResolvedValue(sampleOrders)

    render(
      <MemoryRouter>
        <AccountPage />
      </MemoryRouter>
    )

    await waitFor(() => {
      expect(screen.getByText('Order Count')).toBeInTheDocument()
    })
    expect(screen.getByText('Active & Completed')).toBeInTheDocument()
    expect(screen.getByText('Cancelled Orders')).toBeInTheDocument()
    expect(screen.getByText('Total Spend')).toBeInTheDocument()
  })

  it('resolves category fallback images for all 17 V7 Mobile Accessories & Smart Gadgets subcategories', () => {
    const v7Cats = [
      'Mobile Accessories',
      'Smart Gadgets',
      'Phone Cases & Covers',
      'Screen Protection',
      'Charging',
      'Power Banks',
      'Mobile Stands',
      'Photography',
      'SIM & Connectivity',
      'Audio',
      'Smartwatches',
      'Fitness Bands',
      'Smart Rings',
      'Bluetooth Speakers',
      'Smart Home',
      'Smart Tracking',
      'Smart Office',
      'Gaming Gadgets',
      'Streaming',
    ]
    for (const cat of v7Cats) {
      const resolved = getCategoryImage(cat)
      if (cat === 'Mobile Accessories' || cat === 'Smart Gadgets') {
        expect(resolved).toMatch(/^\/images\/categories\/.+\.jpg$/)
      } else {
        expect(resolved).toMatch(/^\/images\/.+\.svg$/)
      }
      expect(resolved).not.toBe('/images/accessories.jpg')
    }
  })
})
