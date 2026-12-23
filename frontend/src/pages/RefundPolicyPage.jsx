import { RotateCcw } from 'lucide-react'
import LegalPageLayout from '../components/LegalPageLayout'
import { LEGAL_PLACEHOLDERS } from '../lib/legalConfig'

export default function RefundPolicyPage() {
  const sections = [
    {
      id: 'cancellation',
      heading: '1. Order Cancellation (Pre-Shipment)',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Eligible orders in <strong>PENDING</strong>, <strong>CONFIRMED</strong>, or <strong>PROCESSING</strong> status can be
          cancelled directly from <em>Account &amp; Orders</em>. Cancelling restores reserved inventory idempotently once and,
          for confirmed Razorpay Test Mode payments, initiates a verified refund request.
        </p>
      ),
    },
    {
      id: 'refund-processing',
      heading: '2. Refund Processing & Credit Notes',
      body: (
        <ul className="list-disc space-y-1.5 pl-5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          <li>Refund states tracked in your order history: <strong>Refund Pending</strong>, <strong>Refund Processing</strong>, <strong>Refunded</strong>, and <strong>Refund Failed</strong>.</li>
          <li>An order is marked <strong>Refunded</strong> only after confirmed payment-gateway verification — never from a frontend callback alone.</li>
          <li>Official GST Credit Notes are generated only for confirmed refunds with a verified refund reference ID; failed attempts do not receive credit notes.</li>
          <li>Bank/gateway settlement window: <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.refundTimeline}</code> (configure verified policy prior to live launch).</li>
        </ul>
      ),
    },
    {
      id: 'returns-exchanges',
      heading: '3. Post-Delivery Returns & Replacements (Not Yet Implemented)',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          <strong>Current system capability notice:</strong> Automated post-delivery <strong>Return</strong>,{' '}
          <strong>Replacement</strong>, and <strong>Exchange</strong> (RMA) self-service workflows are <em>not yet implemented</em>{' '}
          in this build. Only pre-shipment order cancellation and payment-gateway refunds are currently active. Eligibility windows,
          unboxing proof rules, and warranty replacement terms must be configured with{' '}
          <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.supportEmail}</code> before launching live retail operations.
        </p>
      ),
    },
    {
      id: 'failed-attempts',
      heading: '4. Failed Payment Attempts',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Failed or declined payment attempts do not trigger automatic refunds and do not downgrade a separately confirmed successful payment.
          All individual attempts remain visible in Order Details for audit clarity.
        </p>
      ),
    },
  ]

  return (
    <LegalPageLayout
      title="Refund & Cancellation Policy"
      subtitle="Clear distinction between pre-shipment cancellation, refund verification, credit notes, and unimplemented post-delivery return workflows."
      icon={RotateCcw}
      sections={sections}
    />
  )
}
