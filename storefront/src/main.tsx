import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import '@fontsource-variable/plus-jakarta-sans/wght.css'
import './styles.css'
import { AccountProvider } from './components/AccountProvider'
import { ErrorBoundary } from './components/ErrorBoundary'
import { Layout } from './components/Layout'
import { OrdersProvider } from './components/OrdersProvider'
import { ShopProvider } from './components/ShopProvider'
import { logUnhandledErrors } from './lib/logger'
import AccountPage from './pages/AccountPage'
import BookingPage from './pages/BookingPage'
import CartPage from './pages/CartPage'
import CheckoutPage from './pages/CheckoutPage'
import HomePage from './pages/HomePage'
import LoginPage from './pages/LoginPage'
import OrderPage from './pages/OrderPage'
import OrdersPage from './pages/OrdersPage'
import ProductPage from './pages/ProductPage'

logUnhandledErrors()

const root = document.getElementById('root')
if (!root) throw new Error('Thiếu #root trong index.html')

createRoot(root).render(
  <StrictMode>
    <ErrorBoundary>
      <BrowserRouter>
        <AccountProvider>
          <ShopProvider>
            <OrdersProvider>
              <Routes>
                <Route element={<Layout />}>
                  <Route index element={<HomePage />} />
                  <Route path="products/:id" element={<ProductPage />} />
                  <Route path="cart" element={<CartPage />} />
                  <Route path="checkout" element={<CheckoutPage />} />
                  <Route path="orders" element={<OrdersPage />} />
                  <Route path="orders/:token" element={<OrderPage />} />
                  <Route path="booking" element={<BookingPage />} />
                  <Route path="login" element={<LoginPage />} />
                  <Route path="account" element={<AccountPage />} />
                  <Route path="*" element={<Navigate to="/" replace />} />
                </Route>
              </Routes>
            </OrdersProvider>
          </ShopProvider>
        </AccountProvider>
      </BrowserRouter>
    </ErrorBoundary>
  </StrictMode>,
)
