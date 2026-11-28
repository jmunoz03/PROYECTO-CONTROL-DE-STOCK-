import { Bell, Search } from 'lucide-react'
import { useAuth } from '../../context/AuthContext'

interface HeaderProps {
  title: string
  subtitle?: string
}

export function Header({ title, subtitle }: HeaderProps) {
  const { user } = useAuth()
  const initials = user ? `${user.nombre?.[0] ?? ''}${user.apellido?.[0] ?? ''}`.toUpperCase() || 'U' : 'U'

  return (
    <header className="h-[72px] bg-white/80 backdrop-blur border-b border-[var(--firme-border)] px-6 lg:px-8 flex items-center justify-between sticky top-0 z-10">
      <div>
        <h1 className="text-xl font-semibold text-[var(--firme-text)] leading-tight">{title}</h1>
        {subtitle && <p className="text-sm text-[var(--firme-muted)]">{subtitle}</p>}
      </div>

      <div className="flex items-center gap-3">
        <div className="hidden md:flex items-center gap-2 px-3 py-2 rounded-lg border border-[var(--firme-border)] bg-white text-sm text-[var(--firme-muted)] min-w-[220px]">
          <Search size={16} />
          <span>Buscar en el sistema</span>
        </div>
        <button
          type="button"
          className="h-10 w-10 rounded-lg border border-[var(--firme-border)] bg-white flex items-center justify-center text-[var(--firme-muted)] hover:text-[var(--firme-text)]"
          aria-label="Notificaciones"
        >
          <Bell size={18} />
        </button>
        <div className="flex items-center gap-3 pl-3 ml-1 border-l border-[var(--firme-border)]">
          <div className="text-right hidden sm:block">
            <div className="text-sm font-medium text-[var(--firme-text)]">{user ? `${user.nombre} ${user.apellido}` : 'Usuario'}</div>
            <div className="text-xs text-[var(--firme-muted)]">{user?.rol ?? ''}</div>
          </div>
          <div className="h-10 w-10 rounded-full bg-[var(--firme-primary-soft)] text-[var(--firme-primary)] flex items-center justify-center font-semibold">
            {initials}
          </div>
        </div>
      </div>
    </header>
  )
}
