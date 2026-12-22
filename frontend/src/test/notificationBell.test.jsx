import { describe, it, expect, vi } from 'vitest'
import { render, screen, fireEvent } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import NotificationBell from '../components/NotificationBell'

const markReadMock = vi.fn()
const markAllMock = vi.fn()

vi.mock('../context/StoreContext', () => ({
  useStore: () => ({
    notifications: [
      { id: 'n1', title: 'Order Confirmed', message: 'Order ORD-1 confirmed', read: false, type: 'ORDER_CONFIRMATION' },
      { id: 'n2', title: 'Payment Failed', message: 'Declined', read: false, type: 'PAYMENT_FAILED' },
    ],
    unreadCount: 2,
    markNotificationRead: markReadMock,
    markAllNotificationsRead: markAllMock,
  }),
}))

describe('NotificationBell', () => {
  it('displays unread count badge and invokes mark all read', () => {
    render(
      <MemoryRouter>
        <NotificationBell />
      </MemoryRouter>
    )

    expect(screen.getByText('2')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Notifications \(2 unread\)/i }))
    expect(screen.getByText('Order Confirmed')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Mark all read/i }))
    expect(markAllMock).toHaveBeenCalledTimes(1)
  })
})
