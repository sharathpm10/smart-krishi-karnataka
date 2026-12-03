import { createBrowserRouter, RouterProvider } from 'react-router'
import { AuthProvider } from './auth/AuthContext'
import { RequireRole } from './auth/RequireRole'
import { AppLayout } from './layouts/AppLayout'
import { HomePage } from './pages/HomePage'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { FarmerDashboard } from './pages/dashboards/FarmerDashboard'
import { BuyerDashboard } from './pages/dashboards/BuyerDashboard'
import { TransportDashboard } from './pages/dashboards/TransportDashboard'
import { AdminDashboard } from './pages/dashboards/AdminDashboard'
import { PriceMapPage } from './pages/prices/PriceMapPage'
import { WeatherPage } from './pages/weather/WeatherPage'
import { PricesPage } from './pages/prices/PricesPage'
import { AdminPricesPage } from './pages/prices/AdminPricesPage'
import { NetReturnPage } from './pages/netreturn/NetReturnPage'
import { FarmerListingsPage } from './pages/trade/FarmerListingsPage'
import { MarketplacePage } from './pages/trade/MarketplacePage'
import { OrdersPage } from './pages/trade/OrdersPage'
import { TransporterTripsPage } from './pages/transport/TransporterTripsPage'
import { AssistantPage } from './pages/insights/AssistantPage'
import { PhotoCheckPage } from './pages/insights/PhotoCheckPage'
import { PriceChecksPage } from './pages/insights/PriceChecksPage'
import { NotificationsPage } from './pages/alerts/NotificationsPage'
import { AlertsPage } from './pages/alerts/AlertsPage'
import { AdminAnalyticsPage } from './pages/analytics/AdminAnalyticsPage'
import { MySummaryPage } from './pages/analytics/MySummaryPage'
import { TransporterEarningsPage } from './pages/analytics/TransporterEarningsPage'

/** All pages of the app. Each dashboard is only for its own role. */
const router = createBrowserRouter([
  {
    element: <AppLayout />,
    children: [
      { path: '/', element: <HomePage /> },
      { path: '/login', element: <LoginPage /> },
      { path: '/register', element: <RegisterPage /> },
      { path: '/farmer', element: <RequireRole role="FARMER"><FarmerDashboard /></RequireRole> },
      { path: '/buyer', element: <RequireRole role="BUYER"><BuyerDashboard /></RequireRole> },
      { path: '/transport', element: <RequireRole role="TRANSPORTER"><TransportDashboard /></RequireRole> },
      { path: '/admin', element: <RequireRole role="ADMIN"><AdminDashboard /></RequireRole> },
      { path: '/admin/prices', element: <RequireRole role="ADMIN"><AdminPricesPage /></RequireRole> },
      { path: '/prices', element: <RequireRole><PricesPage /></RequireRole> },
      { path: '/prices/map', element: <RequireRole><PriceMapPage /></RequireRole> },
      { path: '/weather', element: <RequireRole><WeatherPage /></RequireRole> },
      { path: '/net-return', element: <RequireRole><NetReturnPage /></RequireRole> },
      { path: '/farmer/listings', element: <RequireRole role="FARMER"><FarmerListingsPage /></RequireRole> },
      { path: '/buyer/market', element: <RequireRole role="BUYER"><MarketplacePage /></RequireRole> },
      { path: '/orders', element: <RequireRole roles={['FARMER', 'BUYER']}><OrdersPage /></RequireRole> },
      { path: '/transport/trips', element: <RequireRole role="TRANSPORTER"><TransporterTripsPage /></RequireRole> },
      { path: '/assistant', element: <RequireRole><AssistantPage /></RequireRole> },
      { path: '/photo-check', element: <RequireRole><PhotoCheckPage /></RequireRole> },
      { path: '/admin/price-checks', element: <RequireRole role="ADMIN"><PriceChecksPage /></RequireRole> },
      { path: '/notifications', element: <RequireRole><NotificationsPage /></RequireRole> },
      { path: '/alerts', element: <RequireRole roles={['FARMER', 'BUYER', 'TRANSPORTER']}><AlertsPage /></RequireRole> },
      { path: '/admin/analytics', element: <RequireRole role="ADMIN"><AdminAnalyticsPage /></RequireRole> },
      { path: '/summary', element: <RequireRole roles={['FARMER', 'BUYER']}><MySummaryPage /></RequireRole> },
      { path: '/transport/earnings', element: <RequireRole role="TRANSPORTER"><TransporterEarningsPage /></RequireRole> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
])

export default function App() {
  return (
    <AuthProvider>
      <RouterProvider router={router} />
    </AuthProvider>
  )
}
