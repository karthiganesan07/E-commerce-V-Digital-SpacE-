import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import HomePage from '../pages/HomePage'
import ProductCard from '../components/ProductCard'
import ProductDetailPage from '../pages/ProductDetailPage'

const { mockNavigate, mockStoreState, mockAuthState, mockApi } = vi.hoisted(() => ({
  mockNavigate: vi.fn(),
  mockStoreState: {
    products: [],
    categories: [],
    productsLoading: false,
    productsError: null,
    refreshProducts: vi.fn(),
    refreshCategories: vi.fn(),
    addToCart: vi.fn(),
    addManyToCart: vi.fn(() => ({ addedCount: 5, skippedCount: 0 })),
    setCartOpen: vi.fn(),
    openQuickView: vi.fn(),
    toggleCompare: vi.fn(),
    isCompared: () => false,
    toggleWishlist: vi.fn(),
    isWishlisted: () => false,
    toggleRestockWatch: vi.fn(),
    isWatchingRestock: () => false,
    recordProductView: vi.fn(),
    recentProducts: [],
    notify: vi.fn(),
  },
  mockAuthState: {
    isAuthenticated: false,
    isAdmin: false,
    user: null,
  },
  mockApi: {
    aiRecommendations: vi.fn().mockResolvedValue({ products: [], strategy: '' }),
    getProductById: vi.fn(),
    getProductReviews: vi.fn().mockResolvedValue([]),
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

const STOCK_CATALOG = [
  {
    id: 201,
    sku: 'VDS-CAS-01',
    name: 'Cobalt MagSafe Silicone Case for iPhone 16',
    brand: 'Spigen',
    categoryName: 'Mobile Accessories',
    subcategoryName: 'Phone Cases & Covers',
    price: 1499,
    discountPrice: 1199,
    availableQuantity: 32,
    lowStockThreshold: 6,
    featured: true,
    salesCount: 90,
    description: 'Soft-touch silicone case with magnetic lock',
    specifications: JSON.stringify({ 'Device Model': 'iPhone 16', Material: 'Silicone' }),
  },
  {
    id: 202,
    sku: 'VDS-SCR-01',
    name: 'EZ-Align 9H Tempered Glass for iPhone 16',
    brand: 'Spigen',
    categoryName: 'Mobile Accessories',
    subcategoryName: 'Screen Protection',
    price: 1299,
    discountPrice: 999,
    availableQuantity: 45,
    lowStockThreshold: 6,
    description: '9H hardness tempered glass guard',
    specifications: JSON.stringify({ Hardness: '9H Glass', 'Device Model': 'iPhone 16' }),
  },
  {
    id: 203,
    sku: 'VDS-CHG-01',
    name: 'Noise 100W GaN Fast Wall Charger',
    brand: 'Noise',
    categoryName: 'Mobile Accessories',
    subcategoryName: 'Charging',
    price: 3999,
    discountPrice: 2499,
    availableQuantity: 28,
    lowStockThreshold: 6,
    description: '100W USB-C PD GaN charger for laptop and phone',
    specifications: JSON.stringify({ 'Power Output': '100W', 'Connector Type': 'USB-C PD' }),
  },
  {
    id: 204,
    sku: 'VDS-PWB-01',
    name: 'Pocket MagSafe 10,000mAh Wireless Power Bank',
    brand: 'Portronics',
    categoryName: 'Mobile Accessories',
    subcategoryName: 'Power Banks',
    price: 2999,
    discountPrice: 1799,
    availableQuantity: 40,
    lowStockThreshold: 6,
    description: 'Slim magnetic 10000mAh power bank',
    specifications: JSON.stringify({ Capacity: '10,000mAh', 'Max Wattage': '22.5W' }),
  },
  {
    id: 205,
    sku: 'VDS-AUD-01',
    name: 'boAt Airdopes ANC Wireless Earbuds',
    brand: 'boAt',
    categoryName: 'Mobile Accessories',
    subcategoryName: 'Audio',
    price: 3499,
    discountPrice: 1499,
    availableQuantity: 3,
    lowStockThreshold: 6,
    description: 'Low-latency Bluetooth 5.3 TWS earbuds',
    specifications: JSON.stringify({ 'Bluetooth Version': 'Bluetooth 5.3' }),
  },
  {
    id: 206,
    sku: 'VDS-WTCH-01',
    name: 'ColorFit AMOLED Calling Smartwatch',
    brand: 'Noise',
    categoryName: 'Smart Gadgets',
    subcategoryName: 'Smartwatches',
    price: 4999,
    discountPrice: 2999,
    availableQuantity: 22,
    lowStockThreshold: 6,
    description: 'AMOLED calling watch with SpO2 tracking',
    specifications: JSON.stringify({ 'Display Type': 'AMOLED', 'Bluetooth Version': 'Bluetooth 5.3' }),
  },
  {
    id: 207,
    sku: 'VDS-SHM-01',
    name: 'Qubo 16A Wi-Fi Smart Plug',
    brand: 'Qubo',
    categoryName: 'Smart Gadgets',
    subcategoryName: 'Smart Home',
    price: 1990,
    discountPrice: 949,
    availableQuantity: 24,
    lowStockThreshold: 6,
    description: 'Heavy appliance smart plug with energy metering',
  },
  {
    id: 208,
    sku: 'VDS-TRK-01',
    name: 'Noise Tag 1 Smart Key Tracker',
    brand: 'Noise',
    categoryName: 'Smart Gadgets',
    subcategoryName: 'Smart Tracking',
    price: 2999,
    discountPrice: 999,
    availableQuantity: 30,
    lowStockThreshold: 6,
    description: 'BLE key and luggage finder tag',
  },
]

describe('Stock-Driven Special Features (V7 Inventory)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockStoreState.products = STOCK_CATALOG
    mockStoreState.categories = [
      { id: 1, name: 'Mobile Accessories', parentId: null, productCount: 5 },
      { id: 2, name: 'Smart Gadgets', parentId: null, productCount: 3 },
    ]
    mockStoreState.addManyToCart = vi.fn(() => ({ addedCount: 6, skippedCount: 0 }))
    mockStoreState.isWatchingRestock = () => false
    mockApi.getProductById.mockResolvedValue(STOCK_CATALOG[0])
    mockApi.getProductReviews.mockResolvedValue([])
    mockApi.aiRecommendations.mockResolvedValue({ products: [], strategy: '' })
  })

  it('HomePage renders Daily Flash Deals countdown, Live Stock Pulse, Budget Zones, and Fresh Arrivals without removed builders', async () => {
    render(
      <MemoryRouter>
        <HomePage />
      </MemoryRouter>
    )

    await waitFor(() => {
      expect(mockApi.aiRecommendations).toHaveBeenCalled()
    })
    expect(screen.getByText('Daily Flash Deals')).toBeInTheDocument()
    expect(screen.getByLabelText(/Flash deal countdown timer/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Shop All Deals/i })).toBeInTheDocument()
    expect(screen.getByText('Active SKUs')).toBeInTheDocument()
    expect(screen.getByText('Units Ready to Ship')).toBeInTheDocument()
    expect(screen.getByText('Verified Brands')).toBeInTheDocument()
    expect(screen.getByText('Low-Stock Alerts')).toBeInTheDocument()
    expect(screen.getByText('Shop by Budget Zone')).toBeInTheDocument()
    expect(screen.getByText('Explore Top Stocked Brands')).toBeInTheDocument()
    expect(screen.getByText(/Fresh Arrivals/i)).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Gadget Hub/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Setup Builder/i })).not.toBeInTheDocument()
  })

  it('ProductCard renders glanceable parsed spec chips from live inventory metadata', () => {
    render(
      <MemoryRouter>
        <ProductCard product={STOCK_CATALOG[3]} />
      </MemoryRouter>
    )

    expect(screen.getByText('10,000mAh')).toBeInTheDocument()
    expect(screen.getByText('22.5W')).toBeInTheDocument()
  })

  it('ProductDetailPage renders Buy Now, PIN delivery estimator, Live Stock Meter, Bulk Quote tiers, Stock Alert toggle, and Pairings', async () => {
    mockStoreState.addToCart.mockReturnValue(true)

    render(
      <MemoryRouter initialEntries={['/products/201']}>
        <Routes>
          <Route path="/products/:id" element={<ProductDetailPage />} />
        </Routes>
      </MemoryRouter>
    )

    await waitFor(() => {
      expect(screen.getByText('Live Stock Meter')).toBeInTheDocument()
    })
    expect(screen.getByText(/32 units ready to ship/i)).toBeInTheDocument()

    // PIN-Code Delivery Estimator validation and valid lookup
    const pinInput = screen.getByLabelText(/Enter delivery PIN code/i)
    fireEvent.change(pinInput, { target: { value: '123' } })
    fireEvent.click(screen.getByRole('button', { name: /^Check$/i }))
    expect(screen.getByText(/valid 6-digit Indian PIN code/i)).toBeInTheDocument()

    fireEvent.change(pinInput, { target: { value: '600001' } })
    fireEvent.click(screen.getByRole('button', { name: /^Check$/i }))
    expect(screen.getByText(/PIN 600001: 2–3 business days/i)).toBeInTheDocument()

    // Select 5x Bulk Quote tier and verify GST preview updates to 5 units
    fireEvent.click(screen.getByRole('button', { name: '5x' }))
    expect(screen.getByText(/GST Tax Invoice Breakdown \(5 units\)/i)).toBeInTheDocument()

    // Buy Now adds quantity and navigates straight to /cart
    fireEvent.click(screen.getByRole('button', { name: /Buy Now/i }))
    expect(mockStoreState.addToCart).toHaveBeenCalledWith(STOCK_CATALOG[0], 5)
    expect(mockNavigate).toHaveBeenCalledWith('/cart')

    // Toggle Stock Alert
    fireEvent.click(screen.getByRole('button', { name: /Watch stock alert/i }))
    expect(mockStoreState.toggleRestockWatch).toHaveBeenCalledWith(STOCK_CATALOG[0])

    // Complementary live-stock pairings rendered without Gadget Hub link
    expect(screen.getByText('Pair It With Live-Stock Essentials')).toBeInTheDocument()
    expect(screen.getByText('EZ-Align 9H Tempered Glass for iPhone 16')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Browse Accessories/i })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Gadget Hub/i })).not.toBeInTheDocument()
  })
})
