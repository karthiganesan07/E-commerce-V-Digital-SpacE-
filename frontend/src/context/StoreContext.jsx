import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { api } from '../lib/api'
import { useAuth } from './AuthContext'

import { getEffectivePrice } from '../lib/constants'

const StoreContext = createContext(null)
const CART_KEY = 'deskforge_cart_v1'

function loadJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key)
    return raw ? JSON.parse(raw) : fallback
  } catch {
    return fallback
  }
}

export function StoreProvider({ children }) {
  const { isAuthenticated, user } = useAuth()

  const [products, setProducts] = useState([])
  const [productsLoading, setProductsLoading] = useState(true)
  const [productsError, setProductsError] = useState(null)

  const [categories, setCategories] = useState([])
  const [wishlist, setWishlist] = useState([])
  const [orders, setOrders] = useState([])
  const [ordersLoading, setOrdersLoading] = useState(false)
  const [ordersError, setOrdersError] = useState(null)

  const [notifications, setNotifications] = useState([])
  const [unreadCount, setUnreadCount] = useState(0)

  const [cart, setCart] = useState(() => loadJson(CART_KEY, []))
  const [cartOpen, setCartOpen] = useState(false)
  const [aiDrawerOpen, setAiDrawerOpen] = useState(false)
  const [toasts, setToasts] = useState([])
  const [apiStatus, setApiStatus] = useState('checking')

  useEffect(() => {
    try {
      localStorage.setItem(CART_KEY, JSON.stringify(cart))
    } catch {
      // ignore storage errors
    }
  }, [cart])

  const dismissToast = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id))
  }, [])

  const notify = useCallback((message, type = 'success') => {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 6)}`
    setToasts((prev) => [...prev, { id, message, type }])
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id))
    }, 3800)
  }, [])

  const refreshProducts = useCallback(async ({ silent = false } = {}) => {
    if (!silent) setProductsLoading(true)
    setProductsError(null)
    try {
      const data = await api.getProducts()
      const list = Array.isArray(data) ? data : (data?.content || [])
      list.sort((a, b) => Number(a.id) - Number(b.id))
      setProducts(list)
      setApiStatus('online')
      return list
    } catch (err) {
      setProductsError(err.message || 'Failed to load products')
      setApiStatus('offline')
      return null
    } finally {
      if (!silent) setProductsLoading(false)
    }
  }, [])

  const refreshCategories = useCallback(async () => {
    try {
      const data = await api.getCategories()
      if (Array.isArray(data)) {
        setCategories(data)
      }
      return data
    } catch {
      return []
    }
  }, [])

  const refreshWishlist = useCallback(async () => {
    if (!isAuthenticated) {
      setWishlist([])
      return []
    }
    try {
      const data = await api.getWishlist()
      const list = Array.isArray(data) ? data : []
      setWishlist(list)
      return list
    } catch {
      return []
    }
  }, [isAuthenticated])

  const refreshNotifications = useCallback(async () => {
    if (!isAuthenticated) {
      setNotifications([])
      setUnreadCount(0)
      return []
    }
    try {
      const [items, countResp] = await Promise.all([
        api.getNotifications(),
        api.getUnreadCount(),
      ])
      const list = Array.isArray(items) ? items : []
      setNotifications(list)
      setUnreadCount(Number(countResp?.unreadCount ?? list.filter((n) => !n.read).length))
      return list
    } catch {
      return []
    }
  }, [isAuthenticated])

  const refreshMyOrders = useCallback(async ({ silent = false } = {}) => {
    if (!isAuthenticated) {
      setOrders([])
      return []
    }
    if (!silent) setOrdersLoading(true)
    setOrdersError(null)
    try {
      const data = await api.getMyOrders()
      const list = Array.isArray(data) ? data : []
      setOrders(list)
      return list
    } catch (err) {
      setOrdersError(err.message || 'Failed to load orders')
      return null
    } finally {
      if (!silent) setOrdersLoading(false)
    }
  }, [isAuthenticated])

  useEffect(() => {
    refreshProducts()
    refreshCategories()
  }, [refreshProducts, refreshCategories])

  useEffect(() => {
    if (isAuthenticated) {
      refreshWishlist()
      refreshNotifications()
      refreshMyOrders({ silent: true })
    } else {
      setWishlist([])
      setNotifications([])
      setUnreadCount(0)
      setOrders([])
    }
  }, [isAuthenticated, user?.id, refreshWishlist, refreshNotifications, refreshMyOrders])

  // Sync cart items cleanly against live stock/prices
  useEffect(() => {
    if (!products.length) return
    setCart((prev) => {
      let changed = false
      const synced = prev
        .map((item) => {
          const live = products.find((p) => p.id === item.productId)
          if (!live) return item
          const maxStock = Math.max(0, Number(live.availableQuantity ?? 0))
          const clampedQty = maxStock > 0 ? Math.min(item.quantity, maxStock) : item.quantity
          if (
            clampedQty !== item.quantity ||
            Number(getEffectivePrice(live)) !== Number(getEffectivePrice(item)) ||
            live.name !== item.name ||
            live.imageUrl !== item.imageUrl
          ) {
            changed = true
            return {
              ...item,
              quantity: clampedQty,
              price: Number(live.price),
              name: live.name,
              categoryName: live.categoryName,
              imageUrl: live.imageUrl,
            }
          }
          return item
        })
        .filter((i) => i.quantity > 0)
      return changed ? synced : prev
    })
  }, [products])

  const addToCart = useCallback(
    (product, quantity = 1) => {
      const stock = Number(product.availableQuantity ?? 0)
      if (stock <= 0) {
        notify(`${product.name} is currently out of stock.`, 'error')
        return false
      }
      let added = false
      let clamped = false
      setCart((prev) => {
        const idx = prev.findIndex((item) => item.productId === product.id)
        const existingQty = idx >= 0 ? prev[idx].quantity : 0
        const nextQty = Math.min(stock, existingQty + quantity)
        if (nextQty === existingQty) {
          clamped = true
          return prev
        }
        added = true
        if (idx >= 0) {
          const copy = [...prev]
          copy[idx] = {
            ...copy[idx],
            quantity: nextQty,
            price: getEffectivePrice(product),
            name: product.name,
            categoryName: product.categoryName,
            imageUrl: product.imageUrl,
          }
          return copy
        }
        return [
          ...prev,
          {
            productId: product.id,
            name: product.name,
            price: getEffectivePrice(product),
            categoryName: product.categoryName,
            imageUrl: product.imageUrl,
            quantity: nextQty,
          },
        ]
      })
      if (clamped) {
        notify(`Maximum available stock (${stock}) already in cart.`, 'info')
        return false
      }
      if (added) {
        notify(`Added ${quantity} × ${product.name} to cart`)
      }
      return true
    },
    [notify]
  )

  const updateCartQuantity = useCallback(
    (productId, quantity) => {
      const qty = Math.max(0, Math.floor(Number(quantity) || 0))
      if (qty === 0) {
        setCart((prev) => prev.filter((item) => item.productId !== productId))
        return
      }
      const liveProduct = products.find((p) => p.id === productId)
      const maxStock = liveProduct ? Number(liveProduct.availableQuantity) : Infinity
      if (qty > maxStock) {
        notify(`Only ${maxStock} units available for this product.`, 'info')
      }
      const finalQty = Math.min(qty, maxStock)
      setCart((prev) =>
        prev.map((item) =>
          item.productId === productId ? { ...item, quantity: finalQty } : item
        )
      )
    },
    [products, notify]
  )

  const removeFromCart = useCallback((productId) => {
    setCart((prev) => prev.filter((item) => item.productId !== productId))
  }, [])

  const clearCart = useCallback(() => {
    setCart([])
  }, [])

  const toggleWishlist = useCallback(
    async (productId) => {
      if (!isAuthenticated) {
        notify('Sign in to save items to your wishlist.', 'info')
        return false
      }
      const exists = wishlist.some((p) => Number(p.id) === Number(productId))
      try {
        if (exists) {
          await api.removeWishlist(productId)
          setWishlist((prev) => prev.filter((p) => Number(p.id) !== Number(productId)))
          notify('Removed from wishlist', 'info')
        } else {
          const added = await api.addWishlist(productId)
          setWishlist((prev) => [added, ...prev.filter((p) => Number(p.id) !== Number(productId))])
          notify('Saved to wishlist')
        }
        return true
      } catch (err) {
        notify(err.message || 'Wishlist update failed', 'error')
        return false
      }
    },
    [isAuthenticated, wishlist, notify]
  )

  const isWishlisted = useCallback(
    (productId) => wishlist.some((p) => Number(p.id) === Number(productId)),
    [wishlist]
  )

  const markNotificationRead = useCallback(async (id) => {
    try {
      const updated = await api.markNotificationRead(id)
      setNotifications((prev) => prev.map((n) => (n.id === id ? updated : n)))
      setUnreadCount((prev) => Math.max(0, prev - 1))
    } catch {
      // ignore transient error
    }
  }, [])

  const markAllNotificationsRead = useCallback(async () => {
    try {
      await api.markAllNotificationsRead()
      setNotifications((prev) => prev.map((n) => ({ ...n, read: true })))
      setUnreadCount(0)
    } catch {
      // ignore transient error
    }
  }, [])

  const cartCount = useMemo(
    () => cart.reduce((sum, item) => sum + item.quantity, 0),
    [cart]
  )

  const cartSubtotal = useMemo(
    () =>
      cart.reduce((sum, item) => {
        const live = products.find((p) => p.id === item.productId)
        const price = live ? getEffectivePrice(live) : getEffectivePrice(item)
        return sum + price * item.quantity
      }, 0),
    [cart, products]
  )

  const value = useMemo(
    () => ({
      products,
      productsLoading,
      productsError,
      refreshProducts,
      categories,
      refreshCategories,
      wishlist,
      refreshWishlist,
      toggleWishlist,
      isWishlisted,
      orders,
      ordersLoading,
      ordersError,
      refreshMyOrders,
      notifications,
      unreadCount,
      refreshNotifications,
      markNotificationRead,
      markAllNotificationsRead,
      cart,
      cartCount,
      cartSubtotal,
      addToCart,
      updateCartQuantity,
      removeFromCart,
      clearCart,
      cartOpen,
      setCartOpen,
      aiDrawerOpen,
      setAiDrawerOpen,
      apiStatus,
      toasts,
      notify,
      dismissToast,
    }),
    [
      products,
      productsLoading,
      productsError,
      refreshProducts,
      categories,
      refreshCategories,
      wishlist,
      refreshWishlist,
      toggleWishlist,
      isWishlisted,
      orders,
      ordersLoading,
      ordersError,
      refreshMyOrders,
      notifications,
      unreadCount,
      refreshNotifications,
      markNotificationRead,
      markAllNotificationsRead,
      cart,
      cartCount,
      cartSubtotal,
      addToCart,
      updateCartQuantity,
      removeFromCart,
      clearCart,
      cartOpen,
      aiDrawerOpen,
      apiStatus,
      toasts,
      notify,
      dismissToast,
    ]
  )

  return <StoreContext.Provider value={value}>{children}</StoreContext.Provider>
}

export function useStore() {
  const ctx = useContext(StoreContext)
  if (!ctx) throw new Error('useStore must be used inside StoreProvider')
  return ctx
}
