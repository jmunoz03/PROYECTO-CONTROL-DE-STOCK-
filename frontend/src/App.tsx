import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AppLayout } from './components/layout/AppLayout'
import { ProtectedRoute } from './components/auth/ProtectedRoute'
import { AuthProvider } from './context/AuthContext'
import { LoginPage } from './pages/LoginPage'
import { DashboardPage } from './pages/DashboardPage'
import { ProductsPage } from './pages/ProductsPage'
import { VariantsPage } from './pages/VariantsPage'
import { StockPage } from './pages/StockPage'
import { SalesPage } from './pages/SalesPage'
import { CategoriasPage } from './pages/CategoriasPage'
import { MarcasPage } from './pages/MarcasPage'
import { MovimientosPage } from './pages/MovimientosPage'
import { ComprasPage } from './pages/ComprasPage'
import { CajaPage } from './pages/CajaPage'
import { ClientesPage } from './pages/ClientesPage'
import { UsuariosPage } from './pages/UsuariosPage'
import { ProveedoresPage } from './pages/ProveedoresPage'
import { ReportesHubPage } from './pages/reportes/ReportesHubPage'
import { ReporteVentasPage } from './pages/reportes/ReporteVentasPage'
import { ReporteComprasPage } from './pages/reportes/ReporteComprasPage'
import { ReporteProductosPage } from './pages/reportes/ReporteProductosPage'
import { ReporteStockPage } from './pages/reportes/ReporteStockPage'
import { ReporteMovimientosPage } from './pages/reportes/ReporteMovimientosPage'
import { ReporteGananciasPage } from './pages/reportes/ReporteGananciasPage'
import { ConfiguracionPage } from './pages/ConfiguracionPage'
import { FinanzasHubPage } from './pages/finanzas/FinanzasHubPage'
import { ConciliacionPage } from './pages/finanzas/ConciliacionPage'
import { CuentasPorPagarPage } from './pages/finanzas/CuentasPorPagarPage'
import { ReportesFinancierosPage } from './pages/finanzas/ReportesFinancierosPage'
import { AlertasPage } from './pages/finanzas/AlertasPage'

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<ProtectedRoute />}>
            <Route element={<AppLayout />}>
              <Route path="/" element={<DashboardPage />} />
              <Route path="/productos" element={<ProductsPage />} />
              <Route path="/categorias" element={<CategoriasPage />} />
              <Route path="/marcas" element={<MarcasPage />} />
              <Route path="/variantes" element={<VariantsPage />} />
              <Route path="/stock" element={<StockPage />} />
              <Route path="/movimientos" element={<MovimientosPage />} />
              <Route path="/ventas" element={<SalesPage />} />
              <Route path="/compras" element={<ComprasPage />} />
              <Route path="/proveedores" element={<ProveedoresPage />} />
              <Route path="/clientes" element={<ClientesPage />} />
              <Route element={<ProtectedRoute roles={['Administrador', 'Vendedor']} />}>
                <Route path="/caja" element={<CajaPage />} />
              </Route>
              <Route path="/reportes" element={<ReportesHubPage />} />
              <Route element={<ProtectedRoute roles={['Administrador', 'EncargadoStock', 'Consulta']} />}>
                <Route path="/finanzas" element={<FinanzasHubPage />} />
                <Route path="/finanzas/cuentas-por-pagar" element={<CuentasPorPagarPage />} />
              </Route>
              <Route element={<ProtectedRoute roles={['Administrador', 'Consulta']} />}>
                <Route path="/finanzas/conciliacion" element={<ConciliacionPage />} />
                <Route path="/finanzas/reportes" element={<ReportesFinancierosPage />} />
                <Route path="/finanzas/alertas" element={<AlertasPage />} />
              </Route>
              <Route element={<ProtectedRoute roles={['Administrador', 'Vendedor', 'Consulta']} />}>
                <Route path="/reportes/ventas" element={<ReporteVentasPage />} />
              </Route>
              <Route element={<ProtectedRoute roles={['Administrador', 'EncargadoStock', 'Consulta']} />}>
                <Route path="/reportes/compras" element={<ReporteComprasPage />} />
                <Route path="/reportes/movimientos" element={<ReporteMovimientosPage />} />
              </Route>
              <Route element={<ProtectedRoute roles={['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta']} />}>
                <Route path="/reportes/productos" element={<ReporteProductosPage />} />
                <Route path="/reportes/stock" element={<ReporteStockPage />} />
              </Route>
              <Route element={<ProtectedRoute roles={['Administrador']} />}>
                <Route path="/reportes/ganancias" element={<ReporteGananciasPage />} />
                <Route path="/configuracion" element={<ConfiguracionPage />} />
                <Route path="/usuarios" element={<UsuariosPage />} />
              </Route>
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Route>
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
