import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import {
  getCategoryImage,
  getDiscountPercent,
  getEffectivePrice,
  parseSpecifications,
} from '../lib/constants'
import {
  clearFailedImageLogs,
  getFailedImageLogs,
  handleProductImageError,
  summarizeImageQa,
} from '../lib/imageMonitor'
import ProductCard from '../components/ProductCard'
import ProductsPage from '../pages/ProductsPage'
import ProductDetailPage from '../pages/ProductDetailPage'
import * as StoreContext from '../context/StoreContext'
import * as AuthContext from '../context/AuthContext'
import { api } from '../lib/api'

const sampleCategories = [
  { id: 1051, name: 'Computers', description: 'Laptops & PCs', parentId: null, parentName: null, productCount: 31 },
  { id: 1101, name: 'Computer Components', description: 'Hardware components', parentId: null, parentName: null, productCount: 53 },
  { id: 551, name: 'Laptops', description: 'Notebooks', parentId: 1051, parentName: 'Computers', productCount: 18 },
  { id: 1103, name: 'Graphics Cards (GPU)', description: 'GPUs', parentId: 1101, parentName: 'Computer Components', productCount: 5 },
]

const sampleGpu = {
  id: 201,
  sku: 'DF-GPU-01',
  name: 'RTX 4070 SUPER 12GB',
  brand: 'NVIDIA',
  description: 'Founder Edition dual-fan graphics card.',
  availableQuantity: 8,
  price: 62990,
  discountPrice: 56691,
  effectivePrice: 56691,
  categoryId: 1101,
  categoryName: 'Computer Components',
  subcategoryId: 1103,
  subcategoryName: 'Graphics Cards (GPU)',
  imageUrl: '/images/gpus.svg',
  lowStockThreshold: 4,
  active: true,
  featured: true,
  salesCount: 44,
  specifications: '{"VRAM":"12GB GDDR6X","Boost Clock":"2475 MHz","TGP":"220W"}',
  averageRating: 4.8,
  reviewCount: 12,
}

describe('Enterprise V5 Catalog helpers & UI', () => {
  beforeEach(() => {
    vi.spyOn(StoreContext, 'useStore').mockReturnValue({
      products: [sampleGpu],
      categories: sampleCategories,
      productsLoading: false,
      productsError: '',
      refreshProducts: vi.fn(),
      addToCart: vi.fn(),
      toggleWishlist: vi.fn(),
      isWishlisted: () => false,
    })
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      isAuthenticated: false,
      user: null,
    })
  })

  it('computes effective price, discount percentage, specifications, and subcategory images accurately', () => {
    expect(getEffectivePrice({ price: 50000, discountPrice: 40000 })).toBe(40000)
    expect(getDiscountPercent({ price: 50000, discountPrice: 40000 })).toBe(20)
    expect(getEffectivePrice({ price: 50000, discountPrice: 55000 })).toBe(50000)
    expect(parseSpecifications('{"VRAM":"12GB GDDR6X","Empty":""}')).toEqual([['VRAM', '12GB GDDR6X']])
    expect(getCategoryImage('Graphics Cards (GPU)')).toBe('/images/gpus.svg')
    expect(getCategoryImage('UnknownSub', 'Computers')).toBe('/images/categories/computers.jpg')
  })

  it('renders discount badge, strikethrough list price, featured badge, and subcategory chip on ProductCard', () => {
    render(
      <MemoryRouter>
        <ProductCard product={sampleGpu} />
      </MemoryRouter>
    )

    expect(screen.getByText('-10% OFF')).toBeInTheDocument()
    expect(screen.getByText('Featured')).toBeInTheDocument()
    expect(screen.getByText('Graphics Cards (GPU)')).toBeInTheDocument()
    expect(screen.getByText('NVIDIA')).toBeInTheDocument()
    expect(screen.getByText(/Save 10%/)).toBeInTheDocument()
    expect(screen.getByText(/56,691/)).toBeInTheDocument()
  })

  it('supports hierarchical category and subcategory pill filtering and popularity sort in ProductsPage', async () => {
    const user = userEvent.setup()
    const getProductsSpy = vi.spyOn(api, 'getProducts').mockResolvedValue({
      content: [sampleGpu],
      number: 0,
      size: 12,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })

    render(
      <MemoryRouter initialEntries={['/products']}>
        <ProductsPage />
      </MemoryRouter>
    )

    await waitFor(() => expect(getProductsSpy).toHaveBeenCalled())

    await user.click(screen.getByRole('button', { name: /Computer Components \(53\)/i }))
    await waitFor(() =>
      expect(getProductsSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ category: 'Computer Components', page: 0, size: 12 })
      )
    )

    const subBtn = await screen.findByRole('button', { name: /Graphics Cards \(GPU\) \(5\)/i })
    await user.click(subBtn)
    await waitFor(() =>
      expect(getProductsSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({
          category: 'Computer Components',
          subcategory: 'Graphics Cards (GPU)',
        })
      )
    )

    await user.selectOptions(screen.getByLabelText('Sort products'), 'popular')
    await waitFor(() =>
      expect(getProductsSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ sort: 'popular' })
      )
    )
  })

  it('renders structured Technical Specifications and discounted price on ProductDetailPage', async () => {
    vi.spyOn(api, 'getProductById').mockResolvedValue(sampleGpu)
    vi.spyOn(api, 'getProductReviews').mockResolvedValue([])
    vi.spyOn(api, 'aiRecommendations').mockResolvedValue({ products: [] })
    vi.spyOn(api, 'getProductBulkPricing').mockResolvedValue([])

    render(
      <MemoryRouter initialEntries={['/products/201']}>
        <Routes>
          <Route path="/products/:id" element={<ProductDetailPage />} />
        </Routes>
      </MemoryRouter>
    )

    expect(await screen.findByText('Technical Specifications')).toBeInTheDocument()
    expect(screen.getByText('VRAM')).toBeInTheDocument()
    expect(screen.getByText('12GB GDDR6X')).toBeInTheDocument()
    expect(screen.getByText(/Save 10%/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Graphics Cards (GPU)' })).toBeInTheDocument()
  })

  it('logs genuinely failing image URLs once, applies category fallback, and summarizes QA issues', () => {
    clearFailedImageLogs()
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => {})
    const img = document.createElement('img')
    img.src = '/images/products/df-gpu-01.jpg'
    handleProductImageError(
      { currentTarget: img },
      sampleGpu,
      (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName)
    )
    expect(img.dataset.fallbackApplied).toBe('1')
    expect(img.getAttribute('src')).toBe('/images/gpus.svg')
    expect(warnSpy).toHaveBeenCalled()

    const logs = getFailedImageLogs()
    expect(logs).toHaveLength(1)
    expect(logs[0].sku).toBe('DF-GPU-01')

    const qa = summarizeImageQa(
      [
        { ...sampleGpu, imageUrl: '/images/products/df-gpu-01.jpg' },
        { id: 202, sku: 'DF-GPU-02', active: true, imageUrl: '' },
        { id: 203, sku: 'DF-GPU-03', active: true, imageUrl: '/images/gpus.svg' },
        { id: 204, sku: 'DF-GPU-04', active: true, imageUrl: '/images/gpus.svg' },
      ],
      logs
    )
    expect(qa.totalActive).toBe(4)
    expect(qa.missing).toHaveLength(1)
    expect(qa.placeholders).toHaveLength(2)
    expect(qa.duplicates).toHaveLength(2)
    expect(qa.issueIds.has(201)).toBe(true)
    expect(qa.issueIds.has(202)).toBe(true)
  })
})
