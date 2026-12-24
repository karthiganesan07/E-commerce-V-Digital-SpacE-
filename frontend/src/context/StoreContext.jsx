import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { api } from '../lib/api'
import { useAuth } from './AuthContext'
import { getEffectivePrice } from '../lib/constants'

const StoreContext = createContext(null)
const CART_KEY = 'deskforge_cart_v1'
const SAVED_KEY = 'vds_saved_for_later_v1'
const COMPARE_KEY = 'vds_compare_v1'
const RECENT_KEY = 'vds_recent_viewed_v1'
const RESTOCK_KEY = 'vds_restock_alerts_v1'

function loadJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key)
    return raw ? JSON.parse(raw) : fallback
  } catch {
    return fallback
  }
}

function clearGuestCartStorage() {
  try {
    localStorage.removeItem(CART_KEY)
    localStorage.removeItem(SAVED_KEY)
  } catch {
    // ignore storage errors
  }
}

function mapServerCartItem(item) {
  return {
    productId: Number(item.productId),
    sku: item.sku || null,
    name: item.name,
    brand: item.brand || null,
    categoryName: item.categoryName || item.subcategoryName || '',
    subcategoryName: item.subcategoryName || '',
    imageUrl: item.imageUrl || null,
    quantity: Number(item.quantity || 1),
    price: Number(item.price ?? item.effectivePrice ?? 0),
    discountPrice: item.discountPrice != null ? Number(item.discountPrice) : null,
    effectivePrice: Number(item.effectivePrice ?? item.price ?? 0),
    lineTotal: Number(item.lineTotal ?? 0),
    availableQuantity: Number(item.availableQuantity ?? 0),
    lowStockThreshold: Number(item.lowStockThreshold ?? 10),
    active: item.active !== false,
    inStock: item.inStock !== false,
    stockAdjusted: Boolean(item.stockAdjusted),
    priceChanged: Boolean(item.priceChanged),
    previousPrice: item.previousPrice != null ? Number(item.previousPrice) : null,
    savedForLater: Boolean(item.savedForLater),
    bulkUnitPrice: Number(item.bulkUnitPrice ?? item.effectivePrice ?? item.price ?? 0),
    lineBulkSavings: Number(item.lineBulkSavings ?? 0),
    appliedBulkRuleName: item.appliedBulkRuleName || null,
  }
}

