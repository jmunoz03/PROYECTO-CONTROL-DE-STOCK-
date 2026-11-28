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
import { ClientesPage } from './pages/ClientesPage'
import { UsuariosPage } from './pages/UsuariosPage'
import { ProveedoresPage } from './pages/ProveedoresPage'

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
              <Route path="/usuarios" element={<ProtectedRoute roles={['Administrador']} />} >
                <Route index element={<UsuariosPage />} />
              </Route>
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Route>
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
