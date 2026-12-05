import { NavLink, useNavigate } from 'react-router-dom'
import {
  LayoutDashboard,
  Package,
  Tags,
  BadgePercent,
  Layers3,
  Boxes,
  ArrowLeftRight,
  ShoppingBag,
  ShoppingCart,
  Truck,
  Users,
  UserCog,
  LogOut,
  Store,
  Wallet,
  BarChart3,
  Landmark,
  Settings,
  X,
} from 'lucide-react'
import { useAuth } from '../../context/AuthContext'

const navItems = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/productos', label: 'Productos', icon: Package, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/categorias', label: 'Categorías', icon: Tags, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/marcas', label: 'Marcas', icon: BadgePercent, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/variantes', label: 'Variantes', icon: Layers3, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/stock', label: 'Stock', icon: Boxes, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/movimientos', label: 'Movimientos', icon: ArrowLeftRight, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/ventas', label: 'Ventas', icon: ShoppingBag, roles: ['Administrador', 'Vendedor', 'Consulta'] },
  { to: '/compras', label: 'Compras', icon: ShoppingCart, roles: ['Administrador', 'EncargadoStock', 'Consulta'] },
  { to: '/proveedores', label: 'Proveedores', icon: Truck, roles: ['Administrador', 'EncargadoStock', 'Consulta'] },
  { to: '/clientes', label: 'Clientes', icon: Users, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/caja', label: 'Caja', icon: Wallet, roles: ['Administrador', 'Vendedor'] },
  { to: '/reportes', label: 'Reportes', icon: BarChart3, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/finanzas', label: 'Finanzas', icon: Landmark, roles: ['Administrador', 'EncargadoStock', 'Consulta'] },
  { to: '/configuracion', label: 'Configuración', icon: Settings, roles: ['Administrador'] },
  { to: '/usuarios', label: 'Usuarios', icon: UserCog, roles: ['Administrador'] },
]

interface SidebarProps {
  open: boolean
  onClose: () => void
}

export function Sidebar({ open, onClose }: SidebarProps) {
  const { user, logout, hasRole } = useAuth()
  const navigate = useNavigate()

  const visibleItems = navItems.filter((item) => hasRole(...item.roles))

  async function onLogout() {
    await logout()
    navigate('/login', { replace: true })
  }

  return (
    <aside
      className={`w-[280px] max-w-[85vw] shrink-0 bg-[var(--firme-sidebar)] text-white flex flex-col border-r border-white/5 fixed inset-y-0 left-0 z-40 transform transition-transform duration-200 ease-out lg:static lg:translate-x-0 lg:w-[260px] lg:max-w-none lg:min-h-screen ${
        open ? 'translate-x-0' : '-translate-x-full'
      }`}
      aria-label="Navegación principal"
    >
      <div className="px-5 py-5 border-b border-white/10 flex items-center justify-between gap-3">
        <div className="flex items-center gap-3 min-w-0">
          <div className="h-10 w-10 rounded-xl bg-[var(--firme-primary)] flex items-center justify-center shadow-sm shrink-0">
            <Store size={20} />
          </div>
          <div className="min-w-0">
            <div className="font-semibold tracking-wide text-[15px]">FIRME38</div>
            <div className="text-xs text-white/60 truncate">Sistema de Control de Stock</div>
          </div>
        </div>
        <button
          type="button"
          className="lg:hidden h-9 w-9 rounded-lg flex items-center justify-center text-white/70 hover:text-white hover:bg-white/10 shrink-0"
          onClick={onClose}
          aria-label="Cerrar menú"
        >
          <X size={20} />
        </button>
      </div>

      <nav className="flex-1 px-3 py-4 space-y-1 overflow-y-auto">
        {visibleItems.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={onClose}
            className={({ isActive }) =>
              `flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm transition-colors ${
                isActive
                  ? 'bg-[var(--firme-sidebar-active)] text-white'
                  : 'text-white/75 hover:bg-[var(--firme-sidebar-hover)] hover:text-white'
              }`
            }
          >
            <Icon size={18} />
            <span className="truncate">{label}</span>
          </NavLink>
        ))}
      </nav>

      <div className="px-3 py-4 border-t border-white/10">
        <div className="px-3 py-2 text-xs text-white/60 truncate">{user ? `${user.nombre} ${user.apellido}` : ''}</div>
        <button
          type="button"
          className="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm text-white/75 hover:bg-[var(--firme-sidebar-hover)] hover:text-white transition-colors"
          onClick={onLogout}
        >
          <LogOut size={18} />
          <span>Cerrar sesión</span>
        </button>
      </div>
    </aside>
  )
}