export function StoreProvider({ children }) {
  const { isAuthenticated, user, authLoading } = useAuth()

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
  const [savedForLater, setSavedForLater] = useState(() => {
    const saved = loadJson(SAVED_KEY, [])
    return Array.isArray(saved) ? saved.slice(0, 30) : []
  })
  const [cartLoading, setCartLoading] = useState(false)
  const [cartError, setCartError] = useState(null)
  const [cartNotices, setCartNotices] = useState([])
  const [cartMeta, setCartMeta] = useState(null)

  const [cartOpen, setCartOpen] = useState(false)
  const [aiDrawerOpen, setAiDrawerOpen] = useState(false)
  const [commandOpen, setCommandOpen] = useState(false)
  const [compareOpen, setCompareOpen] = useState(false)
  const [quickViewProduct, setQuickViewProduct] = useState(null)
  const [compareIds, setCompareIds] = useState(() => {
    const saved = loadJson(COMPARE_KEY, [])
    return Array.isArray(saved) ? saved.slice(0, 4) : []
  })
  const [recentIds, setRecentIds] = useState(() => {
    const saved = loadJson(RECENT_KEY, [])
    return Array.isArray(saved) ? saved.slice(0, 8) : []
  })
  const [restockWatchIds, setRestockWatchIds] = useState(() => {
    const saved = loadJson(RESTOCK_KEY, [])
    return Array.isArray(saved) ? saved.slice(0, 40) : []
  })
  const [toasts, setToasts] = useState([])
  const [apiStatus, setApiStatus] = useState('checking')

  const prevUserIdRef = useRef(null)
  const activeCartSyncRef = useRef(null)

  const dismissToast = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id))
  }, [])

  const notify = useCallback((message, type = 'success') => {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 6)}`
    setToasts((prev) => [...prev, { id, message, type }])
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id))
    }, 4200)
  }, [])

  const dismissCartNotice = useCallback((index) => {
    setCartNotices((prev) => prev.filter((_, i) => i !== index))
  }, [])

  const applyServerCart = useCallback(
    (resp, { toastNotices = true } = {}) => {
      if (!resp || typeof resp !== 'object') return
      const mappedItems = Array.isArray(resp.items) ? resp.items.map(mapServerCartItem) : []
      const mappedSaved = Array.isArray(resp.savedItems) ? resp.savedItems.map(mapServerCartItem) : []
      const incomingNotices = Array.isArray(resp.notices) ? resp.notices : []

      setCart(mappedItems)
      setSavedForLater(mappedSaved)
      setCartMeta({
        cartId: resp.cartId ?? null,
        version: resp.version ?? 0,
        itemCount: Number(resp.itemCount ?? mappedItems.reduce((s, i) => s + i.quantity, 0)),
        subtotal: Number(resp.subtotal ?? 0),
        totalSavings: Number(resp.totalSavings ?? 0),
        estimatedGst: Number(resp.estimatedGst ?? 0),
        freeShippingThreshold: Number(resp.freeShippingThreshold ?? 999),
        freeShippingRemaining: Number(resp.freeShippingRemaining ?? 999),
        freeShippingUnlocked: Boolean(resp.freeShippingUnlocked),
      })
      setCartError(null)
      if (incomingNotices.length > 0) {
        setCartNotices(incomingNotices)
        if (toastNotices) {
          incomingNotices.slice(0, 3).forEach((n) => {
            if (n?.message) notify(n.message, 'info')
          })
        }
      } else {
        setCartNotices([])
      }
    },
    [notify]
  )

  // Persist guest cart ONLY when NOT authenticated (prevents leaking one user's cart to another)
  useEffect(() => {
    if (isAuthenticated || authLoading) return
    try {
      localStorage.setItem(CART_KEY, JSON.stringify(cart))
    } catch {
      // ignore storage errors
    }
  }, [cart, isAuthenticated, authLoading])

  useEffect(() => {
    if (isAuthenticated || authLoading) return
    try {
      localStorage.setItem(SAVED_KEY, JSON.stringify(savedForLater))
    } catch {
      // ignore storage errors
    }
  }, [savedForLater, isAuthenticated, authLoading])

  useEffect(() => {
    try {
      localStorage.setItem(COMPARE_KEY, JSON.stringify(compareIds))
    } catch {
      // ignore storage errors
    }
  }, [compareIds])

  useEffect(() => {
    try {
      localStorage.setItem(RECENT_KEY, JSON.stringify(recentIds))
    } catch {
      // ignore storage errors
    }
  }, [recentIds])

  useEffect(() => {
    try {
      localStorage.setItem(RESTOCK_KEY, JSON.stringify(restockWatchIds))
    } catch {
      // ignore storage errors
    }
  }, [restockWatchIds])

  const refreshCart = useCallback(
    async ({ silent = false, toastNotices = false } = {}) => {
      if (!isAuthenticated) {
        setCartMeta(null)
        setCartError(null)
        return null
      }
      if (!silent) setCartLoading(true)
      setCartError(null)
      try {
        const resp = await api.getCart()
        applyServerCart(resp, { toastNotices })
        return resp
      } catch (err) {
        setCartError(err.message || 'Unable to sync your shopping cart.')
        return null
      } finally {
        if (!silent) setCartLoading(false)
      }
    },
    [isAuthenticated, applyServerCart]
  )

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

  const refreshMyOrders = useCallback(
    async ({ silent = false } = {}) => {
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
    },
    [isAuthenticated]
  )

  useEffect(() => {
    refreshProducts()
    refreshCategories()
  }, [refreshProducts, refreshCategories])

  // Sync user-scoped resources and merge/isolate persistent DB cart on auth changes
  useEffect(() => {
    if (authLoading) return

    const currentUserId = isAuthenticated ? String(user?.id || '') : null
    const prevUserId = prevUserIdRef.current

    if (currentUserId) {
      refreshWishlist()
      refreshNotifications()
      refreshMyOrders({ silent: true })

      // Merge any pre-login guest localStorage cart into PostgreSQL once per login transition
      if (prevUserId !== currentUserId) {
        prevUserIdRef.current = currentUserId
        const guestCart = loadJson(CART_KEY, [])
        const guestSaved = loadJson(SAVED_KEY, [])
        const hasGuestItems = (Array.isArray(guestCart) && guestCart.length > 0)
          || (Array.isArray(guestSaved) && guestSaved.length > 0)

        setCartLoading(true)
        setCartError(null)

        const syncPromise = hasGuestItems
          ? api.mergeGuestCart({
              items: (Array.isArray(guestCart) ? guestCart : []).map((i) => ({
                productId: Number(i.productId),
                quantity: Math.max(1, Math.min(999, Number(i.quantity || 1))),
                expectedUnitPrice: getEffectivePrice(i) || undefined,
              })),
              savedItems: (Array.isArray(guestSaved) ? guestSaved : []).map((i) => ({
                productId: Number(i.productId),
                quantity: 1,
                expectedUnitPrice: getEffectivePrice(i) || undefined,
              })),
            })
          : api.getCart()

        activeCartSyncRef.current = syncPromise
        syncPromise
          .then((resp) => {
            if (activeCartSyncRef.current !== syncPromise) return
            if (hasGuestItems) clearGuestCartStorage()
            applyServerCart(resp, { toastNotices: true })
          })
          .catch((err) => {
            if (activeCartSyncRef.current !== syncPromise) return
            setCartError(err.message || 'Unable to load your saved cart.')
          })
          .finally(() => {
            if (activeCartSyncRef.current === syncPromise) {
              setCartLoading(false)
              activeCartSyncRef.current = null
            }
          })
      }
    } else {
      // Logout / unauthenticated isolation: never expose previous user's cart
      if (prevUserId !== null) {
        clearGuestCartStorage()
        setCart([])
        setSavedForLater([])
        setCartMeta(null)
        setCartNotices([])
        setCartError(null)
      }
      prevUserIdRef.current = null
      activeCartSyncRef.current = null
      setWishlist([])
      setNotifications([])
      setUnreadCount(0)
      setOrders([])
    }
  }, [authLoading, isAuthenticated, user?.id, refreshWishlist, refreshNotifications, refreshMyOrders, applyServerCart])

  // Keep guest cart items synced cleanly against live stock/prices
  useEffect(() => {
    if (isAuthenticated || !products.length) return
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
              discountPrice: live.discountPrice != null ? Number(live.discountPrice) : null,
              effectivePrice: Number(getEffectivePrice(live)),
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
  }, [products, isAuthenticated])

  const addToCart = useCallback(
    (product, quantity = 1) => {
      const qty = Math.max(1, Math.floor(Number(quantity) || 1))
      const stock = Number(product.availableQuantity ?? 0)
      if (stock <= 0) {
        notify(`${product.name} is currently out of stock.`, 'error')
        return false
      }

      if (isAuthenticated) {
        const expectedPrice = getEffectivePrice(product)
        api
          .addCartItem(product.id, qty, expectedPrice)
          .then((resp) => {
            applyServerCart(resp, { toastNotices: true })
            notify(`Added ${qty} × ${product.name} to cart`)
          })
          .catch((err) => {
            notify(err.message || `Could not add ${product.name} to cart.`, 'error')
            refreshCart({ silent: true })
          })
        return true
      }

      let added = false
      let clamped = false
      setCart((prev) => {
        const idx = prev.findIndex((item) => item.productId === product.id)
        const existingQty = idx >= 0 ? prev[idx].quantity : 0
        const nextQty = Math.min(stock, existingQty + qty)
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
            price: Number(product.price),
            discountPrice: product.discountPrice != null ? Number(product.discountPrice) : null,
            effectivePrice: getEffectivePrice(product),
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
            price: Number(product.price),
            discountPrice: product.discountPrice != null ? Number(product.discountPrice) : null,
            effectivePrice: getEffectivePrice(product),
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
        notify(`Added ${qty} × ${product.name} to cart`)
      }
      return true
    },
    [isAuthenticated, notify, applyServerCart, refreshCart]
  )

  const updateCartQuantity = useCallback(
    (productId, quantity) => {
      const qty = Math.max(0, Math.floor(Number(quantity) || 0))
      if (isAuthenticated) {
        const current = cart.find((i) => Number(i.productId) === Number(productId))
        const expectedPrice = current ? getEffectivePrice(current) : undefined
        api
          .updateCartItem(productId, qty, expectedPrice)
          .then((resp) => applyServerCart(resp, { toastNotices: true }))
          .catch((err) => {
            notify(err.message || 'Unable to update quantity.', 'error')
            refreshCart({ silent: true })
          })
        return
      }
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
    [isAuthenticated, cart, products, notify, applyServerCart, refreshCart]
  )

  const removeFromCart = useCallback(
    (productId) => {
      if (isAuthenticated) {
        api
          .removeCartItem(productId)
          .then((resp) => applyServerCart(resp, { toastNotices: true }))
          .catch((err) => {
            notify(err.message || 'Unable to remove item.', 'error')
            refreshCart({ silent: true })
          })
        return
      }
      setCart((prev) => prev.filter((item) => item.productId !== productId))
    },
    [isAuthenticated, applyServerCart, notify, refreshCart]
  )

  const clearCart = useCallback(() => {
    if (isAuthenticated) {
      api
        .clearCart(false)
        .then((resp) => applyServerCart(resp, { toastNotices: false }))
        .catch((err) => {
          notify(err.message || 'Unable to clear cart.', 'error')
          refreshCart({ silent: true })
        })
      return
    }
    setCart([])
  }, [isAuthenticated, applyServerCart, notify, refreshCart])

  const saveForLater = useCallback(
    (productOrId) => {
      const targetId = typeof productOrId === 'object' ? Number(productOrId?.productId ?? productOrId?.id) : Number(productOrId)
      if (!Number.isFinite(targetId)) return
      const cartItem = cart.find((i) => Number(i.productId) === targetId)
      const live = products.find((p) => Number(p.id) === targetId)
      const source = live || cartItem || (typeof productOrId === 'object' ? productOrId : null)
      const label = source?.name || `product #${targetId}`

      if (isAuthenticated) {
        api
          .saveCartItemForLater(targetId)
          .then((resp) => {
            applyServerCart(resp, { toastNotices: true })
            notify(`Saved ${label} for later`, 'info')
          })
          .catch((err) => {
            notify(err.message || 'Unable to save item for later.', 'error')
            refreshCart({ silent: true })
          })
        return
      }

      if (!source) return
      const entry = {
        productId: targetId,
        name: source.name,
        price: Number(getEffectivePrice(source)),
        effectivePrice: Number(getEffectivePrice(source)),
        categoryName: source.categoryName || source.subcategoryName || '',
        imageUrl: source.imageUrl,
      }
      setCart((prev) => prev.filter((i) => Number(i.productId) !== targetId))
      setSavedForLater((prev) => [entry, ...prev.filter((i) => Number(i.productId) !== targetId)].slice(0, 30))
      notify(`Saved ${entry.name} for later`, 'info')
    },
    [isAuthenticated, cart, products, notify, applyServerCart, refreshCart]
  )

  const moveSavedToCart = useCallback(
    (productId) => {
      const targetId = Number(productId)
      if (isAuthenticated) {
        api
          .moveSavedCartItemToCart(targetId)
          .then((resp) => {
            applyServerCart(resp, { toastNotices: true })
            notify('Moved item back to cart')
          })
          .catch((err) => {
            notify(err.message || 'Unable to move item to cart.', 'error')
            refreshCart({ silent: true })
          })
        return true
      }

      const savedItem = savedForLater.find((i) => Number(i.productId) === targetId)
      const live = products.find((p) => Number(p.id) === targetId)
      const target = live || (savedItem ? { ...savedItem, id: savedItem.productId, availableQuantity: 1 } : null)
      if (!target) return false
      const added = addToCart(target, 1)
      if (added) {
        setSavedForLater((prev) => prev.filter((i) => Number(i.productId) !== targetId))
      }
      return added
    },
    [isAuthenticated, savedForLater, products, addToCart, applyServerCart, notify, refreshCart]
  )

  const removeSavedForLater = useCallback(
    (productId) => {
      const targetId = Number(productId)
      if (isAuthenticated) {
        api
          .removeCartItem(targetId)
          .then((resp) => applyServerCart(resp, { toastNotices: false }))
          .catch((err) => {
            notify(err.message || 'Unable to remove saved item.', 'error')
            refreshCart({ silent: true })
          })
        return
      }
      setSavedForLater((prev) => prev.filter((i) => Number(i.productId) !== targetId))
    },
    [isAuthenticated, applyServerCart, notify, refreshCart]
  )

  const addManyToCart = useCallback(
    (itemsList = []) => {
      let addedCount = 0
      let skippedCount = 0
      const valid = []
      itemsList.forEach((entry) => {
        const prod = entry?.product || entry
        const qty = Number(entry?.quantity || 1)
        if (!prod?.id) return
        if (Number(prod.availableQuantity ?? 0) <= 0) {
          skippedCount += 1
          return
        }
        valid.push({ prod, qty })
      })

      if (isAuthenticated) {
        if (valid.length > 0) {
          api
            .mergeGuestCart({
              items: valid.map(({ prod, qty }) => ({
                productId: Number(prod.id),
                quantity: Math.max(1, Math.min(999, qty)),
                expectedUnitPrice: getEffectivePrice(prod) || undefined,
              })),
              savedItems: [],
            })
            .then((resp) => {
              applyServerCart(resp, { toastNotices: true })
              notify(`Added ${valid.length} item(s) to your cart`)
            })
            .catch((err) => {
              notify(err.message || 'Unable to add items to cart.', 'error')
              refreshCart({ silent: true })
            })
        }
        return { addedCount: valid.length, skippedCount }
      }

      valid.forEach(({ prod, qty }) => {
        addToCart(prod, qty)
        addedCount += 1
      })
      return { addedCount, skippedCount }
    },
    [isAuthenticated, addToCart, applyServerCart, notify, refreshCart]
  )

  const toggleCompare = useCallback(
    (productOrId) => {
      const id = Number(typeof productOrId === 'object' ? productOrId?.id : productOrId)
      if (!Number.isFinite(id)) return false
      const name = typeof productOrId === 'object' ? productOrId?.name : `Product #${id}`
      let result = false
      setCompareIds((prev) => {
        if (prev.includes(id)) {
          notify(`Removed ${name} from compare tray`, 'info')
          return prev.filter((itemId) => itemId !== id)
        }
        if (prev.length >= 4) {
          notify('Compare tray holds up to 4 products at once.', 'info')
          return prev
        }
        result = true
        notify(`Added ${name} to compare (${prev.length + 1}/4)`)
        return [...prev, id]
      })
      return result
    },
    [notify]
  )

  const isCompared = useCallback(
    (productId) => compareIds.includes(Number(productId)),
    [compareIds]
  )

  const clearCompare = useCallback(() => {
    setCompareIds([])
    setCompareOpen(false)
  }, [])

  const compareProducts = useMemo(
    () =>
      compareIds
        .map((cid) => products.find((p) => Number(p.id) === Number(cid)))
        .filter(Boolean),
    [compareIds, products]
  )

  const recordProductView = useCallback((productId) => {
    const id = Number(productId)
    if (!Number.isFinite(id)) return
    setRecentIds((prev) => [id, ...prev.filter((x) => x !== id)].slice(0, 8))
  }, [])

  const recentProducts = useMemo(
    () =>
      recentIds
        .map((rid) => products.find((p) => Number(p.id) === Number(rid)))
        .filter(Boolean),
    [recentIds, products]
  )

  const openQuickView = useCallback(
    (product) => {
      if (product?.id) {
        recordProductView(product.id)
      }
      setQuickViewProduct(product || null)
    },
    [recordProductView]
  )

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

  const toggleRestockWatch = useCallback(
    async (productOrId) => {
      const id = typeof productOrId === 'object' ? Number(productOrId?.id) : Number(productOrId)
      const label = typeof productOrId === 'object' && productOrId?.name ? productOrId.name : `item #${id}`
      if (!Number.isFinite(id)) return
      const already = restockWatchIds.includes(id)
      if (isAuthenticated && typeof api.subscribeRestockAlert === 'function') {
        try {
          if (already) {
            await api.unsubscribeRestockAlert(id)
            setRestockWatchIds((prev) => prev.filter((x) => x !== id))
            notify(`Removed stock alert for ${label}`, 'info')
          } else {
            await api.subscribeRestockAlert(id, { notifyInApp: true, notifyEmail: true })
            setRestockWatchIds((prev) => [id, ...prev.filter((x) => x !== id)].slice(0, 40))
            notify(`Back-in-stock alert active for ${label}`)
          }
          return
        } catch (err) {
          notify(err.message || 'Unable to update restock alert', 'error')
          return
        }
      }
      setRestockWatchIds((prev) => {
        if (prev.includes(id)) {
          notify(`Removed stock alert for ${label}`, 'info')
          return prev.filter((x) => x !== id)
        }
        notify(`Stock alert saved locally for ${label}`)
        return [id, ...prev].slice(0, 40)
      })
    },
    [isAuthenticated, restockWatchIds, notify]
  )

  const isWatchingRestock = useCallback(
    (productId) => restockWatchIds.includes(Number(productId)),
    [restockWatchIds]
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

  const cartCount = useMemo(() => {
    if (isAuthenticated && cartMeta) return cartMeta.itemCount
    return cart.reduce((sum, item) => sum + item.quantity, 0)
  }, [isAuthenticated, cartMeta, cart])

  const cartSubtotal = useMemo(() => {
    if (isAuthenticated && cartMeta) return cartMeta.subtotal
    return cart.reduce((sum, item) => {
      const live = products.find((p) => p.id === item.productId)
      const price = live ? getEffectivePrice(live) : getEffectivePrice(item)
      return sum + price * item.quantity
    }, 0)
  }, [isAuthenticated, cartMeta, cart, products])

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
      cartLoading,
      cartError,
      cartNotices,
      cartMeta,
      dismissCartNotice,
      refreshCart,
      addToCart,
      addManyToCart,
      updateCartQuantity,
      removeFromCart,
      clearCart,
      savedForLater,
      saveForLater,
      moveSavedToCart,
      removeSavedForLater,
      cartOpen,
      setCartOpen,
      aiDrawerOpen,
      setAiDrawerOpen,
      commandOpen,
      setCommandOpen,
      compareIds,
      compareProducts,
      compareOpen,
      setCompareOpen,
      toggleCompare,
      isCompared,
      clearCompare,
      quickViewProduct,
      setQuickViewProduct,
      openQuickView,
      recentIds,
      recentProducts,
      recordProductView,
      restockWatchIds,
      toggleRestockWatch,
      isWatchingRestock,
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
      cartLoading,
      cartError,
      cartNotices,
      cartMeta,
      dismissCartNotice,
      refreshCart,
      addToCart,
      addManyToCart,
      updateCartQuantity,
      removeFromCart,
      clearCart,
      savedForLater,
      saveForLater,
      moveSavedToCart,
      removeSavedForLater,
      cartOpen,
      aiDrawerOpen,
      commandOpen,
      compareIds,
      compareProducts,
      compareOpen,
      toggleCompare,
      isCompared,
      clearCompare,
      quickViewProduct,
      openQuickView,
      recentIds,
      recentProducts,
      recordProductView,
      restockWatchIds,
      toggleRestockWatch,
      isWatchingRestock,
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
