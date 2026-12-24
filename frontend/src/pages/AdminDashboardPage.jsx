import { useCallback, useEffect, useState } from 'react'
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
} from 'recharts'
import {
  BarChart3,
  Download,
  Sparkles,
  Package,
  Tag,
  MessageSquare,
  Users,
  ClipboardList,
  CreditCard,
  Plus,
  Trash2,
  RotateCcw,
  RefreshCw,
  FileText,
} from 'lucide-react'
import { api } from '../lib/api'
import { useStore } from '../context/StoreContext'
import { ORDER_STATUS_META, formatCurrency, formatDateTime, getCategoryImage, getEffectivePrice, getOrderPaymentStatus, getOrderPaymentStatusMeta, getPaymentDisplayMeta, getProductImage, getRefundStatusMeta } from '../lib/constants'
import { clearFailedImageLogs, getFailedImageLogs, handleProductImageError, recordImageFailure, summarizeImageQa } from '../lib/imageMonitor'

const TABS = [
  { id: 'overview', label: 'Analytics & AI', icon: BarChart3 },
  { id: 'catalog', label: 'Products & Categories', icon: Package },
  { id: 'orders', label: 'Orders & Payments', icon: CreditCard },
  { id: 'returns', label: 'Returns & RMA', icon: RotateCcw },
  { id: 'bulk', label: 'Bulk Pricing', icon: Tag },
  { id: 'invoices', label: 'Invoices', icon: FileText },
  { id: 'coupons', label: 'Coupons', icon: Tag },
  { id: 'reviews', label: 'Reviews', icon: MessageSquare },
  { id: 'customers', label: 'Customers', icon: Users },
  { id: 'audit', label: 'Audit Log', icon: ClipboardList },
]

