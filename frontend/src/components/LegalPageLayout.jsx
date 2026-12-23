import { Link, useLocation } from 'react-router-dom'
import { AlertTriangle, FileText } from 'lucide-react'
import { LEGAL_NAV_LINKS, LEGAL_PLACEHOLDERS } from '../lib/legalConfig'

export default function LegalPageLayout({ title, subtitle, icon: Icon = FileText, sections = [], children }) {
  const { pathname } = useLocation()

  return (
    <div className="mx-auto max-w-5xl px-4 py-10 sm:px-6 lg:px-8 animate-fade-in">
      <header className="mb-8 border-b border-slate-200 pb-6 dark:border-slate-800">
        <div className="inline-flex items-center gap-2 rounded-full border border-blue-200 bg-blue-50/80 px-3 py-1 text-xs font-semibold text-blue-700 dark:border-blue-900 dark:bg-blue-950/50 dark:text-blue-300">
          <Icon className="h-3.5 w-3.5" aria-hidden="true" />
          Trust &amp; Legal Documentation
        </div>
        <h1 className="mt-3 font-display text-3xl sm:text-4xl font-extrabold tracking-tight text-slate-900 dark:text-white">
          {title}
        </h1>
        <p className="mt-2 max-w-2xl text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          {subtitle}
        </p>
        <p className="mt-2 text-xs text-slate-500 dark:text-slate-400">
          Effective date: <code className="font-mono">{LEGAL_PLACEHOLDERS.lastUpdated}</code>
        </p>
      </header>

      <div
        role="note"
        className="mb-8 flex items-start gap-3 rounded-2xl border border-amber-200 bg-amber-50/90 p-4 text-xs leading-relaxed text-amber-950 dark:border-amber-900/70 dark:bg-amber-950/40 dark:text-amber-200"
      >
        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600 dark:text-amber-400" aria-hidden="true" />
        <p>
          <strong>Pre-Launch Configuration Notice:</strong> Bracketed placeholders such as{' '}
          <code className="font-mono">[CONFIGURE_LEGAL_ENTITY_NAME]</code> mark business-specific details
          that must be reviewed and replaced with verified company, tax, and legal information before live
          production operation.
        </p>
      </div>

      <div className="grid gap-8 lg:grid-cols-12">
        <aside className="lg:col-span-3" aria-label="Legal pages navigation">
          <nav className="sticky top-24 space-y-1 rounded-2xl border border-slate-200 bg-white p-3 dark:border-slate-800 dark:bg-slate-900">
            <p className="px-3 pb-1 text-[11px] font-bold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Legal &amp; Support
            </p>
            {LEGAL_NAV_LINKS.map((item) => {
              const active = pathname === item.to
              return (
                <Link
                  key={item.to}
                  to={item.to}
                  aria-current={active ? 'page' : undefined}
                  className={`block rounded-xl px-3 py-2 text-xs font-semibold transition ${
                    active
                      ? 'bg-slate-900 text-white dark:bg-blue-600'
                      : 'text-slate-700 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800'
                  }`}
                >
                  {item.label}
                </Link>
              )
            })}
          </nav>
        </aside>

        <article className="lg:col-span-9 space-y-6 rounded-3xl border border-slate-200 bg-white p-6 sm:p-8 shadow-xs dark:border-slate-800 dark:bg-slate-900">
          {sections.map((section) => (
            <section key={section.id} id={section.id} className="space-y-2.5">
              <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                {section.heading}
              </h2>
              {section.body}
            </section>
          ))}
          {children}
        </article>
      </div>
    </div>
  )
}
