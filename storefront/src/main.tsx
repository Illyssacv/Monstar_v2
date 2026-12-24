import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import '@fontsource/baloo-2/700.css'
import '@fontsource/be-vietnam-pro/400.css'
import '@fontsource/be-vietnam-pro/600.css'
import './styles.css'
import { Layout } from './components/Layout'
import { OrdersProvider } from './components/OrdersProvider'
import { ShopProvider } from './components/ShopProvider'
import CartPage from './pages/CartPage'
import CheckoutPage from './pages/CheckoutPage'
import HomePage from './pages/HomePage'
import OrderPage from './pages/OrderPage'
import OrdersPage from './pages/OrdersPage'
import ProductPage from './pages/ProductPage'

const root = document.getElementById('root')
if (!root) throw new Error('Thiếu #root trong index.html')

createRoot(root).render(
  <StrictMode>
    <BrowserRouter>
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
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Routes>
        </OrdersProvider>
      </ShopProvider>
    </BrowserRouter>
  </StrictMode>,
)
