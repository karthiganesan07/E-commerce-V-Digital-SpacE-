import { describe, it, expect, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { RequireAdmin, RequireAuth } from '../components/RouteGuards'

let mockAuthState = {
  isAuthenticated: true,
  isAdmin: false,
  authLoading: false,
}

vi.mock('../context/AuthContext', () => ({
  useAuth: () => mockAuthState,
}))

describe('RouteGuards RBAC enforcement', () => {
  it('blocks non-admin user from /admin', () => {
    mockAuthState = { isAuthenticated: true, isAdmin: false, authLoading: false }
    render(
      <MemoryRouter initialEntries={['/admin']}>
        <Routes>
          <Route
            path="/admin"
            element={
              <RequireAdmin>
                <div>SECRET ADMIN CONSOLE</div>
              </RequireAdmin>
            }
          />
        </Routes>
      </MemoryRouter>
    )

    expect(screen.getByText(/Administrator Access Required/i)).toBeInTheDocument()
    expect(screen.queryByText('SECRET ADMIN CONSOLE')).not.toBeInTheDocument()
  })

  it('redirects guest to /login on RequireAuth', () => {
    mockAuthState = { isAuthenticated: false, isAdmin: false, authLoading: false }
    render(
      <MemoryRouter initialEntries={['/account']}>
        <Routes>
          <Route
            path="/account"
            element={
              <RequireAuth>
                <div>PRIVATE ACCOUNT</div>
              </RequireAuth>
            }
          />
          <Route path="/login" element={<div>LOGIN PAGE</div>} />
        </Routes>
      </MemoryRouter>
    )

    expect(screen.getByText('LOGIN PAGE')).toBeInTheDocument()
  })
})
