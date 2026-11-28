import { useEffect, useState, type FormEvent } from 'react'
import { AlertCircle, X } from 'lucide-react'
import type { ColorResponse, ProductoResponse, SegmentoResponse, TalleResponse, VarianteProductoRequest, VarianteProductoResponse } from '../types'

type Props = {
  open: boolean
  onClose: () => void
  onSubmit: (request: VarianteProductoRequest) => Promise<void>
  saving: boolean
  error: string | null
  productos: ProductoResponse[]
  segmentos: SegmentoResponse[]
  talles: TalleResponse[]
  colores: ColorResponse[]
  initialProductoId?: number | null
  editing?: VarianteProductoResponse | null
}

export function VariantFormModal({
  open,
  onClose,
  onSubmit,
  saving,
  error,
  productos,
  segmentos,
  talles,
  colores,
  initialProductoId,
  editing,
}: Props) {
  const [productoId, setProductoId] = useState('')
  const [segmentoId, setSegmentoId] = useState('')
  const [talleId, setTalleId] = useState('')
  const [colorId, setColorId] = useState('')
  const [sku, setSku] = useState('')
  const [precioVenta, setPrecioVenta] = useState('')
  const [stockMinimo, setStockMinimo] = useState('0')
  const [localError, setLocalError] = useState<string | null>(null)

  useEffect(() => {
    if (!open) return
    if (editing) {
      setProductoId(String(editing.productoId))
      setSegmentoId(String(editing.segmentoId))
      setTalleId(String(editing.talleId))
      setColorId(String(editing.colorId))
      setSku(editing.sku ?? '')
      setPrecioVenta(String(editing.precioVenta ?? ''))
      setStockMinimo(String(editing.stockMinimo ?? 0))
    } else {
      setProductoId(initialProductoId ? String(initialProductoId) : '')
      setSegmentoId('')
      setTalleId('')
      setColorId('')
      setSku('')
      setPrecioVenta('')
      setStockMinimo('0')
    }
    setLocalError(null)
  }, [open, editing, initialProductoId])

  if (!open) return null

  const title = editing ? 'Editar variante' : 'Nueva variante'
  const fixedProduct = !editing && !!initialProductoId

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    if (saving) return
    setLocalError(null)

    const skuNorm = sku.trim()
    const precioNorm = precioVenta.trim().replace(',', '.')
    const stockMinNorm = stockMinimo.trim()

    if (!productoId) return setLocalError('El producto es obligatorio.')
    if (!segmentoId) return setLocalError('El segmento es obligatorio.')
    if (!talleId) return setLocalError('El talle es obligatorio.')
    if (!colorId) return setLocalError('El color es obligatorio.')
    if (!skuNorm) return setLocalError('El SKU es obligatorio.')
    if (skuNorm.length > 30) return setLocalError('El SKU no puede superar los 30 caracteres.')
    if (!precioNorm) return setLocalError('El precio de venta es obligatorio.')
    const precio = Number(precioNorm)
    if (!Number.isFinite(precio) || precio < 0) return setLocalError('El precio de venta debe ser mayor o igual a 0.')
    if (stockMinNorm === '') return setLocalError('El stock mínimo es obligatorio.')
    const stockMin = Number(stockMinNorm)
    if (!Number.isInteger(stockMin) || stockMin < 0) return setLocalError('El stock mínimo debe ser un entero mayor o igual a 0.')

    await onSubmit({
      productoId: Number(productoId),
      segmentoId: Number(segmentoId),
      talleId: Number(talleId),
      colorId: Number(colorId),
      sku: skuNorm,
      precioVenta: precio,
      stockMinimo: stockMin,
    })
  }

  const msg = localError || error

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/35" onClick={() => !saving && onClose()}>
      <div className="w-full max-w-2xl bg-white rounded-2xl border border-[var(--firme-border)] shadow-xl max-h-[90vh] overflow-hidden" onClick={e => e.stopPropagation()}>
        <div className="px-5 py-4 border-b border-[var(--firme-border)] flex items-start justify-between gap-4">
          <div>
            <h3 className="text-lg font-semibold text-[var(--firme-text)]">{title}</h3>
            <p className="text-sm text-[var(--firme-muted)]">{editing ? 'Modificá los atributos editables. El stock actual no se modifica desde aquí.' : 'Completá los datos de la variante. El stock inicial será 0 y se gestiona por movimientos/stock.'}</p>
          </div>
          <button type="button" onClick={onClose} disabled={saving} className="p-2 rounded-lg hover:bg-[var(--firme-bg-soft)] text-[var(--firme-muted)] disabled:opacity-50">
            <X size={18} />
          </button>
        </div>
        <form className="p-5 overflow-auto max-h-[calc(90vh-140px)] space-y-4" onSubmit={handleSubmit}>
          {msg && (
            <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700 flex items-start gap-2">
              <AlertCircle size={16} className="mt-0.5 shrink-0" />
              <span>{msg}</span>
            </div>
          )}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <label className="text-sm sm:col-span-2">
              <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Producto <span className="text-red-500">*</span></span>
              <select value={productoId} onChange={e => setProductoId(e.target.value)} disabled={fixedProduct || saving} required className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm disabled:bg-gray-50">
                <option value="">Seleccionar producto</option>
                {productos.map(p => <option key={p.id} value={String(p.id)}>{p.nombre}</option>)}
              </select>
            </label>
            <label className="text-sm">
              <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Segmento <span className="text-red-500">*</span></span>
              <select value={segmentoId} onChange={e => setSegmentoId(e.target.value)} disabled={saving} required className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm">
                <option value="">Seleccionar segmento</option>
                {segmentos.map(s => <option key={s.id} value={String(s.id)}>{s.nombre}</option>)}
              </select>
            </label>
            <label className="text-sm">
              <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Talle <span className="text-red-500">*</span></span>
              <select value={talleId} onChange={e => setTalleId(e.target.value)} disabled={saving} required className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm">
                <option value="">Seleccionar talle</option>
                {talles.map(t => <option key={t.id} value={String(t.id)}>{t.descripcion}</option>)}
              </select>
            </label>
            <label className="text-sm">
              <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Color <span className="text-red-500">*</span></span>
              <select value={colorId} onChange={e => setColorId(e.target.value)} disabled={saving} required className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm">
                <option value="">Seleccionar color</option>
                {colores.map(c => <option key={c.id} value={String(c.id)}>{c.nombre}</option>)}
              </select>
            </label>
            <label className="text-sm">
              <span className="block mb-1.5 font-medium text-[var(--firme-text)]">SKU <span className="text-red-500">*</span></span>
              <input value={sku} onChange={e => setSku(e.target.value)} maxLength={30} required disabled={saving} placeholder="Ej: REM-OVR-M-NEG" className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" />
            </label>
            <label className="text-sm">
              <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Precio de venta <span className="text-red-500">*</span></span>
              <input type="number" min="0" step="0.01" value={precioVenta} onChange={e => setPrecioVenta(e.target.value)} required disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" />
            </label>
            <label className="text-sm">
              <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Stock mínimo <span className="text-red-500">*</span></span>
              <input type="number" min="0" step="1" value={stockMinimo} onChange={e => setStockMinimo(e.target.value)} required disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" />
            </label>
            {editing && (
              <div className="text-sm sm:col-span-2 rounded-lg bg-[var(--firme-bg-soft)] border border-[var(--firme-border)] px-3 py-2 text-[var(--firme-muted)]">
                Stock actual: <span className="font-medium text-[var(--firme-text)]">{editing.stockActual}</span> (gestionado por movimientos de stock, no editable aquí).
              </div>
            )}
          </div>
          <div className="flex flex-col-reverse sm:flex-row justify-end gap-2 pt-2 border-t border-[var(--firme-border)]">
            <button type="button" onClick={onClose} disabled={saving} className="px-4 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm font-medium hover:bg-[var(--firme-bg-soft)] disabled:opacity-50">Cancelar</button>
            <button type="submit" disabled={saving} className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95 disabled:opacity-60">
              {saving ? 'Guardando...' : (editing ? 'Guardar cambios' : 'Crear variante')}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
