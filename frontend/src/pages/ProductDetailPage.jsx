import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  ArrowLeft,
  Heart,
  Minus,
  Plus,
  ShoppingBag,
  Star,
  ShieldCheck,
  Trash2,
  Sparkles,
} from 'lucide-react'
import { api } from '../lib/api'
import { useStore } from '../context/StoreContext'
import { useAuth } from '../context/AuthContext'
import {
  formatCurrency,
  formatDateTime,
  getCategoryImage,
  getDiscountPercent,
  getEffectivePrice,
  getProductImage,
  getStockMeta,
  parseSpecifications,
} from '../lib/constants'
import { handleProductImageError } from '../lib/imageMonitor'
import { ErrorBanner } from '../components/States'
import ProductCard from '../components/ProductCard'

export default function ProductDetailPage() {
  const { id } = useParams()
  const { addToCart, toggleWishlist, isWishlisted, notify } = useStore()
  const { isAuthenticated, user } = useAuth()

  const [product, setProduct] = useState(null)
  const [reviews, setReviews] = useState([])
  const [recs, setRecs] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [qty, setQty] = useState(1)

  const [rating, setRating] = useState(5)
  const [title, setTitle] = useState('')
  const [comment, setComment] = useState('')
  const [submittingReview, setSubmittingReview] = useState(false)

  const loadAll = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const [prod, revList, recResp] = await Promise.all([
        api.getProductById(id),
        api.getProductReviews(id).catch(() => []),
        api.aiRecommendations(id).catch(() => ({ products: [] })),
      ])
      setProduct(prod)
      setReviews(Array.isArray(revList) ? revList : [])
      setRecs(recResp?.products || [])
    } catch (err) {
      setError(err.message || 'Product not found')
    } finally {
      setLoading(false)
    }
  }, [id])

  useEffect(() => {
    setQty(1)
    loadAll()
  }, [loadAll])

  const myReview = isAuthenticated
    ? reviews.find((r) => r.customerId === user?.id)
    : null

  useEffect(() => {
    if (myReview) {
      setRating(myReview.rating)
      setTitle(myReview.title || '')
      setComment(myReview.comment || '')
    } else {
      setRating(5)
      setTitle('')
      setComment('')
    }
  }, [myReview?.id])

  async function handleReviewSubmit(e) {
    e.preventDefault()
    setSubmittingReview(true)
    try {
      const payload = {
        rating: Number(rating),
        title: title.trim() || undefined,
        comment: comment.trim(),
        authorName: user ? `${user.firstname} ${user.lastname}`.trim() : undefined,
      }
      if (myReview) {
        await api.updateReview(id, myReview.id, payload)
        notify('Review updated')
      } else {
        await api.createReview(id, payload)
        notify('Review published')
      }
      await loadAll()
    } catch (err) {
      notify(err.message || 'Unable to save review', 'error')
    } finally {
      setSubmittingReview(false)
    }
  }

  async function handleDeleteReview(reviewId) {
    try {
      await api.deleteReview(id, reviewId)
      notify('Review deleted', 'info')
      await loadAll()
    } catch (err) {
      notify(err.message || 'Failed to delete review', 'error')
    }
  }

  if (loading) {
    return (
      <div className="mx-auto max-w-6xl px-4 py-12">
        <div className="h-96 animate-pulse rounded-3xl bg-slate-200 dark:bg-slate-800" />
      </div>
    )
  }

  if (error || !product) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-12">
        <ErrorBanner message={error || 'Product not found'} onRetry={loadAll} />
      </div>
    )
  }

  const stock = getStockMeta(product.availableQuantity, product.lowStockThreshold)
  const outOfStock = Number(product.availableQuantity) <= 0
  const maxQty = Math.max(1, Math.floor(Number(product.availableQuantity) || 1))
  const wishlisted = isWishlisted(product.id)

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6 lg:px-8 animate-fade-in">
      <Link
        to="/products"
        className="mb-6 inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white"
      >
        <ArrowLeft className="h-4 w-4" />
        Back to Catalog
      </Link>

      <div className="grid gap-10 lg:grid-cols-12">
        <div className="lg:col-span-6">
          <div className="overflow-hidden rounded-3xl border border-slate-200 bg-[#F4F5F7] p-4 dark:border-slate-800 dark:bg-slate-800/70">
            <img
              src={getProductImage(product)}
              onError={(e) => handleProductImageError(e, product, (p) => getCategoryImage(p.subcategoryName || p.categoryName, p.categoryName))}
              alt={product.name}
              className="aspect-[4/3] w-full object-contain"
            />
          </div>
        </div>

        <div className="lg:col-span-6 flex flex-col">
          <div className="flex flex-wrap items-center gap-2">
            <Link
              to={`/products?category=${encodeURIComponent(product.categoryName || '')}`}
              className="rounded-full bg-slate-900/5 px-3 py-1 text-xs font-semibold text-slate-700 hover:bg-slate-900/10 dark:bg-slate-800 dark:text-slate-200"
            >
              {product.categoryName}
            </Link>
            {product.subcategoryName && (
              <Link
                to={`/products?category=${encodeURIComponent(product.categoryName || '')}&subcategory=${encodeURIComponent(product.subcategoryName)}`}
                className="rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-600 hover:bg-slate-200 dark:bg-slate-800/80 dark:text-slate-300"
              >
                {product.subcategoryName}
              </Link>
            )}
            {product.featured && (
              <span className="rounded-full bg-amber-500/15 px-3 py-1 text-xs font-bold text-amber-700 dark:text-amber-300">
                Featured
              </span>
            )}
            {product.brand && (
              <span className="rounded-full border border-blue-200 bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-700 dark:border-blue-800 dark:bg-blue-950/60 dark:text-blue-300">
                {product.brand}
              </span>
            )}
            <span className="text-xs font-mono text-slate-400 break-all">
              SKU: {product.sku || `#${product.id}`}
            </span>
            <span className={`sm:ml-auto inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-medium ${stock.badgeClass}`}>
              <span className={`h-1.5 w-1.5 rounded-full ${stock.dotClass}`} />
              {stock.label}
            </span>
          </div>

          <h1 className="mt-4 font-display text-2xl sm:text-3xl font-extrabold text-slate-900 dark:text-white">
            {product.name}
          </h1>

          <div className="mt-3 flex flex-wrap items-center gap-3">
            <span className="font-display text-2xl sm:text-3xl font-extrabold text-slate-900 dark:text-white tabular-nums">
              {formatCurrency(getEffectivePrice(product))}
            </span>
            {getDiscountPercent(product) > 0 && (
              <>
                <span className="text-lg text-slate-400 line-through tabular-nums">
                  {formatCurrency(product.price)}
                </span>
                <span className="rounded-full bg-emerald-600 px-2.5 py-0.5 text-xs font-bold text-white">
                  Save {getDiscountPercent(product)}%
                </span>
              </>
            )}
            {Number(product.reviewCount) > 0 && (
              <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold text-amber-800 dark:bg-amber-950/60 dark:text-amber-300">
                <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                {Number(product.averageRating).toFixed(1)} · {product.reviewCount} reviews
              </span>
            )}
          </div>

          <p className="mt-5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
            {product.description}
          </p>

          {parseSpecifications(product.specifications).length > 0 && (
            <div className="mt-6 overflow-hidden rounded-2xl border border-slate-200 bg-slate-50/70 dark:border-slate-800 dark:bg-slate-900/60">
              <div className="border-b border-slate-200 px-4 py-2.5 text-xs font-bold uppercase tracking-wider text-slate-500 dark:border-slate-800 dark:text-slate-400">
                Technical Specifications
              </div>
              <dl className="divide-y divide-slate-200/80 dark:divide-slate-800">
                {parseSpecifications(product.specifications).map(([specKey, specVal]) => (
                  <div key={specKey} className="grid grid-cols-1 gap-0.5 sm:grid-cols-3 sm:gap-2 px-4 py-2 text-xs">
                    <dt className="font-semibold text-slate-500 dark:text-slate-400">{specKey}</dt>
                    <dd className="sm:col-span-2 font-medium text-slate-900 dark:text-slate-100 break-words">{specVal}</dd>
                  </div>
                ))}
              </dl>
            </div>
          )}

          <div className="mt-8 flex flex-wrap items-center gap-3">
            <div className="inline-flex items-center rounded-full border border-slate-200 bg-white dark:border-slate-700 dark:bg-slate-900">
              <button
                type="button"
                disabled={qty <= 1 || outOfStock}
                onClick={() => setQty((q) => Math.max(1, q - 1))}
                className="p-3 text-slate-600 hover:text-slate-900 disabled:opacity-30 dark:text-slate-300 cursor-pointer"
                aria-label="Decrease quantity"
              >
                <Minus className="h-4 w-4" />
              </button>
              <span className="min-w-10 text-center text-sm font-bold tabular-nums dark:text-white">
                {qty}
              </span>
              <button
                type="button"
                disabled={qty >= maxQty || outOfStock}
                onClick={() => setQty((q) => Math.min(maxQty, q + 1))}
                className="p-3 text-slate-600 hover:text-slate-900 disabled:opacity-30 dark:text-slate-300 cursor-pointer"
                aria-label="Increase quantity"
              >
                <Plus className="h-4 w-4" />
              </button>
            </div>

            <button
              type="button"
              disabled={outOfStock}
              onClick={() => addToCart(product, qty)}
              className="flex flex-1 min-w-[160px] items-center justify-center gap-2 rounded-full bg-slate-900 px-6 py-3.5 text-sm font-semibold text-white transition hover:bg-blue-600 disabled:opacity-40 dark:bg-blue-600 cursor-pointer"
            >
              <ShoppingBag className="h-4 w-4" />
              {outOfStock ? 'Out of Stock' : `Add ${qty} to Cart`}
            </button>

            <button
              type="button"
              onClick={() => toggleWishlist(product.id)}
              aria-label="Toggle wishlist"
              className={`inline-flex h-12 w-12 items-center justify-center rounded-full border transition cursor-pointer ${
                wishlisted
                  ? 'border-rose-300 bg-rose-500 text-white'
                  : 'border-slate-200 bg-white text-slate-600 hover:text-rose-500 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300'
              }`}
            >
              <Heart className={`h-5 w-5 ${wishlisted ? 'fill-current' : ''}`} />
            </button>
          </div>
        </div>
      </div>

      {/* Customer Reviews Section */}
      <section className="mt-14 border-t border-slate-200 pt-10 dark:border-slate-800">
        <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
          Customer Reviews ({reviews.length})
        </h2>

        <div className="mt-6 grid gap-8 lg:grid-cols-12">
          <div className="lg:col-span-5">
            {isAuthenticated ? (
              <form
                onSubmit={handleReviewSubmit}
                className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
              >
                <h3 className="font-display text-base font-bold text-slate-900 dark:text-white">
                  {myReview ? 'Edit Your Review' : 'Write a Review'}
                </h3>
                <div className="mt-3 flex items-center gap-1.5">
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      key={star}
                      type="button"
                      onClick={() => setRating(star)}
                      aria-label={`Rate ${star} stars`}
                      className="p-1 cursor-pointer"
                    >
                      <Star
                        className={`h-5 w-5 ${
                          star <= rating
                            ? 'fill-amber-400 text-amber-400'
                            : 'text-slate-300 dark:text-slate-700'
                        }`}
                      />
                    </button>
                  ))}
                  <span className="ml-2 text-xs font-semibold text-slate-600 dark:text-slate-300">
                    {rating} / 5
                  </span>
                </div>

                <input
                  type="text"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  placeholder="Review headline (optional)"
                  className="mt-3 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <textarea
                  required
                  rows={3}
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                  placeholder="Share build quality, ergonomics, or setup feedback..."
                  className="mt-3 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                />
                <button
                  type="submit"
                  disabled={submittingReview}
                  className="mt-3 w-full rounded-full bg-slate-900 py-2.5 text-xs font-semibold text-white hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 cursor-pointer"
                >
                  {submittingReview ? 'Saving...' : myReview ? 'Update Review' : 'Submit Review'}
                </button>
              </form>
            ) : (
              <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-6 text-center dark:border-slate-700 dark:bg-slate-900">
                <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                  Sign in to rate and review this product.
                </p>
                <Link
                  to="/login"
                  className="mt-3 inline-block rounded-full bg-slate-900 px-5 py-2 text-xs font-semibold text-white dark:bg-blue-600"
                >
                  Sign in
                </Link>
              </div>
            )}
          </div>

          <div className="lg:col-span-7 space-y-4">
            {reviews.length === 0 ? (
              <p className="text-sm text-slate-500 dark:text-slate-400">
                No visible reviews yet. Be the first to review!
              </p>
            ) : (
              reviews.map((r) => (
                <div
                  key={r.id}
                  className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
                >
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-display text-sm font-bold text-slate-900 dark:text-white">
                          {r.customerName}
                        </span>
                        {r.verifiedPurchase && (
                          <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-semibold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                            <ShieldCheck className="h-3 w-3" />
                            Verified
                          </span>
                        )}
                      </div>
                      <div className="mt-1 flex items-center gap-1">
                        {Array.from({ length: 5 }).map((_, i) => (
                          <Star
                            key={i}
                            className={`h-3.5 w-3.5 ${
                              i < r.rating ? 'fill-amber-400 text-amber-400' : 'text-slate-300 dark:text-slate-700'
                            }`}
                          />
                        ))}
                        <span className="ml-2 text-xs text-slate-400">
                          {formatDateTime(r.createdAt)}
                        </span>
                      </div>
                    </div>
                    {(user?.id === r.customerId || user?.role === 'ADMIN') && (
                      <button
                        type="button"
                        onClick={() => handleDeleteReview(r.id)}
                        aria-label="Delete review"
                        className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600 dark:hover:bg-rose-950/50 cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                  {r.title && (
                    <h4 className="mt-2 font-semibold text-sm text-slate-900 dark:text-white">
                      {r.title}
                    </h4>
                  )}
                  <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">{r.comment}</p>
                </div>
              ))
            )}
          </div>
        </div>
      </section>

      {recs.length > 0 && (
        <section className="mt-14 border-t border-slate-200 pt-10 dark:border-slate-800">
          <div className="mb-5 flex items-center gap-2">
            <Sparkles className="h-5 w-5 text-blue-600 dark:text-blue-400" />
            <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
              Recommended Similar Hardware
            </h2>
          </div>
          <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {recs.slice(0, 3).map((rec) => (
              <ProductCard key={rec.id} product={rec} />
            ))}
          </div>
        </section>
      )}
    </div>
  )
}
