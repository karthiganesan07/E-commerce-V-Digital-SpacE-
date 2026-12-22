import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { api, registerAuthRefreshHandler, setAuthAccessToken } from '../lib/api'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  // Access token stays STRICTLY in memory (never localStorage or sessionStorage)
  const [accessToken, setAccessTokenState] = useState(null)
  const [user, setUser] = useState(null)
  const [authLoading, setAuthLoading] = useState(true)
  const refreshInFlightRef = useRef(null)

  const applySession = useCallback((authResponse) => {
    const token = authResponse?.accessToken || null
    setAuthAccessToken(token)
    setAccessTokenState(token)
    setUser(authResponse?.user || null)
    return token
  }, [])

  const clearSession = useCallback(() => {
    setAuthAccessToken(null)
    setAccessTokenState(null)
    setUser(null)
  }, [])

  const refresh = useCallback(async () => {
    if (!refreshInFlightRef.current) {
      refreshInFlightRef.current = api
        .refreshSession()
        .then((res) => applySession(res))
        .catch(() => {
          clearSession()
          return null
        })
        .finally(() => {
          refreshInFlightRef.current = null
        })
    }
    return refreshInFlightRef.current
  }, [applySession, clearSession])

  useEffect(() => {
    registerAuthRefreshHandler(refresh)
    let cancelled = false
    refresh().finally(() => {
      if (!cancelled) setAuthLoading(false)
    })
    return () => {
      cancelled = true
    }
  }, [refresh])

  const login = useCallback(
    async (credentials) => {
      const res = await api.login(credentials)
      applySession(res)
      return res
    },
    [applySession]
  )

  const register = useCallback(
    async (payload) => {
      const res = await api.register(payload)
      applySession(res)
      return res
    },
    [applySession]
  )

  const logout = useCallback(async () => {
    try {
      await api.logout()
    } catch {
      // Clear local session regardless of network response
    } finally {
      clearSession()
    }
  }, [clearSession])

  const updateUser = useCallback((nextUser) => {
    setUser(nextUser)
  }, [])

  const value = useMemo(
    () => ({
      user,
      accessToken,
      authLoading,
      isAuthenticated: Boolean(user && accessToken),
      isAdmin: user?.role === 'ADMIN',
      login,
      register,
      logout,
      refresh,
      updateUser,
    }),
    [user, accessToken, authLoading, login, register, logout, refresh, updateUser]
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
