import { Suspense, lazy, useEffect } from 'react'
import { Navigate, Route, Routes, useLocation } from 'react-router-dom'
import Navbar from './components/Navbar'
import Footer from './components/Footer'
import CartDrawer from './components/CartDrawer'
import AiAssistantDrawer from './components/AiAssistantDrawer'
import CommandPalette from './components/CommandPalette'
import QuickViewModal from './components/QuickViewModal'
import CompareDrawer from './components/CompareDrawer'
import Toasts from './components/Toasts'
import { RequireAdmin, RequireAuth } from './components/RouteGuards'
import HomePage from './pages/HomePage'
import ProductsPage from './pages/ProductsPage'
import ProductDetailPage from './pages/ProductDetailPage'
import CartPage from './pages/CartPage'
import LoginPage from './pages/LoginPage'
import RegisterPage from './pages/RegisterPage'
import AccountPage from './pages/AccountPage'
import WishlistPage from './pages/WishlistPage'
import NotificationsPage from './pages/NotificationsPage'
import TermsPage from './pages/TermsPage'
import PrivacyPage from './pages/PrivacyPage'
import RefundPolicyPage from './pages/RefundPolicyPage'
import ShippingPolicyPage from './pages/ShippingPolicyPage'
import ContactPage from './pages/ContactPage'

const AdminDashboardPage = lazy(() => import('./pages/AdminDashboardPage'))
const ForgotPasswordPage = lazy(() => import('./pages/ForgotPasswordPage'))
const ResetPasswordPage = lazy(() => import('./pages/ResetPasswordPage'))
const VerifyEmailPage = lazy(() => import('./pages/VerifyEmailPage'))
const ReturnsPage = lazy(() => import('./pages/ReturnsPage'))

function ScrollToTop() {
  const { pathname } = useLocation()
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])
  return null
}

export default function App() {
  return (
    <div className="flex min-h-screen flex-col overflow-x-hidden bg-[#FAF9F6] text-slate-900 dark:bg-slate-950 dark:text-slate-100">
      <ScrollToTop />
      <Navbar />
      <main className="flex-1">
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/products" element={<ProductsPage />} />
          <Route path="/products/:id" element={<ProductDetailPage />} />
          <Route path="/cart" element={<CartPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route
            path="/forgot-password"
            element={
              <Suspense fallback={<div className="mx-auto max-w-md px-4 py-16 text-center text-sm text-slate-500">Loading...</div>}>
                <ForgotPasswordPage />
              </Suspense>
            }
          />
          <Route
            path="/reset-password"
            element={
              <Suspense fallback={<div className="mx-auto max-w-md px-4 py-16 text-center text-sm text-slate-500">Loading...</div>}>
                <ResetPasswordPage />
              </Suspense>
            }
          />
          <Route
            path="/verify-email"
            element={
              <Suspense fallback={<div className="mx-auto max-w-md px-4 py-16 text-center text-sm text-slate-500">Loading...</div>}>
                <VerifyEmailPage />
              </Suspense>
            }
          />
          <Route
            path="/returns"
            element={
              <RequireAuth>
                <Suspense fallback={<div className="mx-auto max-w-6xl px-4 py-16 text-center text-sm text-slate-500">Loading Returns...</div>}>
                  <ReturnsPage />
                </Suspense>
              </RequireAuth>
            }
          />
          <Route
            path="/account"
            element={
              <RequireAuth>
                <AccountPage />
              </RequireAuth>
            }
          />
          <Route
            path="/wishlist"
            element={
              <RequireAuth>
                <WishlistPage />
              </RequireAuth>
            }
          />
          <Route
            path="/notifications"
            element={
              <RequireAuth>
                <NotificationsPage />
              </RequireAuth>
            }
          />
          <Route
            path="/admin"
            element={
              <RequireAdmin>
                <Suspense
                  fallback={
                    <div className="mx-auto max-w-7xl px-4 py-16 text-center text-sm text-slate-500">
                      Loading Admin Operations Console...
                    </div>
                  }
                >
                  <AdminDashboardPage />
                </Suspense>
              </RequireAdmin>
            }
          />
          <Route path="/orders" element={<Navigate to="/account" replace />} />
          <Route path="/customers" element={<Navigate to="/account" replace />} />
          <Route path="/terms" element={<TermsPage />} />
          <Route path="/privacy" element={<PrivacyPage />} />
          <Route path="/refund-policy" element={<RefundPolicyPage />} />
          <Route path="/shipping-policy" element={<ShippingPolicyPage />} />
          <Route path="/contact" element={<ContactPage />} />
        </Routes>
      </main>
      <Footer />
      <CartDrawer />
      <AiAssistantDrawer />
      <CommandPalette />
      <QuickViewModal />
      <CompareDrawer />
      <Toasts />
    </div>
  )
}
