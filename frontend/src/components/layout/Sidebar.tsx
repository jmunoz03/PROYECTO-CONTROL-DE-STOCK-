import { NavLink } from 'react-router-dom'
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
} from 'lucide-react'

const navItems = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/productos', label: 'Productos', icon: Package },
  { to: '/categorias', label: 'Categorías', icon: Tags },
  { to: '/marcas', label: 'Marcas', icon: BadgePercent },
  { to: '/variantes', label: 'Variantes', icon: Layers3 },
  { to: '/stock', label: 'Stock', icon: Boxes },
  { to: '/movimientos', label: 'Movimientos', icon: ArrowLeftRight },
  { to: '/ventas', label: 'Ventas', icon: ShoppingBag },
  { to: '/compras', label: 'Compras', icon: ShoppingCart },
  { to: '/proveedores', label: 'Proveedores', icon: Truck },
  { to: '/clientes', label: 'Clientes', icon: Users },
  { to: '/usuarios', label: 'Usuarios', icon: UserCog },
]

export function Sidebar() {
  return (
    <aside className="w-[260px] shrink-0 bg-[var(--firme-sidebar)] text-white flex flex-col min-h-screen border-r border-white/5">
      <div className="px-6 py-6 border-b border-white/10">
        <div className="flex items-center gap-3">
          <div className="h-10 w-10 rounded-xl bg-[var(--firme-primary)] flex items-center justify-center shadow-sm">
            <Store size={20} />
          </div>
          <div>
            <div className="font-semibold tracking-wide text-[15px]">FIRME38</div>
            <div className="text-xs text-white/60">Sistema de Control de Stock</div>
          </div>
        </div>
      </div>

      <nav className="flex-1 px-3 py-4 space-y-1 overflow-y-auto">
        {navItems.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            className={({ isActive }) =>
              `flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm transition-colors ${
                isActive
                  ? 'bg-[var(--firme-sidebar-active)] text-white'
                  : 'text-white/75 hover:bg-[var(--firme-sidebar-hover)] hover:text-white'
              }`
            }
          >
            <Icon size={18} />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>

      <div className="px-3 py-4 border-t border-white/10">
        <button
          type="button"
          className="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm text-white/75 hover:bg-[var(--firme-sidebar-hover)] hover:text-white transition-colors"
          onClick={() => {}}
        >
          <LogOut size={18} />
          <span>Cerrar sesión</span>
        </button>
      </div>
    </aside>
  )
}