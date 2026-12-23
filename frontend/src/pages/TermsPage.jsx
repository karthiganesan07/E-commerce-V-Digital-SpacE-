import { FileText } from 'lucide-react'
import LegalPageLayout from '../components/LegalPageLayout'
import { LEGAL_PLACEHOLDERS } from '../lib/legalConfig'

export default function TermsPage() {
  const sections = [
    {
      id: 'operator',
      heading: '1. Store Operator & Scope',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          These Terms of Service govern access to and purchases made through <strong>{LEGAL_PLACEHOLDERS.brandName}</strong>,
          operated by <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.legalEntityName}</code>{' '}
          (registered address: <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.registeredAddress}</code>,
          GSTIN: <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.gstin}</code>). Before live production use,
          these placeholders must be replaced with verified legal entity details.
        </p>
      ),
    },
    {
      id: 'accounts',
      heading: '2. Accounts & Security',
      body: (
        <ul className="list-disc space-y-1.5 pl-5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          <li>You must provide accurate registration details and maintain the confidentiality of your credentials.</li>
          <li>Accounts operate with customer role permissions unless explicitly assigned administrative privileges by the operator.</li>
          <li>Automated scraping, unauthorized API bypass attempts, credential sharing, and abuse of coupons or checkout APIs are prohibited.</li>
        </ul>
      ),
    },
    {
      id: 'pricing',
      heading: '3. Pricing, Inventory & Taxes',
      body: (
        <ul className="list-disc space-y-1.5 pl-5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          <li>All displayed prices and checkout totals are validated authoritatively on the backend against live PostgreSQL product records.</li>
          <li>Adding an item to your cart does not reserve inventory. Stock is reserved atomically only when an order is placed.</li>
          <li>GST invoices (CGST/SGST or IGST) are generated only after confirmed payment and depend on final configured seller tax settings.</li>
        </ul>
      ),
    },
    {
      id: 'payments',
      heading: '4. Payments & Order Confirmation',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          The current storefront build is configured for <strong>Razorpay Test Mode (INR)</strong> verification only and does not
          process real-money charges. Orders are confirmed solely after server-side HMAC-SHA256 payment verification or
          signed webhook confirmation. Failed payment retries do not overwrite a previously verified paid attempt.
        </p>
      ),
    },
    {
      id: 'law',
      heading: '5. Governing Law & Disputes',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Disputes are subject to applicable Indian commercial and consumer protection laws and the jurisdiction of{' '}
          <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.jurisdictionCity}</code> (to be finalized by legal counsel
          prior to live launch).
        </p>
      ),
    },
  ]

  return (
    <LegalPageLayout
      title="Terms of Service"
      subtitle="Usage conditions, authoritative pricing rules, account responsibilities, and pre-launch notices for V DigitaL SpacE."
      icon={FileText}
      sections={sections}
    />
  )
}
