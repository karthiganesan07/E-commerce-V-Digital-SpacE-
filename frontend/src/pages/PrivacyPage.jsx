import { ShieldCheck } from 'lucide-react'
import LegalPageLayout from '../components/LegalPageLayout'
import { LEGAL_PLACEHOLDERS } from '../lib/legalConfig'

export default function PrivacyPage() {
  const sections = [
    {
      id: 'data-collected',
      heading: '1. Data Collected by the Application',
      body: (
        <ul className="list-disc space-y-1.5 pl-5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          <li><strong>Account Profile (MongoDB):</strong> First name, last name, email address, BCrypt-hashed password, role, and optional shipping address.</li>
          <li><strong>Orders, Invoices &amp; Cart (PostgreSQL):</strong> Order items, shipping snapshots, coupon codes, GST invoice/credit-note records, and authenticated persistent shopping cart items (no card numbers or raw payment secrets are stored).</li>
          <li><strong>Engagement &amp; Alerts:</strong> Saved wishlist items, product reviews, and scoped order/payment/refund notifications stored in MongoDB.</li>
          <li><strong>Browser Storage:</strong> Guest cart, guest saved-for-later items, compare tray, recently viewed product IDs, PIN-code estimate, restock watch list, and Light/Dark theme preference. Access JWT tokens are kept strictly in memory — never in <code className="font-mono text-xs">localStorage</code> or <code className="font-mono text-xs">sessionStorage</code>.</li>
        </ul>
      ),
    },
    {
      id: 'cookies',
      heading: '2. Cookies & Session Management',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Authenticated sessions use a rotating <code className="font-mono text-xs">HttpOnly; SameSite=Lax</code> refresh token cookie
          hashed with SHA-256 on the server with reuse detection and Origin checks. Production deployments must enforce HTTPS with{' '}
          <code className="font-mono text-xs">COOKIE_SECURE=true</code>.
        </p>
      ),
    },
    {
      id: 'third-parties',
      heading: '3. Third-Party Integrations',
      body: (
        <ul className="list-disc space-y-1.5 pl-5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          <li><strong>Razorpay (Test Mode in this build):</strong> Receives order amount, currency, order reference, and customer contact fields during Checkout.js flows. Razorpay secret keys never leave the backend.</li>
          <li><strong>Google Gemini AI (Optional):</strong> When <code className="font-mono text-xs">GEMINI_API_KEY</code> is configured, product queries and assistant prompts are sent to Gemini API without exposing other customers&apos; private orders or profiles. When absent, deterministic local fallbacks are used.</li>
          <li><strong>SMTP Email Delivery (Disabled by default locally):</strong> When enabled in production, transactional order/payment/refund emails go to the registered customer email. Placeholder test domains (<code className="font-mono text-xs">.test</code>, <code className="font-mono text-xs">.example</code>) are blocked from external SMTP.</li>
        </ul>
      ),
    },
    {
      id: 'rights',
      heading: '4. Your Rights & Contact',
      body: (
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Customers can view and update their profile from Account &amp; Orders. Automated self-service account deletion and data export
          APIs are planned separately and are not yet implemented. For privacy requests, contact{' '}
          <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.supportEmail}</code> (Grievance Officer:{' '}
          <code className="font-mono text-xs">{LEGAL_PLACEHOLDERS.grievanceOfficer}</code>).
        </p>
      ),
    },
  ]

  return (
    <LegalPageLayout
      title="Privacy Policy"
      subtitle="Transparent summary of how V DigitaL SpacE collects, stores, secures, and processes account, order, cookie, and AI interaction data."
      icon={ShieldCheck}
      sections={sections}
    />
  )
}
