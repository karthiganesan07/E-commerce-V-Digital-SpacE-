import { useState } from 'react'
import { Bell, Check, CheckCheck, RefreshCw, Package, CreditCard, RotateCcw } from 'lucide-react'
import { useStore } from '../context/StoreContext'
import { EmptyState } from '../components/States'
import { formatDateTime } from '../lib/constants'

function getNotificationMeta(type = '') {
  const t = String(type).toUpperCase()
  if (t.includes('REFUND')) {
    return { icon: RotateCcw, badge: 'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/50 dark:text-amber-300 dark:border-amber-900' }
  }
  if (t.includes('PAY') || t.includes('FAIL')) {
    return { icon: CreditCard, badge: 'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/50 dark:text-emerald-300 dark:border-emerald-900' }
  }
  if (t.includes('ORDER') || t.includes('SHIP')) {
    return { icon: Package, badge: 'bg-blue-50 text-blue-700 border-blue-200 dark:bg-blue-950/50 dark:text-blue-300 dark:border-blue-900' }
  }
  return { icon: Bell, badge: 'bg-slate-100 text-slate-600 border-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700' }
}

export default function NotificationsPage() {
  const {
    notifications,
    unreadCount,
    refreshNotifications,
    markNotificationRead,
    markAllNotificationsRead,
  } = useStore()
  const [filter, setFilter] = useState('all')

  const displayed = filter === 'unread' ? notifications.filter((n) => !n.read) : notifications

  return (
    <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8 animate-fade-in">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div>
          <span className="text-xs font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
            Activity Feed
          </span>
          <h1 className="mt-1 font-display text-3xl font-bold text-slate-900 dark:text-white">
            Notification Center
          </h1>
          <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
            Scoped real-time updates for orders, payments, refunds, and status changes ({unreadCount} unread).
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={refreshNotifications}
            className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 cursor-pointer"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </button>
          {unreadCount > 0 && (
            <button
              type="button"
              onClick={markAllNotificationsRead}
              className="inline-flex items-center gap-1.5 rounded-full bg-blue-600 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-700 cursor-pointer"
            >
              <CheckCheck className="h-3.5 w-3.5" />
              Mark all read
            </button>
          )}
        </div>
      </div>

      <div className="mb-6 flex gap-2">
        {[
          { key: 'all', label: `All (${notifications.length})` },
          { key: 'unread', label: `Unread (${unreadCount})` },
        ].map((tab) => (
          <button
            key={tab.key}
            type="button"
            onClick={() => setFilter(tab.key)}
            className={`rounded-full px-4 py-1.5 text-xs font-semibold transition cursor-pointer ${
              filter === tab.key
                ? 'bg-slate-900 text-white dark:bg-blue-600'
                : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {displayed.length === 0 ? (
        <EmptyState
          icon={Bell}
          title={filter === 'unread' ? 'All caught up!' : 'No notifications yet'}
          description="Place an order or trigger a payment update to receive notifications here."
        />
      ) : (
        <div className="divide-y divide-slate-200 overflow-hidden rounded-2xl border border-slate-200 bg-white studio-surface dark:divide-slate-800 dark:border-slate-800 dark:bg-slate-900">
          {displayed.map((n) => {
            const meta = getNotificationMeta(n.type)
            const Icon = meta.icon
            return (
              <div
                key={n.id}
                className={`flex flex-col sm:flex-row sm:items-start justify-between gap-3 sm:gap-4 px-5 py-4.5 transition ${
                  n.read
                    ? 'opacity-80'
                    : 'border-l-4 border-l-blue-600 bg-blue-50/40 dark:bg-blue-950/25'
                }`}
              >
                <div className="flex items-start gap-3 min-w-0">
                  <span className={`mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-xl border ${meta.badge}`}>
                    <Icon className="h-4 w-4" />
                  </span>
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className={`rounded-full border px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide ${meta.badge}`}>
                        {n.type}
                      </span>
                      {!n.read && (
                        <span className="h-2 w-2 rounded-full bg-blue-600" aria-label="Unread indicator" />
                      )}
                      <span className="text-xs text-slate-400">{formatDateTime(n.notificationDate)}</span>
                    </div>
                    <h2 className="mt-1.5 font-display text-sm font-bold text-slate-900 dark:text-white">
                      {n.title || n.orderReference}
                    </h2>
                    <p className="mt-0.5 text-sm text-slate-600 dark:text-slate-300">{n.message}</p>
                  </div>
                </div>
                {!n.read && (
                  <button
                    type="button"
                    onClick={() => markNotificationRead(n.id)}
                    className="inline-flex shrink-0 items-center gap-1 rounded-full border border-blue-200 bg-white px-3 py-1.5 text-xs font-semibold text-blue-700 hover:bg-blue-50 dark:border-blue-800 dark:bg-slate-800 dark:text-blue-300 cursor-pointer"
                  >
                    <Check className="h-3.5 w-3.5" />
                    Mark read
                  </button>
                )}
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}
