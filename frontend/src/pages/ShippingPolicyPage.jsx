import { Truck } from 'lucide-react'
import LegalPageLayout from '../components/LegalPageLayout'
import { LEGAL_PLACEHOLDERS } from '../lib/legalConfig'

export default function ShippingPolicyPage() {
  const sections = [
    {
      id: 'coverage',
      heading: '1. Delivery Coverage & PIN Estimator Notice',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          The PIN code checker displayed on product detail pages uses a <strong>local zone-based estimate</strong> for
          preview purposes. It does <em>not</em> currently query a live courier API, generate shipping labels, or provide
          real-time third-party shipment tracking.
        </p>
      ),
    },
    {
      id: 'timelines',
      heading: '2. Dispatch & Delivery Timelines',
      body: (
        <ul className="list-disc space-y-1.5 pl-5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          <li>
            Standard dispatch and delivery SLA: <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.shippingTimeline}</code>{' '}
            (configure verified courier SLAs prior to live production launch).
          </li>
          <li>Orders are confirmed only after payment verification (or accepted order state) is recorded by the backend.</li>
          <li>Stock is reserved atomically at checkout to prevent overselling across concurrent orders.</li>
        </ul>
      ),
    },
    {
      id: 'shipping-charges',
      heading: '3. Shipping Charges & Taxes',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Any applicable shipping threshold or delivery charge shown in the cart drawer and checkout summary reflects the
          configured store rules at the time of ordering. Applicable GST amounts are shown on downloadable GST invoices
          generated after verified payment; seller GSTIN and tax configuration must be verified via{' '}
          <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.gstin}</code> before live sales.
        </p>
      ),
    },
    {
      id: 'order-issues',
      heading: '4. Delivery Support & Cancellations',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Pre-shipment cancellations may be requested from <em>Account &amp; Orders</em> while an order remains in an
          eligible status. For shipping inquiries or address-correction requests, contact{' '}
          <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.supportEmail}</code> during{' '}
          <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.supportHours}</code>.
        </p>
      ),
    },
  ]

  return (
    <LegalPageLayout
      title="Shipping & Delivery Policy"
      subtitle="Transparent explanation of the current zone-based PIN estimator, dispatch placeholders, and pre-shipment order handling."
      icon={Truck}
      sections={sections}
    />
  )
}
