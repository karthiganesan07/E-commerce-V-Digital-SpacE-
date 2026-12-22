import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, fireEvent } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import ProductCard from '../components/ProductCard'

const addToCartMock = vi.fn()
const toggleWishlistMock = vi.fn()

vi.mock('../context/StoreContext', () => ({
  useStore: () => ({
    addToCart: addToCartMock,
    toggleWishlist: toggleWishlistMock,
    isWishlisted: () => false,
  }),
}))

describe('ProductCard stock guard and actions', () => {
  beforeEach(() => {
    addToCartMock.mockClear()
    toggleWishlistMock.mockClear()
  })

  it('disables Add button when product stock is 0', () => {
    render(
      <MemoryRouter>
        <ProductCard
          product={{
            id: 7,
            sku: 'DF-PRD-7',
            name: 'Sold Out Keyboard',
            description: 'Out of stock board',
            price: 129.99,
            availableQuantity: 0,
            lowStockThreshold: 5,
            categoryName: 'Keyboards',
            averageRating: 4.5,
            reviewCount: 4,
          }}
        />
      </MemoryRouter>
    )

    const btn = screen.getByRole('button', { name: /Unavailable/i })
    expect(btn).toBeDisabled()
  })

  it('adds available product to cart on click', () => {
    const product = {
      id: 1,
      sku: 'DF-PRD-1',
      brand: 'Keychron',
      name: 'Mechanical Keyboard 1',
      description: 'Tactile keyboard',
      price: 5899,
      availableQuantity: 8,
      lowStockThreshold: 10,
      categoryName: 'Keyboards & Mice',
      averageRating: 5,
      reviewCount: 2,
    }
    render(
      <MemoryRouter>
        <ProductCard product={product} />
      </MemoryRouter>
    )

    expect(screen.getByText('Keychron')).toBeInTheDocument()
    expect(screen.getByText(/₹5,899\.00/)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /^Add$/i }))
    expect(addToCartMock).toHaveBeenCalledWith(product, 1)

    fireEvent.click(screen.getByRole('button', { name: /wishlist/i }))
    expect(toggleWishlistMock).toHaveBeenCalledWith(1)
  })
})
