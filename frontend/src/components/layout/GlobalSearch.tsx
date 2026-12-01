import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Loader2, Search, X } from 'lucide-react'
import { buscarGlobal } from '../../services/busquedaService'
import type { BusquedaGlobalResponse } from '../../types/busqueda'

function tipoLabel(tipo: string) {
  const map: Record<string, string> = {
    PRODUCTO: 'Producto', VARIANTE: 'Variante', CATEGORIA: 'Categoría', MARCA: 'Marca',
    CLIENTE: 'Cliente', PROVEEDOR: 'Proveedor', VENTA: 'Venta', COMPRA: 'Compra',
  }
  return map[tipo] ?? tipo
}

export function GlobalSearch() {
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [q, setQ] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<BusquedaGlobalResponse | null>(null)
  const wrapRef = useRef<HTMLDivElement | null>(null)
  const inputRef = useRef<HTMLInputElement | null>(null)
  const mobileInputRef = useRef<HTMLInputElement | null>(null)
  const reqRef = useRef(0)

  useEffect(() => {
    function onDoc(e: MouseEvent) {
      if (!wrapRef.current?.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('mousedown', onDoc)
    return () => document.removeEventListener('mousedown', onDoc)
  }, [])

  useEffect(() => {
    function onKey(e: KeyboardEvent) {
      if (e.key === 'Escape') setOpen(false)
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [])

  useEffect(() => {
    const term = q.trim()
    if (term.length < 2 && !/^\d+$/.test(term)) {
      setResult(null)
      setError(null)
      setLoading(false)
      return
    }
    setLoading(true)
    setError(null)
    const current = ++reqRef.current
    const t = window.setTimeout(async () => {
      try {
        const res = await buscarGlobal(term, 5)
        if (reqRef.current !== current) return
        setResult(res)
      } catch (e) {
        if (reqRef.current !== current) return
        setError(e instanceof Error ? e.message : 'No se pudo realizar la búsqueda.')
        setResult(null)
      } finally {
        if (reqRef.current === current) setLoading(false)
      }
    }, 300)
    return () => window.clearTimeout(t)
  }, [q])

  function closeAndReset() {
    setOpen(false)
  }

  function go(ruta: string) {
    navigate(ruta)
    setOpen(false)
  }

  const hasQuery = q.trim().length >= 2 || /^\d+$/.test(q.trim())
  const grupos = result?.grupos ?? []

  return (
    <div ref={wrapRef} className="relative">
      <div className="hidden md:flex items-center gap-2 px-3 py-2 rounded-lg border border-[var(--firme-border)] bg-white text-sm text-[var(--firme-muted)] min-w-[260px] focus-within:ring-2 focus-within:ring-[var(--firme-primary-soft)]">
        <Search size={16} className="shrink-0" />
        <input
          ref={inputRef}
          value={q}
          onChange={(e) => { setQ(e.target.value); setOpen(true) }}
          onFocus={() => setOpen(true)}
          placeholder="Buscar en el sistema"
          className="w-full bg-transparent outline-none text-[var(--firme-text)] placeholder:text-[var(--firme-muted)]"
          aria-label="Buscar en el sistema"
        />
        {loading ? <Loader2 size={15} className="animate-spin shrink-0" /> : q ? (
          <button type="button" onClick={() => { setQ(''); setResult(null); inputRef.current?.focus() }} aria-label="Limpiar búsqueda" className="text-[var(--firme-muted)] hover:text-[var(--firme-text)]"><X size={15} /></button>
        ) : null}
      </div>

      <button
        type="button"
        className="md:hidden h-10 w-10 rounded-lg border border-[var(--firme-border)] bg-white flex items-center justify-center text-[var(--firme-muted)] hover:text-[var(--firme-text)]"
        aria-label="Buscar"
        onClick={() => { setOpen(true); setTimeout(() => mobileInputRef.current?.focus(), 50) }}
      >
        <Search size={18} />
      </button>

      {open && (
        <>
          <div className="md:hidden fixed inset-0 z-40 bg-black/30" onClick={closeAndReset} />
          <div className="fixed md:absolute left-3 right-3 md:left-auto md:right-0 top-[76px] md:top-full mt-0 md:mt-2 z-50 md:w-[420px] bg-white border border-[var(--firme-border)] rounded-xl shadow-lg overflow-hidden">
            <div className="p-3 border-b border-[var(--firme-border)] md:hidden">
              <div className="flex items-center gap-2 px-3 py-2 rounded-lg border border-[var(--firme-border)] bg-white text-sm">
                <Search size={16} className="text-[var(--firme-muted)] shrink-0" />
                <input
                  ref={mobileInputRef}
                  value={q}
                  onChange={(e) => setQ(e.target.value)}
                  autoFocus
                  placeholder="Buscar productos, SKU, clientes, ventas..."
                  className="w-full bg-transparent outline-none text-[var(--firme-text)]"
                  aria-label="Buscar en el sistema"
                />
                {loading ? <Loader2 size={15} className="animate-spin text-[var(--firme-muted)]" /> : q ? <button type="button" onClick={() => { setQ(''); setResult(null) }} aria-label="Limpiar"><X size={15} /></button> : null}
              </div>
            </div>
            <div className="max-h-[min(70vh,480px)] overflow-y-auto p-2">
              {!hasQuery && <p className="px-3 py-6 text-sm text-[var(--firme-muted)] text-center">Escribí al menos 2 caracteres para buscar.</p>}
              {hasQuery && loading && <p className="px-3 py-6 text-sm text-[var(--firme-muted)] text-center">Buscando...</p>}
              {hasQuery && !loading && error && <p className="px-3 py-6 text-sm text-red-600 text-center">{error}</p>}
              {hasQuery && !loading && !error && grupos.length === 0 && <p className="px-3 py-6 text-sm text-[var(--firme-muted)] text-center">No se encontraron resultados para “{q.trim()}”.</p>}
              {!loading && !error && grupos.map((g) => (
                <div key={g.tipo} className="mb-2 last:mb-0">
                  <div className="px-3 py-1.5 text-[11px] font-semibold uppercase tracking-wide text-[var(--firme-muted)]">{g.label}</div>
                  {g.items.map((item) => (
                    <button
                      key={`${item.tipo}-${item.id}`}
                      type="button"
                      onClick={() => go(item.ruta)}
                      className="w-full text-left px-3 py-2 rounded-lg hover:bg-[var(--firme-surface-alt)] transition-colors"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-sm font-medium text-[var(--firme-text)] truncate">{item.titulo}</span>
                        <span className="text-[10px] px-1.5 py-0.5 rounded bg-[var(--firme-surface-alt)] text-[var(--firme-muted)] shrink-0">{tipoLabel(item.tipo)}</span>
                      </div>
                      {item.subtitulo && <div className="text-xs text-[var(--firme-muted)] truncate mt-0.5">{item.subtitulo}</div>}
                    </button>
                  ))}
                </div>
              ))}
            </div>
          </div>
        </>
      )}
    </div>
  )
}
