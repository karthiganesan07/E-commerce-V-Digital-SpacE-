import { Mail, MapPin, Phone, Clock, User } from 'lucide-react'
import LegalPageLayout from '../components/LegalPageLayout'
import { LEGAL_PLACEHOLDERS } from '../lib/legalConfig'

export default function ContactPage() {
  const details = [
    { icon: Mail, label: 'Support Email', value: LEGAL_PLACEHOLDERS.supportEmail },
    { icon: Phone, label: 'Support Phone', value: LEGAL_PLACEHOLDERS.supportPhone },
    { icon: Clock, label: 'Support Hours', value: LEGAL_PLACEHOLDERS.supportHours },
    { icon: MapPin, label: 'Registered Business Address', value: LEGAL_PLACEHOLDERS.registeredAddress },
    { icon: User, label: 'Grievance / Compliance Officer', value: LEGAL_PLACEHOLDERS.grievanceOfficer },
  ]

  return (
    <LegalPageLayout
      title="Contact & Support"
      subtitle="Configurable business contact channels and pre-launch grievance officer details for V DigitaL SpacE."
      icon={Mail}
    >
      <section className="space-y-4">
        <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
          Customer Support Details
        </h2>
        <div className="grid gap-3 sm:grid-cols-2">
          {details.map((item) => (
            <div
              key={item.label}
              className="rounded-2xl border border-slate-200 bg-slate-50/70 p-4 dark:border-slate-800 dark:bg-slate-800/50"
            >
              <div className="flex items-center gap-2 text-xs font-semibold text-slate-500 dark:text-slate-400">
                <item.icon className="h-4 w-4 text-blue-600 dark:text-blue-400" aria-hidden="true" />
                {item.label}
              </div>
              <p className="mt-1.5 font-mono text-xs text-slate-900 dark:text-slate-100 break-words">
                {item.value}
              </p>
            </div>
          ))}
        </div>
        <p className="text-xs leading-relaxed text-slate-500 dark:text-slate-400">
          Interactive support ticket submission is not yet implemented. Replace these configurable placeholders with verified
          company contact details in <code className="font-mono">frontend/src/lib/legalConfig.js</code> before production launch.
        </p>
      </section>
    </LegalPageLayout>
  )
}
