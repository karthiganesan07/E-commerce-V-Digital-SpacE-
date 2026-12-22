import { describe, it, expect, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import { AuthProvider, useAuth } from '../context/AuthContext'
import { api, setAuthAccessToken } from '../lib/api'

function Probe() {
  const { user, isAuthenticated, authLoading, login } = useAuth()
  return (
    <div>
      <span data-testid="loading">{String(authLoading)}</span>
      <span data-testid="auth">{String(isAuthenticated)}</span>
      <span data-testid="email">{user?.email || ''}</span>
      <button onClick={() => login({ email: 'ada@test.com', password: 'Password1!' })}>
        doLogin
      </button>
    </div>
  )
}

describe('AuthContext & Hybrid Token Security', () => {
  it('restores session via silent HttpOnly cookie refresh and never stores tokens in Web Storage', async () => {
    setAuthAccessToken(null)
    const fetchMock = vi.fn().mockImplementation((url) => {
      if (String(url).includes('/api/v1/auth/refresh')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({
              accessToken: 'mem-jwt-token-123',
              tokenType: 'Bearer',
              expiresInSeconds: 900,
              user: { id: 'c-1', firstname: 'Ada', lastname: 'Lovelace', email: 'ada@test.com', role: 'CUSTOMER' },
            }),
            { status: 200, headers: { 'content-type': 'application/json' } }
          )
        )
      }
      return Promise.resolve(new Response(JSON.stringify([]), { status: 200 }))
    })
    global.fetch = fetchMock

    render(
      <AuthProvider>
        <Probe />
      </AuthProvider>
    )

    await waitFor(() => {
      expect(screen.getByTestId('loading').textContent).toBe('false')
    })

    expect(screen.getByTestId('auth').textContent).toBe('true')
    expect(screen.getByTestId('email').textContent).toBe('ada@test.com')
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/api/v1/auth/refresh'),
      expect.objectContaining({ credentials: 'include', method: 'POST' })
    )
    expect(JSON.stringify(localStorage)).not.toContain('mem-jwt-token-123')
    expect(JSON.stringify(sessionStorage)).not.toContain('mem-jwt-token-123')

    await api.getMyOrders()
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/api/v1/orders/me'),
      expect.objectContaining({
        headers: expect.objectContaining({ Authorization: 'Bearer mem-jwt-token-123' }),
      })
    )
  })

  it('parses unified backend ErrorResponse including correlationId cleanly', async () => {
    global.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          status: 404,
          error: 'Not Found',
          message: 'Product not found with ID: 999',
          correlationId: 'corr-xyz-999',
        }),
        { status: 404, headers: { 'content-type': 'application/json' } }
      )
    )

    await expect(api.getProductById(999)).rejects.toMatchObject({
      status: 404,
      message: 'Product not found with ID: 999',
      correlationId: 'corr-xyz-999',
    })
  })
})
