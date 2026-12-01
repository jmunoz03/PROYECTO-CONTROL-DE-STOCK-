import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Bell, CheckCheck, ExternalLink, Loader2, RefreshCw } from 'lucide-react'
import { useAuth } from '../../context/AuthContext'
import { getLeidas, listarNotificaciones, marcarLeida, marcarTodasLeidas, obtenerResumenNotificaciones } from '../../services/notificacionService'
import type { Notificacion } from '../../types/notificacion'
import { formatDateTime } from '../../utils/format'

const POLL_MS = 60000

function prioridadClase(p: string) {
  if (p === 'CRITICA') return 'bg-red-100 text-red-700'
  if (p === 'ALTA') return 'bg-amber-100 text-amber-700'
  if (p === 'MEDIA') return 'bg-blue-100 text-blue-700'
  return 'bg-gray-100 text-gray-700'
}

function tipoLabel(t: string) {
  if (t === 'SIN_STOCK') return 'Sin stock'
  if (t === 'STOCK_BAJO') return 'Stock bajo'
  if (t === 'COMPRA_PENDIENTE') return 'Compra pendiente'
  return t
}

export function NotificationBell() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [items, setItems] = useState<Notificacion[]>([])
  const [leidas, setLeidas] = useState<Set<string>>(new Set())
  const [badge, setBadge] = useState(0)
  const wrapRef = useRef<HTMLDivElement | null>(null)

  const userId = user?.id

  const refreshLeidas = useCallback(() => {
    if (!userId) { setLeidas(new Set()); return new Set<string>() }
    const next = getLeidas(userId)
    setLeidas(next)
    return next
  }, [userId])

  const cargar = useCallback(async (silent = false) => {
    if (!userId) return
    if (!silent) setLoading(true)
    setError(null)
    try {
      const [list, resumen] = await Promise.all([listarNotificaciones(30), obtenerResumenNotificaciones()])
      const currentLeidas = getLeidas(userId)
      setItems(list)
      setLeidas(currentLeidas)
      const unread = list.filter((n) => !currentLeidas.has(n.clave)).length
      // badge uses unread among fetched; resumen.pendientes is total operational pending. Prefer unread.
      setBadge(unread > 0 ? unread : 0)
      // If there are pending operational items not in list due to limit, keep at least resumen? limit 30 should cover.
      if (list.length === 0) setBadge(0)
      // ensure badge reflects actual unread; resumen used as sanity not override.
      void resumen
    } catch (e) {
      if (!silent) setError(e instanceof Error ? e.message : 'No se pudieron cargar las notificaciones.')
    } finally {
      if (!silent) setLoading(false)
    }
  }, [userId])

  useEffect(() => { refreshLeidas() }, [refreshLeidas])

  useEffect(() => {
    if (!userId) return
    void cargar(true)
    const t = window.setInterval(() => { void cargar(true) }, POLL_MS)
    const onFocus = () => { void cargar(true) }
    window.addEventListener('focus', onFocus)
    return () => { window.clearInterval(t); window.removeEventListener('focus', onFocus) }
  }, [userId, cargar])

  useEffect(() => {
    function onDoc(e: MouseEvent) {
      if (!wrapRef.current?.contains(e.target as Node)) setOpen(false)
    }
    function onKey(e: KeyboardEvent) { if (e.key === 'Escape') setOpen(false) }
    document.addEventListener('mousedown', onDoc)
    document.addEventListener('keydown', onKey)
    return () => { document.removeEventListener('mousedown', onDoc); document.removeEventListener('keydown', onKey) }
  }, [])

  const unreadCount = useMemo(() => items.filter((n) => !leidas.has(n.clave)).length, [items, leidas])

  useEffect(() => { setBadge(unreadCount) }, [unreadCount])

  async function toggleOpen() {
    const next = !open
    setOpen(next)
    if (next) await cargar(false)
  }

  function onMarcarLeida(clave: string) {
    if (!userId) return
    const next = marcarLeida(userId, clave)
    setLeidas(new Set(next))
  }

  function onMarcarTodas() {
    if (!userId) return
    const next = marcarTodasLeidas(userId, items.map((i) => i.clave))
    setLeidas(new Set(next))
  }

  function ir(n: Notificacion) {
    if (userId) onMarcarLeida(n.clave)
    setOpen(false)
    navigate(n.ruta)
  }

  return (
    <div ref={wrapRef} className="relative">
      <button
        type="button"
        className="relative h-10 w-10 rounded-lg border border-[var(--firme-border)] bg-white flex items-center justify-center text-[var(--firme-muted)] hover:text-[var(--firme-text)]"
        aria-label="Notificaciones"
        aria-haspopup="dialog"
        aria-expanded={open}
        onClick={() => void toggleOpen()}
      >
        <Bell size={18} />
        {badge > 0 && (
          <span className="absolute -top-1 -right-1 min-w-[20px] h-5 px-1 rounded-full bg-red-600 text-white text-[10px] font-semibold flex items-center justify-center">
            {badge > 99 ? '99+' : badge}
          </span>
        )}
      </button>

      {open && (
        <div className="fixed sm:absolute left-3 right-3 sm:left-auto sm:right-0 top-[76px] sm:top-full mt-0 sm:mt-2 z-50 sm:w-[390px] bg-white border border-[var(--firme-border)] rounded-xl shadow-lg overflow-hidden">
          <div className="px-4 py-3 border-b border-[var(--firme-border)] flex items-center justify-between gap-2">
            <div>
              <div className="text-sm font-semibold text-[var(--firme-text)]">Notificaciones</div>
              <div className="text-xs text-[var(--firme-muted)]">{unreadCount} sin leer</div>
            </div>
            <div className="flex items-center gap-1">
              <button type="button" className="p-2 rounded-md hover:bg-[var(--firme-surface-alt)] text-[var(--firme-muted)]" title="Actualizar" aria-label="Actualizar notificaciones" onClick={() => void cargar(false)}>
                <RefreshCw size={15} className={loading ? 'animate-spin' : ''} />
              </button>
              <button type="button" className="p-2 rounded-md hover:bg-[var(--firme-surface-alt)] text-[var(--firme-muted)]" title="Marcar todas como leídas" aria-label="Marcar todas como leídas" onClick={onMarcarTodas} disabled={items.length === 0}>
                <CheckCheck size={15} />
              </button>
            </div>
          </div>

          <div className="max-h-[min(70vh,460px)] overflow-y-auto">
            {loading && items.length === 0 && <div className="px-4 py-8 text-sm text-[var(--firme-muted)] flex items-center justify-center gap-2"><Loader2 size={16} className="animate-spin" /> Cargando...</div>}
            {!loading && error && <div className="px-4 py-8 text-sm text-red-600 text-center">{error}</div>}
            {!loading && !error && items.length === 0 && <div className="px-4 py-8 text-sm text-[var(--firme-muted)] text-center">No hay notificaciones pendientes.</div>}
            {items.map((n) => {
              const leida = leidas.has(n.clave)
              return (
                <div key={n.clave} className={`px-4 py-3 border-b last:border-b-0 border-[var(--firme-border)] ${leida ? 'bg-white' : 'bg-[var(--firme-primary-soft)]/20'}`}>
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <span className={`text-[10px] px-1.5 py-0.5 rounded font-medium ${prioridadClase(n.prioridad)}`}>{tipoLabel(n.tipo)}</span>
                        {!leida && <span className="text-[10px] px-1.5 py-0.5 rounded bg-[var(--firme-primary)] text-white">Nueva</span>}
                      </div>
                      <div className="text-sm font-medium text-[var(--firme-text)] mt-1">{n.titulo}</div>
                      <div className="text-xs text-[var(--firme-muted)] mt-0.5 leading-snug">{n.descripcion}</div>
                      <div className="text-[11px] text-[var(--firme-muted)] mt-1">{n.fecha ? formatDateTime(n.fecha) : 'Estado actual'}</div>
                    </div>
                  </div>
                  <div className="mt-2 flex items-center gap-2">
                    <button type="button" className="text-xs px-2.5 py-1.5 rounded-md border border-[var(--firme-border)] hover:bg-[var(--firme-surface-alt)] inline-flex items-center gap-1" onClick={() => ir(n)}>
                      <ExternalLink size={13} /> Ver
                    </button>
                    {!leida && (
                      <button type="button" className="text-xs px-2.5 py-1.5 rounded-md text-[var(--firme-muted)] hover:text-[var(--firme-text)] hover:bg-[var(--firme-surface-alt)]" onClick={() => onMarcarLeida(n.clave)}>
                        Marcar leída
                      </button>
                    )}
                  </div>
                </div>
              )
            })}
          </div>
        </div>
      )}
    </div>
  )
}
