import { describe, it, expect, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import TermsPage from '../pages/TermsPage'
import PrivacyPage from '../pages/PrivacyPage'
import RefundPolicyPage from '../pages/RefundPolicyPage'
import ShippingPolicyPage from '../pages/ShippingPolicyPage'
import ContactPage from '../pages/ContactPage'
import Footer from '../components/Footer'

vi.mock('../context/StoreContext', () => ({
  useStore: () => ({ apiStatus: 'online' }),
}))

describe('Legal & Trust Pages (EXT-22)', () => {
  it.each([
    ['TermsPage', TermsPage, '/terms', 'Terms of Service'],
    ['PrivacyPage', PrivacyPage, '/privacy', 'Privacy Policy'],
    ['RefundPolicyPage', RefundPolicyPage, '/refund-policy', 'Refund & Cancellation Policy'],
    ['ShippingPolicyPage', ShippingPolicyPage, '/shipping-policy', 'Shipping & Delivery Policy'],
    ['ContactPage', ContactPage, '/contact', 'Contact & Support'],
  ])('renders %s with semantic heading, placeholder notice, and legal nav', (_name, Page, route, heading) => {
    render(
      <MemoryRouter initialEntries={[route]}>
        <Page />
      </MemoryRouter>
    )
    expect(screen.getByRole('heading', { level: 1, name: heading })).toBeInTheDocument()
    expect(screen.getByRole('note')).toHaveTextContent(/Pre-Launch Configuration Notice/i)
    expect(screen.getByRole('article')).toBeInTheDocument()
  })

  it('RefundPolicyPage explicitly notes post-delivery returns/exchanges are not yet implemented', () => {
    render(
      <MemoryRouter initialEntries={['/refund-policy']}>
        <RefundPolicyPage />
      </MemoryRouter>
    )
    expect(
      screen.getByRole('heading', { level: 2, name: /Post-Delivery Returns & Replacements \(Not Yet Implemented\)/i })
    ).toBeInTheDocument()
    expect(screen.getAllByText(/not yet implemented/i).length).toBeGreaterThanOrEqual(2)
  })

  it('Footer includes links to all 5 Legal & Support routes', () => {
    render(
      <MemoryRouter>
        <Footer />
      </MemoryRouter>
    )
    for (const [label, href] of [
      ['Terms of Service', '/terms'],
      ['Privacy Policy', '/privacy'],
      ['Refund & Cancellation', '/refund-policy'],
      ['Shipping Policy', '/shipping-policy'],
      ['Contact & Support', '/contact'],
    ]) {
      expect(screen.getByRole('link', { name: label })).toHaveAttribute('href', href)
    }
  })
})