export default function AdminDashboardPage() {
  const { notify, refreshProducts, refreshCategories } = useStore()
  const [tab, setTab] = useState('overview')
  const [loading, setLoading] = useState(true)

  const [analytics, setAnalytics] = useState(null)
  const [aiSummary, setAiSummary] = useState(null)
  const [products, setProducts] = useState([])
  const [categories, setCategories] = useState([])
  const [orders, setOrders] = useState([])
  const [payments, setPayments] = useState([])
  const [coupons, setCoupons] = useState([])
  const [reviews, setReviews] = useState([])
  const [customers, setCustomers] = useState([])
  const [auditLogs, setAuditLogs] = useState([])
  const [invoices, setInvoices] = useState([])
  const [invoiceFilters, setInvoiceFilters] = useState({ orderId: '', invoiceNumber: '', customerId: '' })
  const [invoicesLoading, setInvoicesLoading] = useState(false)
  const [invoiceBusyId, setInvoiceBusyId] = useState(null)
  const [returnsList, setReturnsList] = useState([])
  const [returnBusyId, setReturnBusyId] = useState(null)
  const [bulkRules, setBulkRules] = useState([])
  const [bulkForm, setBulkForm] = useState({
    name: '',
    productId: '',
    categoryId: '',
    minQuantity: '5',
    maxQuantity: '',
    discountType: 'PERCENTAGE',
    discountValue: '10',
    priority: '5',
  })

  const [productForm, setProductForm] = useState({
    id: null,
    sku: '',
    brand: '',
    name: '',
    description: '',
    price: '',
    discountPrice: '',
    availableQuantity: '10',
    lowStockThreshold: '10',
    categoryId: '',
    subcategoryId: '',
    imageUrl: '',
    specifications: '',
    featured: false,
  })
  const [genDescLoading, setGenDescLoading] = useState(false)
  const [catalogFilter, setCatalogFilter] = useState('')
  const [imageIssuesOnly, setImageIssuesOnly] = useState(false)
  const [adminProdPage, setAdminProdPage] = useState(0)
  const [stockQuickFilter, setStockQuickFilter] = useState('all')
  const [adjustingStockId, setAdjustingStockId] = useState(null)
  const [failedImageLogs, setFailedImageLogs] = useState(() => getFailedImageLogs())
  const [probingImages, setProbingImages] = useState(false)
  const [catForm, setCatForm] = useState({ id: null, name: '', description: '', parentId: '' })
  const [couponForm, setCouponForm] = useState({
    code: '',
    discountType: 'PERCENTAGE',
    discountValue: '10',
    minOrderAmount: '0',
    maxDiscount: '',
    usageLimit: '',
  })

  const loadTabData = useCallback(async () => {
    setLoading(true)
    try {
      const [anal, sum, prod, cat, ord, pay, cpn, rev, cust, audit, inv, ret, bulk] = await Promise.all([
        api.getAdminAnalytics().catch(() => null),
        api.aiAdminSummary().catch(() => null),
        api.getProducts({ includeInactive: true }).catch(() => []),
        api.getCategories().catch(() => []),
        api.getOrders().catch(() => []),
        api.getPayments().catch(() => []),
        api.getCoupons().catch(() => []),
        api.getAdminReviews().catch(() => []),
        api.getCustomers().catch(() => []),
        api.getAuditLogs().catch(() => []),
        api.getAdminInvoices().catch(() => []),
        typeof api.getAdminReturns === 'function' ? api.getAdminReturns().catch(() => []) : Promise.resolve([]),
        typeof api.getAdminBulkPricingRules === 'function' ? api.getAdminBulkPricingRules().catch(() => []) : Promise.resolve([]),
      ])
      setAnalytics(anal)
      setAiSummary(sum)
      const prodList = Array.isArray(prod) ? prod : (prod?.content || [])
      setProducts(prodList)
      const catList = Array.isArray(cat) ? cat : []
      setCategories(catList)
      if (catList.length > 0 && !productForm.categoryId) {
        const firstTop = catList.find((c) => !c.parentId) || catList[0]
        setProductForm((f) => ({ ...f, categoryId: String(firstTop.id) }))
      }
      setOrders(Array.isArray(ord) ? ord : [])
      setPayments(Array.isArray(pay) ? pay : [])
      setCoupons(Array.isArray(cpn) ? cpn : [])
      setReviews(Array.isArray(rev) ? rev : [])
      setCustomers(Array.isArray(cust) ? cust : [])
      setAuditLogs(Array.isArray(audit) ? audit : [])
      setInvoices(Array.isArray(inv) ? inv : [])
      setReturnsList(Array.isArray(ret) ? ret : [])
      setBulkRules(Array.isArray(bulk) ? bulk : [])
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadTabData()
  }, [loadTabData])

  async function recordAdminAudit(action, entityType, entityId, afterSummary) {
    try {
      await api.recordAuditLog({ action, entityType, entityId: String(entityId), afterSummary })
    } catch {
      // non-blocking audit
    }
  }

  async function handleSaveProduct(e) {
    e.preventDefault()
    try {
      const payload = {
        sku: productForm.sku.trim() || undefined,
        brand: productForm.brand.trim() || undefined,
        name: productForm.name.trim(),
        description: productForm.description.trim(),
        price: Number(productForm.price),
        discountPrice: productForm.discountPrice !== '' ? Number(productForm.discountPrice) : undefined,
        availableQuantity: Number(productForm.availableQuantity),
        lowStockThreshold: Number(productForm.lowStockThreshold || 10),
        categoryId: Number(productForm.categoryId),
        subcategoryId: productForm.subcategoryId ? Number(productForm.subcategoryId) : undefined,
        imageUrl: productForm.imageUrl.trim() || undefined,
        specifications: productForm.specifications.trim() || undefined,
        featured: Boolean(productForm.featured),
        active: true,
      }
      if (productForm.id) {
        await api.updateProduct(productForm.id, payload)
        await recordAdminAudit('UPDATE_PRODUCT', 'PRODUCT', productForm.id, payload.name)
        notify('Product updated')
      } else {
        const newId = await api.createProduct(payload)
        await recordAdminAudit('CREATE_PRODUCT', 'PRODUCT', newId, payload.name)
        notify('Product created')
      }
      setProductForm((f) => ({
        ...f,
        id: null,
        sku: '',
        brand: '',
        name: '',
        description: '',
        price: '',
        discountPrice: '',
        availableQuantity: '10',
        subcategoryId: '',
        imageUrl: '',
        specifications: '',
        featured: false,
      }))
      await Promise.all([loadTabData(), refreshProducts({ silent: true })])
    } catch (err) {
      notify(err.message || 'Product save failed', 'error')
    }
  }

  async function handleQuickStockAdjust(p, delta) {
    const nextQty = Math.max(0, Number(p.availableQuantity || 0) + delta)
    setAdjustingStockId(p.id)
    try {
      const payload = {
        sku: p.sku || undefined,
        brand: p.brand || undefined,
        name: p.name,
        description: p.description || `${p.name} stock updated via Admin quick adjust.`,
        price: Number(p.price),
        discountPrice: p.discountPrice ? Number(p.discountPrice) : undefined,
        availableQuantity: nextQty,
        lowStockThreshold: Number(p.lowStockThreshold ?? 10),
        categoryId: Number(p.categoryId),
        subcategoryId: p.subcategoryId ? Number(p.subcategoryId) : undefined,
        imageUrl: p.imageUrl || undefined,
        specifications: p.specifications || undefined,
        featured: Boolean(p.featured),
        active: p.active !== false,
      }
      await api.updateProduct(p.id, payload)
      await recordAdminAudit('QUICK_STOCK_ADJUST', 'PRODUCT', p.id, `${p.sku}: ${p.availableQuantity} -> ${nextQty}`)
      setProducts((prev) => prev.map((x) => (x.id === p.id ? { ...x, availableQuantity: nextQty, lowStock: nextQty <= Number(x.lowStockThreshold ?? 10) } : x)))
      refreshProducts({ silent: true })
      notify(`Stock updated for ${p.sku}: ${nextQty} units`)
    } catch (err) {
      notify(err.message || 'Stock update failed', 'error')
    } finally {
      setAdjustingStockId(null)
    }
  }

  async function handleProbeProductImages() {
    if (probingImages) return
    setProbingImages(true)
    clearFailedImageLogs()
    let broken = 0
    try {
      const targets = products.filter((p) => p.active !== false)
      for (const prod of targets) {
        const src = (prod.imageUrl || '').trim()
        if (!src) {
          recordImageFailure(prod, '(missing imageUrl)')
          broken += 1
          continue
        }
        // Validate each configured product image URL via fetch HEAD/GET cleanly
        try {
          const res = await fetch(src, { method: 'GET' })
          const ctype = res.headers.get('content-type') || ''
          if (!res.ok || (!ctype.startsWith('image/') && !src.toLowerCase().endsWith('.svg'))) {
            recordImageFailure(prod, `${src} (HTTP ${res.status})`)
            broken += 1
          }
        } catch {
          recordImageFailure(prod, src)
          broken += 1
        }
      }
      setFailedImageLogs(getFailedImageLogs())
      notify(
        broken === 0
          ? `Image QA passed: all ${targets.length} active product images loaded cleanly`
          : `Image QA detected ${broken} issue(s) needing attention`,
        broken === 0 ? 'success' : 'error'
      )
    } finally {
      setProbingImages(false)
    }
  }

  async function handleGenerateAiDescription() {
    if (!productForm.name.trim()) {
      notify('Enter a product name first.', 'info')
      return
    }
    setGenDescLoading(true)
    try {
      const selectedCat = categories.find((c) => String(c.id) === String(productForm.categoryId))
      const resp = await api.aiGenerateDescription({
        name: productForm.name.trim(),
        category: selectedCat?.name || 'Workspace Gear',
        price: productForm.price ? Number(productForm.price) : undefined,
        existingDescription: productForm.description.trim() || undefined,
      })
      const bullets = (resp.bulletHighlights || []).map((b) => `• ${b}`).join('\n')
      setProductForm((f) => ({
        ...f,
        description: `${resp.generatedDescription}${bullets ? '\n' + bullets : ''}`,
      }))
      notify(`AI description drafted (${resp.mode} mode)`)
    } catch (err) {
      notify(err.message || 'AI description generation failed', 'error')
    } finally {
      setGenDescLoading(false)
    }
  }

  async function handleToggleProductActive(prod) {
    try {
      if (prod.active) {
        await api.deleteProduct(prod.id)
        await recordAdminAudit('DEACTIVATE_PRODUCT', 'PRODUCT', prod.id, prod.name)
        notify(`Deactivated ${prod.name}`, 'info')
      } else {
        await api.restoreProduct(prod.id)
        await recordAdminAudit('RESTORE_PRODUCT', 'PRODUCT', prod.id, prod.name)
        notify(`Restored ${prod.name}`)
      }
      await Promise.all([loadTabData(), refreshProducts({ silent: true })])
    } catch (err) {
      notify(err.message || 'Action failed', 'error')
    }
  }

  async function handleSaveCategory(e) {
    e.preventDefault()
    try {
      const payload = {
        name: catForm.name.trim(),
        description: catForm.description.trim(),
        parentId: catForm.parentId ? Number(catForm.parentId) : null,
      }
      if (catForm.id) {
        const updated = await api.updateCategory(catForm.id, payload)
        await recordAdminAudit('UPDATE_CATEGORY', 'CATEGORY', updated.id, updated.name)
        notify(`Category "${updated.name}" updated`)
      } else {
        const created = await api.createCategory(payload)
        await recordAdminAudit('CREATE_CATEGORY', 'CATEGORY', created.id, created.name)
        notify(`Category "${created.name}" created`)
      }
      setCatForm({ id: null, name: '', description: '', parentId: '' })
      await Promise.all([loadTabData(), refreshCategories()])
    } catch (err) {
      notify(err.message || 'Category save failed', 'error')
    }
  }

  async function handleDeleteCategory(cat) {
    try {
      await api.deleteCategory(cat.id)
      await recordAdminAudit('DELETE_CATEGORY', 'CATEGORY', cat.id, cat.name)
      notify(`Deleted category "${cat.name}"`, 'info')
      await Promise.all([loadTabData(), refreshCategories()])
    } catch (err) {
      notify(err.message || 'Cannot delete category', 'error')
    }
  }

  async function handleOrderStatus(orderId, status) {
    try {
      await api.updateOrderStatus(orderId, status, 'Updated from Admin console')
      notify(`Order #${orderId} updated to ${status}`)
      await Promise.all([loadTabData(), refreshProducts({ silent: true })])
    } catch (err) {
      notify(err.message || 'Invalid order status transition', 'error')
    }
  }

  async function handleRefundPayment(paymentId) {
    try {
      const updated = await api.refundPayment(paymentId, 'Refunded via V DigitaL SpacE Admin Console')
      await recordAdminAudit('REFUND_PAYMENT', 'PAYMENT', paymentId, 'Refund status -> ' + (updated?.status || 'UPDATED') + (updated?.refundId ? ' (' + updated.refundId + ')' : ''))
      const statusLabel = updated?.status === 'REFUNDED'
        ? 'Refunded'
        : updated?.status === 'REFUND_PROCESSING'
          ? 'Refund Processing'
          : updated?.status === 'REFUND_PENDING'
            ? 'Refund Pending'
            : updated?.status || 'Updated'
      notify(`Payment #${paymentId}: ${statusLabel}${updated?.refundId ? ` (${updated.refundId})` : ''}`)
      await loadTabData()
    } catch (err) {
      notify(err.message || 'Refund failed', 'error')
      await loadTabData()
    }
  }

  async function handleCreateCoupon(e) {
    e.preventDefault()
    try {
      const created = await api.createCoupon({
        code: couponForm.code.trim().toUpperCase(),
        discountType: couponForm.discountType,
        discountValue: Number(couponForm.discountValue),
        minOrderAmount: Number(couponForm.minOrderAmount || 0),
        maxDiscount: couponForm.maxDiscount ? Number(couponForm.maxDiscount) : undefined,
        usageLimit: couponForm.usageLimit ? Number(couponForm.usageLimit) : undefined,
        active: true,
      })
      await recordAdminAudit('CREATE_COUPON', 'COUPON', created.id, created.code)
      setCouponForm({
        code: '',
        discountType: 'PERCENTAGE',
        discountValue: '10',
        minOrderAmount: '0',
        maxDiscount: '',
        usageLimit: '',
      })
      notify(`Coupon ${created.code} created`)
      await loadTabData()
    } catch (err) {
      notify(err.message || 'Failed to create coupon', 'error')
    }
  }

  async function handleModerateReview(reviewId, status) {
    try {
      await api.moderateReview(reviewId, status)
      await recordAdminAudit('MODERATE_REVIEW', 'REVIEW', reviewId, status)
      notify(`Review #${reviewId} marked ${status}`)
      await loadTabData()
    } catch (err) {
      notify(err.message || 'Moderation failed', 'error')
    }
  }

  async function handleExport(kind) {
    try {
      await api.downloadExportCsv(kind)
      await recordAdminAudit('EXPORT_CSV', 'REPORT', kind, `Exported ${kind}.csv`)
      notify(`Downloaded ${kind} CSV`)
    } catch (err) {
      notify(err.message || 'CSV export failed', 'error')
    }
  }

  async function handleSearchInvoices(e, overrideFilters) {
    if (e) e.preventDefault()
    const filters = overrideFilters ?? invoiceFilters
    setInvoicesLoading(true)
    try {
      const list = await api.getAdminInvoices({
        orderId: filters.orderId.trim() || undefined,
        invoiceNumber: filters.invoiceNumber.trim() || undefined,
        customerId: filters.customerId.trim() || undefined,
      })
      setInvoices(Array.isArray(list) ? list : [])
    } catch (err) {
      notify(err.message || 'Failed to search invoices', 'error')
    } finally {
      setInvoicesLoading(false)
    }
  }

  async function handleAdminGenerateOrDownloadInvoice(orderId) {
    setInvoiceBusyId(`ord-${orderId}`)
    try {
      const inv = await api.generateInvoice(orderId)
      await api.downloadInvoicePdf(inv.id, inv.invoiceNumber)
      notify(`Downloaded GST Invoice ${inv.invoiceNumber}`)
      await loadTabData()
    } catch (err) {
      notify(err.message || 'Invoice unavailable for this order', 'error')
    } finally {
      setInvoiceBusyId(null)
    }
  }

  async function handleAdminDownloadInvoicePdf(inv) {
    setInvoiceBusyId(`inv-${inv.id}`)
    try {
      await api.downloadInvoicePdf(inv.id, inv.invoiceNumber)
      notify(`Downloaded ${inv.invoiceNumber}.pdf`)
    } catch (err) {
      notify(err.message || 'Invoice PDF download failed', 'error')
    } finally {
      setInvoiceBusyId(null)
    }
  }

  async function handleAdminDownloadCreditNotePdf(cn) {
    setInvoiceBusyId(`cn-${cn.id}`)
    try {
      await api.downloadCreditNotePdf(cn.id, cn.creditNoteNumber)
      notify(`Downloaded ${cn.creditNoteNumber}.pdf`)
    } catch (err) {
      notify(err.message || 'Credit note PDF download failed', 'error')
    } finally {
      setInvoiceBusyId(null)
    }
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 sm:py-10 lg:px-8 animate-fade-in">
      <div className="mb-7 flex flex-wrap items-center justify-between gap-4">
        <div>
          <span className="text-xs font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
            Admin Operations Console
          </span>
          <h1 className="mt-1 font-display text-2xl sm:text-3xl font-bold text-slate-900 dark:text-white">
            V DigitaL SpacE Command Center
          </h1>
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => handleExport('orders')}
            className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" />
            Orders CSV
          </button>
          <button
            type="button"
            onClick={() => handleExport('inventory')}
            className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" />
            Inventory CSV
          </button>
          <button
            type="button"
            onClick={loadTabData}
            className="inline-flex items-center gap-1.5 rounded-full bg-slate-900 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Sync
          </button>
        </div>
      </div>

      <div className="mb-8 flex gap-2 overflow-x-auto pb-2">
        {TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            onClick={() => setTab(t.id)}
            className={`inline-flex shrink-0 items-center gap-1.5 rounded-full px-4 py-2 text-xs font-semibold transition cursor-pointer ${
              tab === t.id
                ? 'bg-slate-900 text-white dark:bg-blue-600'
                : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300'
            }`}
          >
            <t.icon className="h-3.5 w-3.5" />
            {t.label}
          </button>
        ))}
      </div>

      {tab === 'overview' && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-4 sm:gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {[
              { label: 'Net Revenue', val: formatCurrency(analytics?.totalRevenue ?? 0) },
              { label: 'Total Orders', val: analytics?.totalOrders ?? 0 },
              { label: 'Average Order Value', val: formatCurrency(analytics?.averageOrderValue ?? 0) },
              { label: 'Low Stock Alerts', val: `${analytics?.lowStockCount ?? 0} SKUs (${analytics?.totalCustomers ?? 0} users)` },
            ].map((kpi) => (
              <div
                key={kpi.label}
                className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 dark:border-slate-800 dark:bg-slate-900"
              >
                <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  {kpi.label}
                </p>
                <p className="mt-2 font-display text-2xl font-extrabold text-slate-900 dark:text-white tabular-nums">
                  {kpi.val}
                </p>
              </div>
            ))}
          </div>

          {aiSummary && (
            <div className="rounded-2xl border border-blue-200 bg-blue-50/50 p-5 dark:border-blue-900 dark:bg-blue-950/30">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2 font-display text-sm font-bold text-slate-900 dark:text-white">
                  <Sparkles className="h-4 w-4 text-blue-600 dark:text-blue-400" />
                  AI Sales &amp; Inventory Summary
                </div>
                <span className="rounded-full bg-white px-2.5 py-0.5 text-[11px] font-semibold text-blue-700 dark:bg-slate-900 dark:text-blue-300">
                  Mode: {aiSummary.mode}
                </span>
              </div>
              <p className="mt-2 text-sm leading-relaxed text-slate-700 dark:text-slate-200">
                {aiSummary.summary}
              </p>
            </div>
          )}

          <div className="grid gap-6 lg:grid-cols-2">
            <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 dark:border-slate-800 dark:bg-slate-900">
              <h2 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                Revenue Trend by Date
              </h2>
              <div className="mt-4 h-64 w-full min-w-0">
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={analytics?.revenueByDate || []}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#cbd5e1" opacity={0.35} />
                    <XAxis dataKey="date" tick={{ fontSize: 11 }} />
                    <YAxis tick={{ fontSize: 11 }} />
                    <Tooltip />
                    <Area type="monotone" dataKey="revenue" stroke="#2563eb" fill="#3b82f6" fillOpacity={0.2} />
                  </AreaChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 dark:border-slate-800 dark:bg-slate-900">
              <h2 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                Orders by Status &amp; Top Products
              </h2>
              <div className="mt-4 h-64 w-full min-w-0">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={analytics?.ordersByStatus || []}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#cbd5e1" opacity={0.35} />
                    <XAxis dataKey="status" tick={{ fontSize: 10 }} />
                    <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
                    <Tooltip />
                    <Bar dataKey="count" fill="#2563eb" radius={[6, 6, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          </div>
        </div>
      )}

      {tab === 'catalog' && (
        <div className="space-y-8">
          <div className="grid gap-6 lg:grid-cols-12">
            <form
              onSubmit={handleSaveProduct}
              className="lg:col-span-7 rounded-2xl border border-slate-200 bg-white p-5 space-y-3 dark:border-slate-800 dark:bg-slate-900"
            >
              <div className="flex items-center justify-between">
                <h2 className="font-display text-base font-bold text-slate-900 dark:text-white">
                  {productForm.id ? `Edit Product #${productForm.id}` : 'Add New Product'}
                </h2>
                <button
                  type="button"
                  onClick={handleGenerateAiDescription}
                  disabled={genDescLoading}
                  className="inline-flex items-center gap-1.5 rounded-full bg-blue-50 px-3 py-1.5 text-xs font-semibold text-blue-700 hover:bg-blue-100 dark:bg-blue-950/60 dark:text-blue-300 cursor-pointer"
                >
                  <Sparkles className="h-3.5 w-3.5" />
                  {genDescLoading ? 'Drafting...' : 'AI Generate Description'}
                </button>
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-4">
                <input
                  type="text"
                  required
                  placeholder="Product name"
                  value={productForm.name}
                  onChange={(e) => setProductForm((f) => ({ ...f, name: e.target.value }))}
                  className="sm:col-span-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <input
                  type="text"
                  placeholder="Brand (e.g. Lenovo)"
                  value={productForm.brand}
                  onChange={(e) => setProductForm((f) => ({ ...f, brand: e.target.value }))}
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <input
                  type="text"
                  placeholder="SKU (optional)"
                  value={productForm.sku}
                  onChange={(e) => setProductForm((f) => ({ ...f, sku: e.target.value }))}
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
              </div>

              <input
                type="text"
                placeholder="Image URL (e.g. /images/laptops.svg)"
                value={productForm.imageUrl}
                onChange={(e) => setProductForm((f) => ({ ...f, imageUrl: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />

              <textarea
                required
                rows={3}
                placeholder="Description"
                value={productForm.description}
                onChange={(e) => setProductForm((f) => ({ ...f, description: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />

              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                <input
                  type="number"
                  required
                  step="0.01"
                  min="0.01"
                  placeholder="Price (INR ₹)"
                  value={productForm.price}
                  onChange={(e) => setProductForm((f) => ({ ...f, price: e.target.value }))}
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <input
                  type="number"
                  step="0.01"
                  min="0.01"
                  placeholder="Discount ₹ (optional)"
                  value={productForm.discountPrice}
                  onChange={(e) => setProductForm((f) => ({ ...f, discountPrice: e.target.value }))}
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <input
                  type="number"
                  required
                  min="0"
                  placeholder="Stock Qty"
                  value={productForm.availableQuantity}
                  onChange={(e) => setProductForm((f) => ({ ...f, availableQuantity: e.target.value }))}
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <input
                  type="number"
                  min="0"
                  placeholder="Low Threshold"
                  value={productForm.lowStockThreshold}
                  onChange={(e) => setProductForm((f) => ({ ...f, lowStockThreshold: e.target.value }))}
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                <select
                  required
                  value={productForm.categoryId}
                  onChange={(e) => setProductForm((f) => ({ ...f, categoryId: e.target.value, subcategoryId: '' }))}
                  aria-label="Product category"
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                >
                  {categories
                    .filter((c) => !c.parentId || String(c.id) === String(productForm.categoryId))
                    .map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name}
                      </option>
                    ))}
                </select>
                <select
                  value={productForm.subcategoryId}
                  onChange={(e) => setProductForm((f) => ({ ...f, subcategoryId: e.target.value }))}
                  aria-label="Product subcategory"
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                >
                  <option value="">Subcategory (Optional)</option>
                  {categories
                    .filter((c) => c.parentId && (!productForm.categoryId || String(c.parentId) === String(productForm.categoryId)))
                    .map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name}
                      </option>
                    ))}
                </select>
                <label className="flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-semibold text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={Boolean(productForm.featured)}
                    onChange={(e) => setProductForm((f) => ({ ...f, featured: e.target.checked }))}
                    className="h-4 w-4 rounded accent-blue-600"
                  />
                  Featured Storefront Product
                </label>
              </div>

              <textarea
                rows={2}
                placeholder='Specifications JSON (optional), e.g. {"Processor":"Core Ultra 7","Memory":"16GB LPDDR5X"}'
                value={productForm.specifications}
                onChange={(e) => setProductForm((f) => ({ ...f, specifications: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-mono dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />

              <div className="flex gap-2">
                <button
                  type="submit"
                  className="inline-flex items-center gap-1.5 rounded-full bg-slate-900 px-5 py-2 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
                >
                  <Plus className="h-3.5 w-3.5" />
                  {productForm.id ? 'Update Product' : 'Create Product'}
                </button>
                {productForm.id && (
                  <button
                    type="button"
                    onClick={() =>
                      setProductForm((f) => ({
                        ...f,
                        id: null,
                        sku: '',
                        brand: '',
                        name: '',
                        description: '',
                        price: '',
                        discountPrice: '',
                        subcategoryId: '',
                        imageUrl: '',
                        specifications: '',
                        featured: false,
                      }))
                    }
                    className="rounded-full border border-slate-200 px-4 py-2 text-xs font-semibold dark:border-slate-700 dark:text-slate-300 cursor-pointer"
                  >
                    Cancel Edit
                  </button>
                )}
              </div>
            </form>

            <div className="lg:col-span-5 rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900">
              <h2 className="font-display text-base font-bold text-slate-900 dark:text-white">
                Categories &amp; Subcategories ({categories.length})
              </h2>
              <form onSubmit={handleSaveCategory} className="mt-3 flex flex-wrap gap-2">
                <input
                  type="text"
                  required
                  placeholder="Name"
                  value={catForm.name}
                  onChange={(e) => setCatForm((f) => ({ ...f, name: e.target.value }))}
                  className="flex-1 min-w-[110px] rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <select
                  value={catForm.parentId}
                  onChange={(e) => setCatForm((f) => ({ ...f, parentId: e.target.value }))}
                  aria-label="Parent category"
                  className="rounded-xl border border-slate-200 bg-slate-50 px-2.5 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                >
                  <option value="">Top-Level Category</option>
                  {categories
                    .filter((c) => !c.parentId && c.id !== catForm.id)
                    .map((c) => (
                      <option key={c.id} value={c.id}>
                        Under: {c.name}
                      </option>
                    ))}
                </select>
                <input
                  type="text"
                  required
                  placeholder="Description"
                  value={catForm.description}
                  onChange={(e) => setCatForm((f) => ({ ...f, description: e.target.value }))}
                  className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <button
                  type="submit"
                  className="rounded-xl bg-slate-900 px-3.5 py-2 text-xs font-semibold text-white dark:bg-blue-600 cursor-pointer"
                >
                  {catForm.id ? 'Save' : 'Add'}
                </button>
                {catForm.id && (
                  <button
                    type="button"
                    onClick={() => setCatForm({ id: null, name: '', description: '', parentId: '' })}
                    className="rounded-xl border border-slate-200 px-3 py-2 text-xs font-semibold dark:border-slate-700 dark:text-slate-300 cursor-pointer"
                  >
                    Cancel
                  </button>
                )}
              </form>
              <div className="mt-4 max-h-60 space-y-2 overflow-y-auto">
                {categories.map((c) => (
                  <div
                    key={c.id}
                    className="flex items-center justify-between gap-2 rounded-xl border border-slate-100 px-3 py-2 text-xs dark:border-slate-800"
                  >
                    <div className="min-w-0">
                      {c.parentName && (
                        <span className="mr-1.5 rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-medium text-slate-500 dark:bg-slate-800 dark:text-slate-400">
                          {c.parentName} ›
                        </span>
                      )}
                      <span className="font-bold text-slate-900 dark:text-white">{c.name}</span>
                      <span className="ml-2 text-slate-500">({c.productCount ?? 0} items)</span>
                    </div>
                    <div className="flex shrink-0 items-center gap-2">
                      <button
                        type="button"
                        onClick={() =>
                          setCatForm({
                            id: c.id,
                            name: c.name,
                            description: c.description || '',
                            parentId: c.parentId ? String(c.parentId) : '',
                          })
                        }
                        className="font-semibold text-blue-600 hover:underline dark:text-blue-400 cursor-pointer"
                      >
                        Edit
                      </button>
                      {Number(c.productCount ?? 0) === 0 && !categories.some((sub) => sub.parentId === c.id) && (
                        <button
                          type="button"
                          onClick={() => handleDeleteCategory(c)}
                          className="font-semibold text-rose-600 hover:underline cursor-pointer"
                        >
                          Delete
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>

          <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
            {(() => {
              const qa = summarizeImageQa(products, failedImageLogs)
              return (
                <div className="border-b border-slate-100 bg-slate-50/70 px-4 py-3 dark:border-slate-800 dark:bg-slate-800/40">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-2 text-[11px]">
                      <span className="font-bold uppercase tracking-wider text-slate-600 dark:text-slate-300">
                        Image QA Coverage:
                      </span>
                      <span className="rounded-full bg-emerald-50 px-2.5 py-0.5 font-semibold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                        {qa.withImagesCount}/{qa.totalActive} with URL
                      </span>
                      <span className={`rounded-full px-2.5 py-0.5 font-semibold ${qa.missing.length > 0 ? 'bg-rose-50 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300'}`}>
                        Missing: {qa.missing.length}
                      </span>
                      <span className={`rounded-full px-2.5 py-0.5 font-semibold ${qa.placeholders.length > 0 ? 'bg-amber-50 text-amber-800 dark:bg-amber-950/60 dark:text-amber-300' : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300'}`}>
                        Placeholders (.svg): {qa.placeholders.length}
                      </span>
                      <span className={`rounded-full px-2.5 py-0.5 font-semibold ${qa.duplicates.length > 0 ? 'bg-amber-50 text-amber-800 dark:bg-amber-950/60 dark:text-amber-300' : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300'}`}>
                        Shared/Duplicate URLs: {qa.duplicates.length}
                      </span>
                      <span className={`rounded-full px-2.5 py-0.5 font-semibold ${failedImageLogs.length > 0 ? 'bg-rose-50 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300'}`}>
                        Failed Load Log: {failedImageLogs.length}
                      </span>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        type="button"
                        onClick={() => setImageIssuesOnly((v) => !v)}
                        className={`rounded-full px-3 py-1 text-[11px] font-semibold transition cursor-pointer ${
                          imageIssuesOnly
                            ? 'bg-amber-600 text-white'
                            : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200'
                        }`}
                      >
                        {imageIssuesOnly ? 'Showing Image Issues Only' : `Filter Needs Image QA (${qa.issueIds.size})`}
                      </button>
                      <button
                        type="button"
                        disabled={probingImages}
                        onClick={handleProbeProductImages}
                        className="rounded-full bg-slate-900 px-3 py-1 text-[11px] font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
                      >
                        {probingImages ? 'Probing Images...' : 'Probe Image URLs'}
                      </button>
                      {failedImageLogs.length > 0 && (
                        <button
                          type="button"
                          onClick={() => {
                            clearFailedImageLogs()
                            setFailedImageLogs([])
                          }}
                          className="rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-600 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300 cursor-pointer"
                        >
                          Clear Fail Log
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              )
            })()}
            {(() => {
              const activeProds = products.filter((p) => p.active !== false)
              const totalUnitsAll = activeProds.reduce((s, p) => s + Number(p.availableQuantity || 0), 0)
              const lowCount = activeProds.filter((p) => Number(p.availableQuantity) > 0 && Number(p.availableQuantity) <= Number(p.lowStockThreshold ?? 10)).length
              const oosCount = activeProds.filter((p) => Number(p.availableQuantity) <= 0).length
              const invValue = activeProds.reduce((s, p) => s + getEffectivePrice(p) * Number(p.availableQuantity || 0), 0)
              const unitsByCat = {}
              activeProds.forEach((p) => {
                const c = p.categoryName || 'Other'
                unitsByCat[c] = (unitsByCat[c] || 0) + Number(p.availableQuantity || 0)
              })
              const topCatBars = Object.entries(unitsByCat).sort((a, b) => b[1] - a[1]).slice(0, 6)
              const maxBarUnits = topCatBars[0]?.[1] || 1
              return (
                <div className="border-b border-slate-100 bg-slate-50/70 p-4 dark:border-slate-800 dark:bg-slate-900/50">
                  <div className="grid grid-cols-2 gap-3 lg:grid-cols-5">
                    <div className="rounded-xl border border-slate-200 bg-white p-3 dark:border-slate-700 dark:bg-slate-900">
                      <p className="text-[10px] font-bold uppercase text-slate-400">Active SKUs</p>
                      <p className="mt-1 font-display text-lg font-extrabold text-slate-900 dark:text-white tabular-nums">{activeProds.length}</p>
                    </div>
                    <div className="rounded-xl border border-slate-200 bg-white p-3 dark:border-slate-700 dark:bg-slate-900">
                      <p className="text-[10px] font-bold uppercase text-slate-400">Total Units</p>
                      <p className="mt-1 font-display text-lg font-extrabold text-emerald-700 dark:text-emerald-400 tabular-nums">{totalUnitsAll.toLocaleString('en-IN')}</p>
                    </div>
                    <div className="rounded-xl border border-amber-200 bg-amber-50/60 p-3 dark:border-amber-900/50 dark:bg-amber-950/30">
                      <p className="text-[10px] font-bold uppercase text-amber-700 dark:text-amber-300">Low Stock</p>
                      <p className="mt-1 font-display text-lg font-extrabold text-amber-800 dark:text-amber-200 tabular-nums">{lowCount}</p>
                    </div>
                    <div className="rounded-xl border border-rose-200 bg-rose-50/60 p-3 dark:border-rose-900/50 dark:bg-rose-950/30">
                      <p className="text-[10px] font-bold uppercase text-rose-700 dark:text-rose-300">Out of Stock</p>
                      <p className="mt-1 font-display text-lg font-extrabold text-rose-800 dark:text-rose-200 tabular-nums">{oosCount}</p>
                    </div>
                    <div className="rounded-xl border border-blue-200 bg-blue-50/60 p-3 dark:border-blue-900/50 dark:bg-blue-950/30 col-span-2 lg:col-span-1">
                      <p className="text-[10px] font-bold uppercase text-blue-700 dark:text-blue-300">Est. Stock Value</p>
                      <p className="mt-1 font-display text-base font-extrabold text-blue-900 dark:text-blue-200 tabular-nums truncate">{formatCurrency(invValue)}</p>
                    </div>
                  </div>
                  {topCatBars.length > 0 && (
                    <div className="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                      {topCatBars.map(([catName, units]) => (
                        <div key={catName} className="rounded-lg bg-white px-3 py-2 text-[11px] dark:bg-slate-900">
                          <div className="flex justify-between font-semibold text-slate-700 dark:text-slate-300">
                            <span className="truncate pr-2">{catName}</span>
                            <span className="tabular-nums text-slate-500">{units.toLocaleString('en-IN')}</span>
                          </div>
                          <div className="mt-1 h-1.5 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-slate-800">
                            <div className="h-full rounded-full bg-blue-600 dark:bg-blue-400" style={{ width: `${Math.round((units / maxBarUnits) * 100)}%` }} />
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )
            })()}
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-4 py-3 dark:border-slate-800">
              <div className="flex flex-wrap items-center gap-2">
                <span className="text-xs font-bold text-slate-700 dark:text-slate-200">
                  Catalog Inventory ({products.length} total SKUs)
                </span>
                {[
                  { id: 'all', label: 'All' },
                  { id: 'low', label: 'Low Stock' },
                  { id: 'oos', label: 'Out of Stock' },
                  { id: 'vds', label: 'New V7 (VDS-*)' },
                  { id: 'featured', label: 'Featured' },
                ].map((chip) => (
                  <button
                    key={chip.id}
                    type="button"
                    onClick={() => {
                      setStockQuickFilter(chip.id)
                      setAdminProdPage(0)
                    }}
                    className={`rounded-full px-2.5 py-1 text-[11px] font-semibold transition cursor-pointer ${
                      stockQuickFilter === chip.id
                        ? 'bg-slate-900 text-white dark:bg-blue-600'
                        : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300'
                    }`}
                  >
                    {chip.label}
                  </button>
                ))}
              </div>
              <input
                type="text"
                placeholder="Filter products by name, brand, SKU, or category..."
                value={catalogFilter}
                onChange={(e) => {
                  setCatalogFilter(e.target.value)
                  setAdminProdPage(0)
                }}
                className="w-full max-w-xs rounded-xl border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
            {(() => {
              const ADMIN_PAGE_SIZE = 50
              const issueIds = summarizeImageQa(products, failedImageLogs).issueIds
              const filteredProds = products.filter((p) => {
                if (imageIssuesOnly && !issueIds.has(p.id)) return false
                if (stockQuickFilter === 'low' && !(Number(p.availableQuantity) > 0 && Number(p.availableQuantity) <= Number(p.lowStockThreshold ?? 10))) return false
                if (stockQuickFilter === 'oos' && Number(p.availableQuantity) > 0) return false
                if (stockQuickFilter === 'vds' && !String(p.sku || '').toUpperCase().startsWith('VDS-')) return false
                if (stockQuickFilter === 'featured' && !p.featured) return false
                const q = catalogFilter.trim().toLowerCase()
                if (!q) return true
                return (
                  p.name?.toLowerCase().includes(q) ||
                  p.brand?.toLowerCase().includes(q) ||
                  p.sku?.toLowerCase().includes(q) ||
                  p.categoryName?.toLowerCase().includes(q) ||
                  p.subcategoryName?.toLowerCase().includes(q)
                )
              })
              const totalAdminPages = Math.max(1, Math.ceil(filteredProds.length / ADMIN_PAGE_SIZE))
              const safePage = Math.min(adminProdPage, totalAdminPages - 1)
              const pagedProds = filteredProds.slice(safePage * ADMIN_PAGE_SIZE, (safePage + 1) * ADMIN_PAGE_SIZE)
              return (
                <>
                  <table className="w-full min-w-[640px] text-left text-xs">
                    <thead className="border-b border-slate-200 bg-slate-50 text-slate-600 dark:border-slate-800 dark:bg-slate-800/60 dark:text-slate-300">
                      <tr>
                        <th className="px-4 py-3">Image</th>
                        <th className="px-4 py-3">SKU / Brand / Name</th>
                        <th className="px-4 py-3">Category</th>
                        <th className="px-4 py-3">Price</th>
                        <th className="px-4 py-3">Stock</th>
                        <th className="px-4 py-3">Status</th>
                        <th className="px-4 py-3 text-right">Actions</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                      {pagedProds.map((p) => (
                        <tr key={p.id}>
                          <td className="px-4 py-2">
                            <div className="h-10 w-14 overflow-hidden rounded-lg border border-slate-200 bg-[#F4F5F7] p-0.5 dark:border-slate-700 dark:bg-slate-800">
                              <img
                                src={getProductImage(p)}
                                onError={(e) => {
                                  handleProductImageError(e, p, (item) => getCategoryImage(item.subcategoryName || item.categoryName, item.categoryName))
                                  setFailedImageLogs(getFailedImageLogs())
                                }}
                                alt={p.name}
                                className="h-full w-full object-contain"
                              />
                            </div>
                          </td>
                          <td className="px-4 py-3">
                          <span className="font-mono text-[11px] text-slate-400">
                            {p.sku}{p.brand ? ` · ${p.brand}` : ''}
                          </span>
                          <div className="flex items-center gap-1.5 font-semibold text-slate-900 dark:text-white">
                            <span>{p.name}</span>
                            {p.featured && (
                              <span className="rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-bold text-amber-700 dark:text-amber-300">
                                FEATURED
                              </span>
                            )}
                          </div>
                        </td>
                        <td className="px-4 py-3">
                          {p.categoryName}
                          {p.subcategoryName ? <span className="text-slate-400"> › {p.subcategoryName}</span> : ''}
                        </td>
                        <td className="px-4 py-3 tabular-nums font-semibold">
                          {formatCurrency(getEffectivePrice(p))}
                          {getEffectivePrice(p) < Number(p.price) && (
                            <div className="text-[11px] font-normal text-slate-400 line-through">
                              {formatCurrency(p.price)}
                            </div>
                          )}
                        </td>
                        <td className="px-4 py-3 tabular-nums">
                          <div className="font-semibold text-slate-900 dark:text-white">
                            {p.availableQuantity} {p.lowStock && <span className="text-amber-600 font-bold">(LOW)</span>}
                          </div>
                          <div className="mt-1 flex items-center gap-1">
                            {[-1, 5, 10].map((d) => (
                              <button
                                key={d}
                                type="button"
                                disabled={adjustingStockId === p.id || (d < 0 && Number(p.availableQuantity) <= 0)}
                                onClick={() => handleQuickStockAdjust(p, d)}
                                aria-label={`Adjust stock for ${p.sku} by ${d > 0 ? `+${d}` : d}`}
                                className="rounded border border-slate-200 bg-slate-50 px-1.5 py-0.5 text-[10px] font-bold text-slate-600 hover:border-blue-400 hover:text-blue-600 disabled:opacity-35 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 cursor-pointer"
                              >
                                {d > 0 ? `+${d}` : d}
                              </button>
                            ))}
                          </div>
                        </td>
                        <td className="px-4 py-3">
                          <span className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${p.active ? 'bg-emerald-50 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' : 'bg-slate-100 text-slate-500'}`}>
                            {p.active ? 'ACTIVE' : 'INACTIVE'}
                          </span>
                        </td>
                        <td className="px-4 py-3 text-right space-x-2">
                          <button
                            type="button"
                            onClick={() =>
                              setProductForm({
                                id: p.id,
                                sku: p.sku || '',
                                brand: p.brand || '',
                                name: p.name,
                                description: p.description,
                                price: String(p.price),
                                discountPrice: p.discountPrice ? String(p.discountPrice) : '',
                                availableQuantity: String(p.availableQuantity),
                                lowStockThreshold: String(p.lowStockThreshold ?? 10),
                                categoryId: String(p.categoryId || ''),
                                subcategoryId: String(p.subcategoryId || ''),
                                imageUrl: p.imageUrl || '',
                                specifications: p.specifications || '',
                                featured: Boolean(p.featured),
                              })
                            }
                            className="font-semibold text-blue-600 hover:underline dark:text-blue-400 cursor-pointer"
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            onClick={() => handleToggleProductActive(p)}
                            className="font-semibold text-slate-600 hover:text-rose-600 dark:text-slate-300 cursor-pointer"
                          >
                            {p.active ? <Trash2 className="inline h-3.5 w-3.5" /> : <RotateCcw className="inline h-3.5 w-3.5" />}
                          </button>
                        </td>
                      </tr>
                    ))}
                    </tbody>
                  </table>
                  {filteredProds.length > ADMIN_PAGE_SIZE && (
                    <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 px-4 py-3 text-xs dark:border-slate-800">
                      <span className="text-slate-500 dark:text-slate-400">
                        Showing {safePage * ADMIN_PAGE_SIZE + 1}–{Math.min((safePage + 1) * ADMIN_PAGE_SIZE, filteredProds.length)} of {filteredProds.length} SKUs (Page {safePage + 1} of {totalAdminPages})
                      </span>
                      <div className="flex gap-2">
                        <button
                          type="button"
                          disabled={safePage === 0}
                          onClick={() => setAdminProdPage(Math.max(0, safePage - 1))}
                          className="rounded-lg border border-slate-200 px-3 py-1 font-semibold disabled:opacity-40 dark:border-slate-700 cursor-pointer"
                        >
                          Prev
                        </button>
                        <button
                          type="button"
                          disabled={safePage >= totalAdminPages - 1}
                          onClick={() => setAdminProdPage(Math.min(totalAdminPages - 1, safePage + 1))}
                          className="rounded-lg border border-slate-200 px-3 py-1 font-semibold disabled:opacity-40 dark:border-slate-700 cursor-pointer"
                        >
                          Next
                        </button>
                      </div>
                    </div>
                  )}
                </>
              )
            })()}
          </div>
        </div>
      )}

      {tab === 'orders' && (
        <div className="space-y-8">
          <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
            <h2 className="border-b border-slate-100 px-5 py-3.5 font-display text-sm font-bold dark:border-slate-800 dark:text-white">
              All Orders ({orders.length})
            </h2>
            <table className="w-full min-w-[640px] text-left text-xs">
              <thead className="bg-slate-50 text-slate-600 dark:bg-slate-800/60 dark:text-slate-300">
                <tr>
                  <th className="px-4 py-3">Order</th>
                  <th className="px-4 py-3">Customer ID</th>
                  <th className="px-4 py-3">Total</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Update Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {orders.map((o) => {
                  const meta = ORDER_STATUS_META[o.status] || ORDER_STATUS_META.CONFIRMED
                  const rMeta = getRefundStatusMeta(o.refundStatus)
                  const pStatus = getOrderPaymentStatus(o)
                  const pMeta = !rMeta && pStatus !== 'FAILED' ? getOrderPaymentStatusMeta(o) : null
                  return (
                    <tr key={o.id}>
                      <td className="px-4 py-3">
                        <div className="font-bold text-slate-900 dark:text-white">{o.reference}</div>
                        <div className="text-[11px] text-slate-400">{formatDateTime(o.createdDate)}</div>
                        {o.refundId && <div className="font-mono text-[10px] text-slate-500">{o.refundId}</div>}
                        {o.refundError && o.refundStatus === 'REFUND_FAILED' && (
                          <div className="text-[10px] text-rose-600 max-w-xs truncate" title={o.refundError}>{o.refundError}</div>
                        )}
                      </td>
                      <td className="px-4 py-3 font-mono text-[11px]">{o.customerId}</td>
                      <td className="px-4 py-3 font-bold tabular-nums">{formatCurrency(o.totalAmount)}</td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap gap-1">
                          <span className={`rounded-full border px-2 py-0.5 text-[10px] font-bold ${meta.badgeClass}`}>
                            {meta.label}
                          </span>
                          {pMeta && (
                            <span className={`rounded-full border px-2 py-0.5 text-[10px] font-bold ${pMeta.badgeClass}`}>
                              {pMeta.label}
                            </span>
                          )}
                          {rMeta && (
                            <span className={`rounded-full border px-2 py-0.5 text-[10px] font-bold ${rMeta.badgeClass}`}>
                              {rMeta.label}
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="px-4 py-3 text-right space-x-1.5">
                        {o.status === 'CONFIRMED' && (
                          <button
                            type="button"
                            onClick={() => handleOrderStatus(o.id, 'PROCESSING')}
                            className="rounded-lg bg-indigo-50 px-2.5 py-1 font-semibold text-indigo-700 hover:bg-indigo-100 cursor-pointer"
                          >
                            Process
                          </button>
                        )}
                        {(o.status === 'CONFIRMED' || o.status === 'PROCESSING') && (
                          <button
                            type="button"
                            onClick={() => handleOrderStatus(o.id, 'SHIPPED')}
                            className="rounded-lg bg-amber-50 px-2.5 py-1 font-semibold text-amber-800 hover:bg-amber-100 cursor-pointer"
                          >
                            Ship
                          </button>
                        )}
                        {o.status === 'SHIPPED' && (
                          <button
                            type="button"
                            onClick={() => handleOrderStatus(o.id, 'DELIVERED')}
                            className="rounded-lg bg-emerald-50 px-2.5 py-1 font-semibold text-emerald-700 hover:bg-emerald-100 cursor-pointer"
                          >
                            Deliver
                          </button>
                        )}
                        {o.paymentMethod === 'COD' && !o.codCollectedAt && o.status !== 'CANCELLED' && o.status !== 'PAYMENT_FAILED' && (
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                await api.collectCodPayment(o.id)
                                notify(`Recorded COD cash payment for ${o.reference}`)
                                await loadTabData()
                              } catch (err) {
                                notify(err.message || 'Failed to record COD collection', 'error')
                              }
                            }}
                            className="rounded-lg bg-amber-100 px-2.5 py-1 font-semibold text-amber-900 hover:bg-amber-200 cursor-pointer"
                          >
                            Collect COD Cash
                          </button>
                        )}
                        {(o.paymentMethod !== 'COD' || Boolean(o.codCollectedAt)) &&
                          (['CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED'].includes(o.status) ||
                          (o.status === 'CANCELLED' && o.refundStatus === 'REFUNDED' && o.refundId)) && (
                          <button
                            type="button"
                            disabled={invoiceBusyId === `ord-${o.id}`}
                            onClick={() => handleAdminGenerateOrDownloadInvoice(o.id)}
                            className="rounded-lg border border-slate-200 px-2.5 py-1 font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 cursor-pointer"
                          >
                            {invoiceBusyId === `ord-${o.id}` ? 'PDF...' : 'Invoice'}
                          </button>
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>

          <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
            <h2 className="border-b border-slate-100 px-5 py-3.5 font-display text-sm font-bold dark:border-slate-800 dark:text-white">
              Payments Ledger ({payments.length})
            </h2>
            <table className="w-full min-w-[640px] text-left text-xs">
              <thead className="bg-slate-50 text-slate-600 dark:bg-slate-800/60 dark:text-slate-300">
                <tr>
                  <th className="px-4 py-3">Transaction ID</th>
                  <th className="px-4 py-3">Order</th>
                  <th className="px-4 py-3">Amount</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Refund</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {payments.map((pay) => {
                  const badgeMeta = getPaymentDisplayMeta(pay)
                  const canAction = ['SUCCEEDED', 'REFUND_FAILED', 'REFUND_PENDING', 'REFUND_PROCESSING'].includes(pay.status)
                  const btnLabel = pay.status === 'REFUND_FAILED'
                    ? 'Retry Refund'
                    : ['REFUND_PENDING', 'REFUND_PROCESSING'].includes(pay.status)
                      ? 'Check Status'
                      : 'Refund'
                  return (
                    <tr key={pay.id}>
                      <td className="px-4 py-3">
                        <div className="font-mono font-semibold">{pay.transactionId}</div>
                        {pay.status === 'FAILED' && pay.failureReason && (
                          <div className="text-[10px] text-rose-600 max-w-xs truncate" title={pay.failureReason}>{pay.failureReason}</div>
                        )}
                        {pay.refundId && <div className="font-mono text-[10px] text-slate-500">{pay.refundId}</div>}
                        {pay.refundError && (
                          <div className="text-[10px] text-rose-600 max-w-xs truncate" title={pay.refundError}>{pay.refundError}</div>
                        )}
                      </td>
                      <td className="px-4 py-3">{pay.orderReference || `#${pay.orderId}`}</td>
                      <td className="px-4 py-3 font-bold tabular-nums">{formatCurrency(pay.amount)}</td>
                      <td className="px-4 py-3">
                        {badgeMeta ? (
                          <span className={`rounded-full border px-2 py-0.5 text-[10px] font-bold ${badgeMeta.badgeClass}`}>
                            {badgeMeta.label}
                          </span>
                        ) : (
                          <span className="font-bold">{pay.status}</span>
                        )}
                      </td>
                      <td className="px-4 py-3 text-right">
                        {canAction ? (
                          <button
                            type="button"
                            onClick={() => handleRefundPayment(pay.id)}
                            className="rounded-lg border border-rose-200 px-2.5 py-1 font-semibold text-rose-700 hover:bg-rose-50 cursor-pointer"
                          >
                            {btnLabel}
                          </button>
                        ) : (
                          <span className="text-slate-400">—</span>
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'invoices' && (
        <div className="space-y-6">
          <form
            onSubmit={handleSearchInvoices}
            className="grid grid-cols-1 gap-3 rounded-2xl border border-slate-200 bg-white p-4 sm:grid-cols-2 lg:grid-cols-5 sm:p-5 dark:border-slate-800 dark:bg-slate-900"
          >
            <input
              type="text"
              placeholder="Order ID (e.g. 406)"
              value={invoiceFilters.orderId}
              onChange={(e) => setInvoiceFilters((f) => ({ ...f, orderId: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
            <input
              type="text"
              placeholder="Invoice No. (e.g. VDS-INV-...)"
              value={invoiceFilters.invoiceNumber}
              onChange={(e) => setInvoiceFilters((f) => ({ ...f, invoiceNumber: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
            <input
              type="text"
              placeholder="Customer ID"
              value={invoiceFilters.customerId}
              onChange={(e) => setInvoiceFilters((f) => ({ ...f, customerId: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
            <button
              type="submit"
              disabled={invoicesLoading}
              className="rounded-xl bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
            >
              {invoicesLoading ? 'Searching...' : 'Lookup Invoices'}
            </button>
            <button
              type="button"
              onClick={() => {
                const cleared = { orderId: '', invoiceNumber: '', customerId: '' }
                setInvoiceFilters(cleared)
                handleSearchInvoices(null, cleared)
              }}
              className="rounded-xl border border-slate-200 px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 cursor-pointer"
            >
              Reset
            </button>
          </form>

          <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
            <h2 className="border-b border-slate-100 px-5 py-3.5 font-display text-sm font-bold dark:border-slate-800 dark:text-white">
              GST Invoices &amp; Credit Notes ({invoices.length})
            </h2>
            <table className="w-full min-w-[640px] text-left text-xs">
              <thead className="bg-slate-50 text-slate-600 dark:bg-slate-800/60 dark:text-slate-300">
                <tr>
                  <th className="px-4 py-3">Invoice</th>
                  <th className="px-4 py-3">Order</th>
                  <th className="px-4 py-3">Customer</th>
                  <th className="px-4 py-3">Tax Breakdown</th>
                  <th className="px-4 py-3">Total</th>
                  <th className="px-4 py-3">Credit Notes</th>
                  <th className="px-4 py-3 text-right">PDF</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {invoices.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="px-4 py-8 text-center text-slate-500">
                      No invoices match the current filter. Generate an invoice from the Orders tab or customer account.
                    </td>
                  </tr>
                ) : (
                  invoices.map((inv) => (
                    <tr key={inv.id}>
                      <td className="px-4 py-3">
                        <div className="font-mono font-bold text-slate-900 dark:text-white">{inv.invoiceNumber}</div>
                        <div className="text-[11px] text-slate-400">{formatDateTime(inv.invoiceDate)}</div>
                      </td>
                      <td className="px-4 py-3">
                        <div className="font-semibold">{inv.orderReference}</div>
                        <div className="text-[11px] text-slate-400">#{inv.orderId}</div>
                      </td>
                      <td className="px-4 py-3">
                        <div className="font-semibold">{inv.customerName || 'Customer'}</div>
                        <div className="font-mono text-[10px] text-slate-400">{inv.customerId}</div>
                      </td>
                      <td className="px-4 py-3 tabular-nums">
                        <div>Taxable: {formatCurrency(inv.taxableAmount)}</div>
                        <div className="text-[11px] text-slate-500">
                          {inv.supplyType === 'INTER_STATE'
                            ? `IGST: ${formatCurrency(inv.igstAmount)}`
                            : `CGST ${formatCurrency(inv.cgstAmount)} / SGST ${formatCurrency(inv.sgstAmount)}`}
                        </div>
                      </td>
                      <td className="px-4 py-3 font-bold tabular-nums">{formatCurrency(inv.grandTotal)}</td>
                      <td className="px-4 py-3">
                        {Array.isArray(inv.creditNotes) && inv.creditNotes.length > 0 ? (
                          <div className="space-y-1">
                            {inv.creditNotes.map((cn) => (
                              <button
                                key={cn.id}
                                type="button"
                                disabled={invoiceBusyId === `cn-${cn.id}`}
                                onClick={() => handleAdminDownloadCreditNotePdf(cn)}
                                className="inline-flex items-center gap-1 rounded-full border border-rose-200 bg-rose-50 px-2.5 py-0.5 font-mono text-[10px] font-bold text-rose-700 hover:bg-rose-100 cursor-pointer"
                              >
                                <Download className="h-3 w-3" />
                                {cn.creditNoteNumber}
                              </button>
                            ))}
                          </div>
                        ) : (
                          <span className="text-slate-400">—</span>
                        )}
                      </td>
                      <td className="px-4 py-3 text-right">
                        <button
                          type="button"
                          disabled={invoiceBusyId === `inv-${inv.id}`}
                          onClick={() => handleAdminDownloadInvoicePdf(inv)}
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 cursor-pointer"
                        >
                          <Download className="h-3 w-3" />
                          {invoiceBusyId === `inv-${inv.id}` ? 'PDF...' : 'PDF'}
                        </button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'coupons' && (
        <div className="space-y-6">
          <form
            onSubmit={handleCreateCoupon}
            className="rounded-2xl border border-slate-200 bg-white p-4 sm:p-5 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6 dark:border-slate-800 dark:bg-slate-900"
          >
            <input
              type="text"
              required
              placeholder="Code (SAVE15)"
              value={couponForm.code}
              onChange={(e) => setCouponForm((f) => ({ ...f, code: e.target.value.toUpperCase() }))}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs uppercase dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
            <select
              value={couponForm.discountType}
              onChange={(e) => setCouponForm((f) => ({ ...f, discountType: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            >
              <option value="PERCENTAGE">PERCENTAGE (%)</option>
              <option value="FIXED">FIXED ($)</option>
            </select>
            <input
              type="number"
              required
              min="1"
              step="0.01"
              placeholder="Value"
              value={couponForm.discountValue}
              onChange={(e) => setCouponForm((f) => ({ ...f, discountValue: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
            <input
              type="number"
              min="0"
              step="0.01"
              placeholder="Min Order"
              value={couponForm.minOrderAmount}
              onChange={(e) => setCouponForm((f) => ({ ...f, minOrderAmount: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
            <input
              type="number"
              min="1"
              step="0.01"
              placeholder="Max Cap ($)"
              value={couponForm.maxDiscount}
              onChange={(e) => setCouponForm((f) => ({ ...f, maxDiscount: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
            <button
              type="submit"
              className="rounded-xl bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
            >
              Create Coupon
            </button>
          </form>

          <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
            <table className="w-full min-w-[640px] text-left text-xs">
              <thead className="bg-slate-50 dark:bg-slate-800/60">
                <tr>
                  <th className="px-4 py-3">Code</th>
                  <th className="px-4 py-3">Type / Value</th>
                  <th className="px-4 py-3">Min Subtotal</th>
                  <th className="px-4 py-3">Used</th>
                  <th className="px-4 py-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {coupons.map((c) => (
                  <tr key={c.id}>
                    <td className="px-4 py-3 font-mono font-bold">{c.code}</td>
                    <td className="px-4 py-3">
                      {c.discountType === 'PERCENTAGE' ? `${c.discountValue}%` : formatCurrency(c.discountValue)}
                    </td>
                    <td className="px-4 py-3">{formatCurrency(c.minOrderAmount)}</td>
                    <td className="px-4 py-3 tabular-nums">
                      {c.usedCount}{c.usageLimit ? ` / ${c.usageLimit}` : ''}
                    </td>
                    <td className="px-4 py-3 font-bold">{c.active ? 'ACTIVE' : 'INACTIVE'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'returns' && (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
          <div className="border-b border-slate-100 px-5 py-3.5 dark:border-slate-800">
            <h2 className="font-display text-sm font-bold dark:text-white">
              Returns, Replacements &amp; Exchanges ({returnsList.length})
            </h2>
          </div>
          <table className="w-full min-w-[780px] text-left text-xs">
            <thead className="bg-slate-50 dark:bg-slate-800/60">
              <tr>
                <th className="px-4 py-3">RMA / Order</th>
                <th className="px-4 py-3">Item &amp; Qty</th>
                <th className="px-4 py-3">Type / Reason</th>
                <th className="px-4 py-3">Refund Amt</th>
                <th className="px-4 py-3">Status &amp; QC</th>
                <th className="px-4 py-3 text-right">Workflow Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {returnsList.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-slate-500">
                    No customer return requests yet.
                  </td>
                </tr>
              ) : (
                returnsList.map((r) => (
                  <tr key={r.id}>
                    <td className="px-4 py-3">
                      <div className="font-mono font-bold text-slate-900 dark:text-white">{r.rmaNumber}</div>
                      <div className="text-[11px] text-slate-500">{r.orderReference} · {r.customerId}</div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-semibold text-slate-900 dark:text-white">{r.productName || `#${r.productId}`}</div>
                      <div className="text-[11px] text-slate-500">Qty: {r.quantity} {r.stockRestored ? '· Restocked' : ''}</div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-semibold">{r.resolutionType}</div>
                      <div className="text-[11px] text-slate-500">{String(r.reasonCode || '').replace(/_/g, ' ')}</div>
                    </td>
                    <td className="px-4 py-3 font-bold tabular-nums">{formatCurrency(r.refundAmount)}</td>
                    <td className="px-4 py-3">
                      <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-[10px] font-bold dark:bg-slate-800">
                        {r.status}
                      </span>
                      {r.pickupLabel && <div className="mt-1 font-mono text-[10px] text-blue-600">{r.pickupLabel}</div>}
                    </td>
                    <td className="px-4 py-3 text-right space-x-1.5">
                      {r.status === 'REQUESTED' && (
                        <>
                          <button
                            type="button"
                            disabled={returnBusyId === r.id}
                            onClick={async () => {
                              setReturnBusyId(r.id)
                              try { await api.approveReturn(r.id, 'Approved'); notify('Return approved'); await loadTabData() } catch (e) { notify(e.message, 'error') } finally { setReturnBusyId(null) }
                            }}
                            className="rounded-lg bg-blue-50 px-2 py-1 font-semibold text-blue-700 hover:bg-blue-100 cursor-pointer"
                          >Approve</button>
                          <button
                            type="button"
                            disabled={returnBusyId === r.id}
                            onClick={async () => {
                              setReturnBusyId(r.id)
                              try { await api.rejectReturn(r.id, 'Rejected by admin'); notify('Return rejected'); await loadTabData() } catch (e) { notify(e.message, 'error') } finally { setReturnBusyId(null) }
                            }}
                            className="rounded-lg bg-rose-50 px-2 py-1 font-semibold text-rose-700 hover:bg-rose-100 cursor-pointer"
                          >Reject</button>
                        </>
                      )}
                      {r.status === 'APPROVED' && (
                        <button
                          type="button"
                          disabled={returnBusyId === r.id}
                          onClick={async () => {
                            setReturnBusyId(r.id)
                            try { await api.scheduleReturnPickup(r.id, { carrier: 'VDS Reverse Express' }); notify('Pickup scheduled'); await loadTabData() } catch (e) { notify(e.message, 'error') } finally { setReturnBusyId(null) }
                          }}
                          className="rounded-lg bg-indigo-50 px-2 py-1 font-semibold text-indigo-700 cursor-pointer"
                        >Schedule Pickup</button>
                      )}
                      {(r.status === 'APPROVED' || r.status === 'PICKUP_SCHEDULED') && (
                        <button
                          type="button"
                          disabled={returnBusyId === r.id}
                          onClick={async () => {
                            setReturnBusyId(r.id)
                            try { await api.markReturnReceived(r.id, 'Received at hub'); notify('Marked received'); await loadTabData() } catch (e) { notify(e.message, 'error') } finally { setReturnBusyId(null) }
                          }}
                          className="rounded-lg bg-purple-50 px-2 py-1 font-semibold text-purple-700 cursor-pointer"
                        >Mark Received</button>
                      )}
                      {r.status === 'ITEM_RECEIVED' && (
                        <>
                          <button
                            type="button"
                            disabled={returnBusyId === r.id}
                            onClick={async () => {
                              setReturnBusyId(r.id)
                              try { await api.inspectReturnQc(r.id, { passed: true, qcNotes: 'QC inspection passed' }); notify('QC Passed'); await loadTabData() } catch (e) { notify(e.message, 'error') } finally { setReturnBusyId(null) }
                            }}
                            className="rounded-lg bg-emerald-50 px-2 py-1 font-semibold text-emerald-700 cursor-pointer"
                          >QC Pass</button>
                          <button
                            type="button"
                            disabled={returnBusyId === r.id}
                            onClick={async () => {
                              setReturnBusyId(r.id)
                              try { await api.inspectReturnQc(r.id, { passed: false, qcNotes: 'Physical damage mismatch' }); notify('QC Failed'); await loadTabData() } catch (e) { notify(e.message, 'error') } finally { setReturnBusyId(null) }
                            }}
                            className="rounded-lg bg-rose-50 px-2 py-1 font-semibold text-rose-700 cursor-pointer"
                          >QC Fail</button>
                        </>
                      )}
                      {(r.status === 'QC_PASSED' || r.status === 'REFUND_INITIATED') && r.resolutionType === 'REFUND' && (
                        <button
                          type="button"
                          disabled={returnBusyId === r.id}
                          onClick={async () => {
                            setReturnBusyId(r.id)
                            try { await api.completeReturnRefund(r.id); notify('Return refund & credit note settled'); await loadTabData() } catch (e) { notify(e.message, 'error') } finally { setReturnBusyId(null) }
                          }}
                          className="rounded-lg bg-emerald-600 px-2.5 py-1 font-semibold text-white cursor-pointer"
                        >Settle Refund</button>
                      )}
                      {r.status === 'QC_PASSED' && r.resolutionType !== 'REFUND' && (
                        <button
                          type="button"
                          disabled={returnBusyId === r.id}
                          onClick={async () => {
                            setReturnBusyId(r.id)
                            try { await api.completeReturnReplacement(r.id, 'Replacement dispatched'); notify('Replacement shipped'); await loadTabData() } catch (e) { notify(e.message, 'error') } finally { setReturnBusyId(null) }
                          }}
                          className="rounded-lg bg-blue-600 px-2.5 py-1 font-semibold text-white cursor-pointer"
                        >Ship Replacement</button>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'bulk' && (
        <div className="grid gap-6 lg:grid-cols-12">
          <form
            onSubmit={async (e) => {
              e.preventDefault()
              try {
                await api.createBulkPricingRule({
                  name: bulkForm.name.trim(),
                  productId: bulkForm.productId ? Number(bulkForm.productId) : null,
                  categoryId: bulkForm.categoryId ? Number(bulkForm.categoryId) : null,
                  minQuantity: Number(bulkForm.minQuantity || 5),
                  maxQuantity: bulkForm.maxQuantity ? Number(bulkForm.maxQuantity) : null,
                  discountType: bulkForm.discountType,
                  discountValue: Number(bulkForm.discountValue),
                  priority: Number(bulkForm.priority || 5),
                  active: true,
                })
                notify('Bulk pricing tier created')
                setBulkForm({ name: '', productId: '', categoryId: '', minQuantity: '5', maxQuantity: '', discountType: 'PERCENTAGE', discountValue: '10', priority: '5' })
                await loadTabData()
              } catch (err) {
                notify(err.message || 'Failed to create bulk rule', 'error')
              }
            }}
            className="lg:col-span-4 rounded-2xl border border-slate-200 bg-white p-5 space-y-3 dark:border-slate-800 dark:bg-slate-900"
          >
            <h2 className="font-display text-sm font-bold text-slate-900 dark:text-white">
              Create Bulk Pricing Tier
            </h2>
            <input
              type="text"
              required
              placeholder="Rule Name (e.g. Cables 10+ 15% Off)"
              value={bulkForm.name}
              onChange={(e) => setBulkForm((f) => ({ ...f, name: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
            <div className="grid grid-cols-2 gap-2">
              <input
                type="number"
                placeholder="Product ID (optional)"
                value={bulkForm.productId}
                onChange={(e) => setBulkForm((f) => ({ ...f, productId: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
              <input
                type="number"
                placeholder="Category ID (optional)"
                value={bulkForm.categoryId}
                onChange={(e) => setBulkForm((f) => ({ ...f, categoryId: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input
                type="number"
                required
                min="2"
                placeholder="Min Qty (>=2)"
                value={bulkForm.minQuantity}
                onChange={(e) => setBulkForm((f) => ({ ...f, minQuantity: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
              <input
                type="number"
                min="2"
                placeholder="Max Qty (blank = ∞)"
                value={bulkForm.maxQuantity}
                onChange={(e) => setBulkForm((f) => ({ ...f, maxQuantity: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <select
                value={bulkForm.discountType}
                onChange={(e) => setBulkForm((f) => ({ ...f, discountType: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              >
                <option value="PERCENTAGE">Percentage (%)</option>
                <option value="FIXED_PER_UNIT">Fixed ₹ / unit</option>
              </select>
              <input
                type="number"
                required
                step="0.01"
                placeholder="Value"
                value={bulkForm.discountValue}
                onChange={(e) => setBulkForm((f) => ({ ...f, discountValue: e.target.value }))}
                className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
            <button
              type="submit"
              className="w-full rounded-full bg-slate-900 py-2.5 text-xs font-semibold text-white hover:bg-blue-600 dark:bg-blue-600 cursor-pointer"
            >
              <Plus className="mr-1 inline h-3.5 w-3.5" />
              Save Bulk Tier Rule
            </button>
          </form>

          <div className="lg:col-span-8 overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
            <table className="w-full min-w-[600px] text-left text-xs">
              <thead className="bg-slate-50 dark:bg-slate-800/60">
                <tr>
                  <th className="px-4 py-3">Rule</th>
                  <th className="px-4 py-3">Target</th>
                  <th className="px-4 py-3">Tier Range</th>
                  <th className="px-4 py-3">Discount</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {bulkRules.map((rule) => (
                  <tr key={rule.id}>
                    <td className="px-4 py-3 font-semibold text-slate-900 dark:text-white">{rule.name}</td>
                    <td className="px-4 py-3">{rule.productName || rule.categoryName || 'Global'}</td>
                    <td className="px-4 py-3 tabular-nums">{rule.minQuantity}{rule.maxQuantity ? `–${rule.maxQuantity}` : '+'}</td>
                    <td className="px-4 py-3 font-mono font-semibold text-emerald-700 dark:text-emerald-300">
                      {rule.discountType === 'PERCENTAGE' ? `${rule.discountValue}%` : `₹${rule.discountValue}/unit`}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <button
                        type="button"
                        onClick={async () => {
                          try { await api.deleteBulkPricingRule(rule.id); notify('Rule deleted'); await loadTabData() } catch (e) { notify(e.message, 'error') }
                        }}
                        className="text-rose-600 hover:underline cursor-pointer"
                      >
                        <Trash2 className="inline h-3.5 w-3.5" />
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'reviews' && (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
          <table className="w-full min-w-[640px] text-left text-xs">
            <thead className="bg-slate-50 dark:bg-slate-800/60">
              <tr>
                <th className="px-4 py-3">Product</th>
                <th className="px-4 py-3">Author</th>
                <th className="px-4 py-3">Rating / Comment</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Moderate</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {reviews.map((r) => (
                <tr key={r.id}>
                  <td className="px-4 py-3 font-semibold">{r.productName || `#${r.productId}`}</td>
                  <td className="px-4 py-3">{r.customerName}</td>
                  <td className="px-4 py-3 max-w-md">
                    <span className="font-bold text-amber-600">{r.rating}★</span> {r.comment}
                  </td>
                  <td className="px-4 py-3 font-bold">{r.status}</td>
                  <td className="px-4 py-3 text-right space-x-2">
                    <button
                      type="button"
                      onClick={() => handleModerateReview(r.id, r.status === 'VISIBLE' ? 'HIDDEN' : 'VISIBLE')}
                      className="rounded-lg border border-slate-200 px-2.5 py-1 font-semibold hover:bg-slate-50 dark:border-slate-700 cursor-pointer"
                    >
                      {r.status === 'VISIBLE' ? 'Hide' : 'Show'}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'customers' && (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
          <table className="w-full min-w-[640px] text-left text-xs">
            <thead className="bg-slate-50 dark:bg-slate-800/60">
              <tr>
                <th className="px-4 py-3">Customer ID</th>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3">Email</th>
                <th className="px-4 py-3">Role</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {customers.map((c) => (
                <tr key={c.id}>
                  <td className="px-4 py-3 font-mono text-[11px]">{c.id}</td>
                  <td className="px-4 py-3 font-semibold">{c.firstname} {c.lastname}</td>
                  <td className="px-4 py-3">{c.email}</td>
                  <td className="px-4 py-3 font-bold">{c.role}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'audit' && (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
          <table className="w-full min-w-[640px] text-left text-xs">
            <thead className="bg-slate-50 dark:bg-slate-800/60">
              <tr>
                <th className="px-4 py-3">Timestamp</th>
                <th className="px-4 py-3">Actor</th>
                <th className="px-4 py-3">Action / Entity</th>
                <th className="px-4 py-3">Summary</th>
                <th className="px-4 py-3">Correlation ID</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {auditLogs.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-4 py-8 text-center text-slate-500">
                    No admin audit events recorded yet. Perform an admin mutation to log events here.
                  </td>
                </tr>
              ) : (
                auditLogs.map((a) => (
                  <tr key={a.id}>
                    <td className="px-4 py-3 whitespace-nowrap">{formatDateTime(a.timestamp)}</td>
                    <td className="px-4 py-3">{a.actorEmail || a.actorId || 'system'}</td>
                    <td className="px-4 py-3 font-semibold">
                      {a.action} · {a.entityType} #{a.entityId}
                    </td>
                    <td className="px-4 py-3">{a.afterSummary}</td>
                    <td className="px-4 py-3 font-mono text-[10px] text-slate-400">{a.correlationId}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
