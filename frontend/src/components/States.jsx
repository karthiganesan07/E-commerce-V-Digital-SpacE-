import { AlertCircle, RefreshCw, PackageOpen } from 'lucide-react'

export function ProductSkeletonGrid({ count = 8 }) {
  return (
    <div className="grid grid-cols-1 gap-5 sm:gap-6 sm:grid-cols-2 lg:grid-cols-4">
      {Array.from({ length: count }).map((_, i) => (
        <div
          key={i}
          className="overflow-hidden rounded-2xl border border-slate-200/80 bg-white dark:border-slate-800 dark:bg-slate-900"
        >
          <div className="aspect-[4/3] animate-pulse bg-slate-200/70 dark:bg-slate-800" />
          <div className="space-y-3 p-4 sm:p-5">
            <div className="h-4 w-3/4 animate-pulse rounded bg-slate-200/80 dark:bg-slate-700" />
            <div className="h-3 w-full animate-pulse rounded bg-slate-100 dark:bg-slate-800" />
            <div className="h-3 w-2/3 animate-pulse rounded bg-slate-100 dark:bg-slate-800" />
            <div className="flex items-center justify-between pt-3">
              <div className="h-5 w-16 animate-pulse rounded bg-slate-200/80 dark:bg-slate-700" />
              <div className="h-8 w-16 animate-pulse rounded-full bg-slate-200/80 dark:bg-slate-700" />
            </div>
          </div>
        </div>
      ))}
    </div>
  )
}

export function ErrorBanner({ message, onRetry }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-2xl border border-rose-200 bg-rose-50/70 px-6 py-12 text-center sm:py-14 dark:border-rose-900/60 dark:bg-rose-950/30">
      <AlertCircle className="h-8 w-8 text-rose-600 dark:text-rose-400" />
      <h3 className="mt-3 font-display text-base font-semibold text-rose-900 dark:text-rose-200">
        Unable to load data
      </h3>
      <p className="mt-1 max-w-md text-sm text-rose-700 dark:text-rose-300">{message}</p>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="mt-4 inline-flex items-center gap-2 rounded-full bg-rose-700 px-4 py-2 text-xs font-semibold text-white transition hover:bg-rose-800 cursor-pointer"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          Retry Request
        </button>
      )}
    </div>
  )
}

export function EmptyState({ title, description, action, icon: Icon = PackageOpen }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-slate-300 bg-white px-6 py-14 text-center sm:py-16 dark:border-slate-700 dark:bg-slate-900">
      <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-slate-100 text-slate-400 dark:bg-slate-800">
        <Icon className="h-6 w-6" />
      </div>
      <h3 className="mt-4 font-display text-base font-semibold text-slate-900 dark:text-white">
        {title}
      </h3>
      <p className="mt-1 max-w-sm text-sm text-slate-500 dark:text-slate-400">{description}</p>
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}
