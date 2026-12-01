import { useEffect, useState } from 'react'
import { Save } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { apiGet, apiPut } from '../services/apiClient'

interface ConfiguracionNegocio {
  idConfiguracion?: number | null
  nombreComercial: string
  razonSocial?: string | null
  cuit?: string | null
  direccion?: string | null
  telefono?: string | null
  emailComercial?: string | null
  logoUrl?: string | null
  moneda: string
  zonaHoraria: string
  umbralStockBajo?: number | null
  textoComprobantes?: string | null
  preferenciasReportes?: string | null
  fechaModificacion?: string | null
  usuarioModificacionNombre?: string | null
}

const empty: ConfiguracionNegocio = { nombreComercial: 'Firme38', moneda: 'ARS', zonaHoraria: 'America/Argentina/Buenos_Aires', razonSocial: '', cuit: '', direccion: '', telefono: '', emailComercial: '', logoUrl: '', textoComprobantes: '', preferenciasReportes: '', umbralStockBajo: null }

export function ConfiguracionPage() {
  const [cfg, setCfg] = useState<ConfiguracionNegocio>(empty)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null)

  useEffect(() => {
    ;(async () => {
      try {
        setLoading(true)
        const data = await apiGet<ConfiguracionNegocio>('/api/configuracion')
        setCfg({ ...empty, ...data, umbralStockBajo: data.umbralStockBajo ?? null })
      } catch (e) {
        setMsg({ type: 'err', text: e instanceof Error ? e.message : 'No se pudo cargar la configuración' })
      } finally { setLoading(false) }
    })()
  }, [])

  function set<K extends keyof ConfiguracionNegocio>(k: K, v: ConfiguracionNegocio[K]) { setCfg(prev => ({ ...prev, [k]: v })) }

  async function onSave(e: React.FormEvent) {
    e.preventDefault()
    setMsg(null)
    if (!cfg.nombreComercial.trim()) { setMsg({ type: 'err', text: 'El nombre comercial es obligatorio.' }); return }
    if (!cfg.moneda.trim()) { setMsg({ type: 'err', text: 'La moneda es obligatoria.' }); return }
    if (!cfg.zonaHoraria.trim()) { setMsg({ type: 'err', text: 'La zona horaria es obligatoria.' }); return }
    if (cfg.umbralStockBajo != null && cfg.umbralStockBajo < 0) { setMsg({ type: 'err', text: 'El umbral de stock bajo debe ser >= 0.' }); return }
    try {
      setSaving(true)
      const saved = await apiPut<ConfiguracionNegocio>('/api/configuracion', {
        ...cfg,
        emailComercial: cfg.emailComercial?.trim() || null,
        razonSocial: cfg.razonSocial?.trim() || null,
        cuit: cfg.cuit?.trim() || null,
        direccion: cfg.direccion?.trim() || null,
        telefono: cfg.telefono?.trim() || null,
        logoUrl: cfg.logoUrl?.trim() || null,
        textoComprobantes: cfg.textoComprobantes?.trim() || null,
        preferenciasReportes: cfg.preferenciasReportes?.trim() || null,
        umbralStockBajo: cfg.umbralStockBajo === null || cfg.umbralStockBajo === undefined || (cfg.umbralStockBajo as any) === '' ? null : Number(cfg.umbralStockBajo),
      })
      setCfg({ ...empty, ...saved })
      setMsg({ type: 'ok', text: 'Configuración guardada correctamente.' })
    } catch (e) {
      setMsg({ type: 'err', text: e instanceof Error ? e.message : 'Error al guardar configuración' })
    } finally { setSaving(false) }
  }

  return (
    <>
      <Header title="Configuración" subtitle="Configuración general del negocio (solo Administrador)" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {msg && <div className={`rounded-xl border px-4 py-3 text-sm ${msg.type === 'ok' ? 'border-emerald-200 bg-emerald-50 text-emerald-700' : 'border-red-200 bg-red-50 text-red-700'}`}>{msg.text}</div>}
        <Panel title="Datos del negocio" subtitle="Estos datos se usan en reportes y exportaciones. No se exponen secretos técnicos.">
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando...</div> : (
            <form className="space-y-4" onSubmit={onSave}>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                <label className="text-sm"><span className="text-[var(--firme-muted)]">Nombre comercial *</span><input className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.nombreComercial} onChange={e => set('nombreComercial', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">Razón social</span><input className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.razonSocial ?? ''} onChange={e => set('razonSocial', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">CUIT</span><input className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.cuit ?? ''} onChange={e => set('cuit', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">Dirección</span><input className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.direccion ?? ''} onChange={e => set('direccion', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">Teléfono</span><input className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.telefono ?? ''} onChange={e => set('telefono', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">Email comercial</span><input type="email" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.emailComercial ?? ''} onChange={e => set('emailComercial', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">URL logo</span><input className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.logoUrl ?? ''} onChange={e => set('logoUrl', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">Moneda *</span><input className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.moneda} onChange={e => set('moneda', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">Zona horaria reportes *</span><input className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.zonaHoraria} onChange={e => set('zonaHoraria', e.target.value)} /></label>
                <label className="text-sm"><span className="text-[var(--firme-muted)]">Umbral alertas stock (opcional)</span><input type="number" min={0} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.umbralStockBajo ?? ''} onChange={e => set('umbralStockBajo', e.target.value === '' ? null : Number(e.target.value))} /></label>
              </div>
              <label className="text-sm block"><span className="text-[var(--firme-muted)]">Texto de comprobantes</span><textarea rows={2} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.textoComprobantes ?? ''} onChange={e => set('textoComprobantes', e.target.value)} /></label>
              <label className="text-sm block"><span className="text-[var(--firme-muted)]">Preferencias generales de reportes</span><textarea rows={2} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" value={cfg.preferenciasReportes ?? ''} onChange={e => set('preferenciasReportes', e.target.value)} /></label>
              <div className="text-xs text-[var(--firme-muted)]">Última modificación: {cfg.fechaModificacion ? new Date(cfg.fechaModificacion).toLocaleString('es-AR') : '-'} {cfg.usuarioModificacionNombre ? `por ${cfg.usuarioModificacionNombre}` : ''}</div>
              <div className="flex justify-end"><button type="submit" disabled={saving} className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium disabled:opacity-60"><Save size={16} /> {saving ? 'Guardando...' : 'Guardar configuración'}</button></div>
            </form>
          )}
        </Panel>
      </main>
    </>
  )
}
