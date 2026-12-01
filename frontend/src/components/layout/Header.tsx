import { Menu } from 'lucide-react'
import { useAuth } from '../../context/AuthContext'
import { useLayout } from './LayoutContext'
import { GlobalSearch } from './GlobalSearch'
import { NotificationBell } from './NotificationBell'

interface HeaderProps {
  title: string
  subtitle?: string
}

export function Header({ title, subtitle }: HeaderProps) {
  const { user } = useAuth()
  const { openSidebar } = useLayout()
  const initials = user ? `${user.nombre?.[0] ?? ''}${user.apellido?.[0] ?? ''}`.toUpperCase() || 'U' : 'U'

  return (
    <header className="min-h-[72px] bg-white/90 backdrop-blur border-b border-[var(--firme-border)] px-4 sm:px-6 lg:px-8 py-3 flex items-center justify-between gap-3 sticky top-0 z-20">
      <div className="flex items-center gap-3 min-w-0">
        <button
          type="button"
          className="lg:hidden h-10 w-10 shrink-0 rounded-lg border border-[var(--firme-border)] bg-white flex items-center justify-center text-[var(--firme-muted)] hover:text-[var(--firme-text)]"
          aria-label="Abrir menú"
          onClick={openSidebar}
        >
          <Menu size={20} />
        </button>
        <div className="min-w-0">
          <h1 className="text-lg sm:text-xl font-semibold text-[var(--firme-text)] leading-tight truncate">{title}</h1>
          {subtitle && <p className="text-sm text-[var(--firme-muted)] truncate sm:whitespace-normal">{subtitle}</p>}
        </div>
      </div>

      <div className="flex items-center gap-2 sm:gap-3 shrink-0">
        <GlobalSearch />
        <NotificationBell />
        <div className="flex items-center gap-2 sm:gap-3 sm:pl-3 sm:ml-1 sm:border-l border-[var(--firme-border)]">
          <div className="text-right hidden sm:block">
            <div className="text-sm font-medium text-[var(--firme-text)] max-w-[160px] truncate">{user ? `${user.nombre} ${user.apellido}` : 'Usuario'}</div>
            <div className="text-xs text-[var(--firme-muted)]">{user?.rol ?? ''}</div>
          </div>
          <div className="h-10 w-10 rounded-full bg-[var(--firme-primary-soft)] text-[var(--firme-primary)] flex items-center justify-center font-semibold shrink-0">
            {initials}
          </div>
        </div>
      </div>
    </header>
  )
}
