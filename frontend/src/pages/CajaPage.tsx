import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import {
  AlertTriangle,
  ArrowLeftRight,
  Banknote,
  CheckCircle2,
  ClipboardList,
  CreditCard,
  HandCoins,
  History,
  Landmark,
  LockKeyhole,
  Plus,
  RefreshCw,
  Scale,
  ShoppingCart,
  Trash2,
  Wallet,
} from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { StatCard } from '../components/ui/StatCard'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { useAuth } from '../context/AuthContext'
import { getUsuarios } from '../services/usuarioService'
import { cajaFinancieroService } from '../services/cajaFinancieroService'
import { formatCurrency, formatDateTime } from '../utils/format'
import type {
  ArqueoCaja,
  Balance,
  BalanceItem,
  Caja,
  CategoriaGasto,
  CuentaFinanciera,
  DetalleArqueoRequest,
  Gasto,
  HistorialSesion,
  MedioPago,
  MovimientoFinanciero,
  SesionCaja,
  SesionDetalle,
  SesionResumen,
  TraspasoCaja,
  VentaCobro,
} from '../types/cajaFinanciero'
import type { UsuarioResponse } from '../types'

type Tab = 'resumen' | 'operar' | 'movimientos' | 'gastos' | 'arqueo' | 'historial' | 'balance'
type Notice = { type: 'success' | 'error'; text: string } | null

interface Catalogos {
  cajas: Caja[]
  cuentas: CuentaFinanciera[]
  medios: MedioPago[]
  categorias: CategoriaGasto[]
  usuarios: UsuarioResponse[]
}

interface TabProps {
  sesion: SesionCaja | null
  sesionesAbiertas: SesionCaja[]
  catalogos: Catalogos
  isAdmin: boolean
  usuarioId: number
  refreshKey: number
  onDone: (notice: NonNullable<Notice>, selectSesionId?: number) => void
  goto: (tab: Tab) => void
}

const inputClass =
  'w-full rounded-lg border border-[var(--firme-border)] bg-white px-3 py-2 text-sm text-[var(--firme-text)] focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/30'
const labelClass = 'block text-xs font-medium text-[var(--firme-muted)] mb-1'
const buttonPrimary =
  'inline-flex items-center justify-center gap-2 rounded-lg bg-[var(--firme-primary)] px-3 py-2 text-sm font-medium text-white hover:brightness-95 disabled:opacity-60'
const buttonSecondary =
  'inline-flex items-center justify-center gap-2 rounded-lg border border-[var(--firme-border)] bg-white px-3 py-2 text-sm hover:bg-gray-50 disabled:opacity-60'
const tableClass = 'w-full text-sm min-w-[720px]'
const thClass = 'text-left text-xs font-semibold uppercase tracking-wide text-[var(--firme-muted)] px-3 py-2 border-b border-[var(--firme-border)]'
const tdClass = 'px-3 py-2 border-b border-[var(--firme-border)]/60 align-top'

function nuevaClave(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}

function hoyISO(): string {
  return new Date().toISOString().slice(0, 10)
}

function inicioMesISO(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-01`
}

function Campo({ label, children }: { label: string; children: ReactNode }) {
  return (
    <label className="block min-w-0">
      <span className={labelClass}>{label}</span>
      {children}
    </label>
  )
}

function Aviso({ notice }: { notice: Notice }) {
  if (!notice) return null
  const ok = notice.type === 'success'
  return (
    <div
      className={`rounded-xl border px-4 py-3 text-sm flex items-start gap-2 ${
        ok ? 'border-emerald-200 bg-emerald-50 text-emerald-800' : 'border-red-200 bg-red-50 text-red-700'
      }`}
    >
      {ok ? <CheckCircle2 size={18} className="shrink-0" /> : <AlertTriangle size={18} className="shrink-0" />}
      <span>{notice.text}</span>
    </div>
  )
}

function TabButton({ active, onClick, icon: Icon, children }: {
  active: boolean
  onClick: () => void
  icon: typeof Wallet
  children: ReactNode
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`inline-flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-colors whitespace-nowrap ${
        active
          ? 'bg-[var(--firme-primary)] text-white'
          : 'bg-white border border-[var(--firme-border)] text-[var(--firme-text)] hover:bg-gray-50'
      }`}
    >
      <Icon size={16} />
      {children}
    </button>
  )
}

function Cargando({ text = 'Cargando...' }: { text?: string }) {
  return (
    <div className="rounded-xl border border-[var(--firme-border)] bg-white px-4 py-8 text-center text-sm text-[var(--firme-muted)]">
      {text}
    </div>
  )
}

/* ===================================================================== */
/* Resumen / apertura                                                    */
/* ===================================================================== */

function ResumenTab({ sesion, catalogos, refreshKey, onDone, goto }: TabProps) {
  const [resumen, setResumen] = useState<SesionResumen | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [idCaja, setIdCaja] = useState<number>(0)
  const [importeInicial, setImporteInicial] = useState('0')
  const [observaciones, setObservaciones] = useState('')
  const [saving, setSaving] = useState(false)

  const cajasActivas = useMemo(
    () => catalogos.cajas.filter((c) => c.estado === 'ACTIVA'),
    [catalogos.cajas],
  )

  useEffect(() => {
    if (!idCaja && cajasActivas.length > 0) setIdCaja(cajasActivas[0].id)
  }, [cajasActivas, idCaja])

  useEffect(() => {
    if (!sesion) {
      setResumen(null)
      return
    }
    let active = true
    setLoading(true)
    setError(null)
    cajaFinancieroService
      .resumenSesion(sesion.id)
      .then((data) => { if (active) setResumen(data) })
      .catch((e) => { if (active) setError(e instanceof Error ? e.message : 'Error cargando el resumen') })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [sesion, refreshKey])

  async function abrirSesion() {
    if (!idCaja) {
      onDone({ type: 'error', text: 'Seleccioná una caja para abrir.' })
      return
    }
    try {
      setSaving(true)
      const res = await cajaFinancieroService.abrirSesion({
        idCaja,
        importeInicial: Number(importeInicial) || 0,
        observaciones: observaciones.trim() || null,
        claveIdempotencia: nuevaClave('OPEN'),
      })
      setImporteInicial('0')
      setObservaciones('')
      onDone({ type: 'success', text: res.mensaje || 'Sesión de caja abierta.' }, Number(res.id))
    } catch (e) {
      onDone({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo abrir la sesión' })
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="space-y-4 sm:space-y-6">
      {error && (
        <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>
      )}

      {sesion && (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
            <StatCard
              title="Efectivo esperado"
              value={loading ? '...' : formatCurrency(resumen?.efectivoEsperado ?? 0)}
              detail="Fondo inicial + ingresos - egresos de efectivo"
              icon={Wallet}
            />
            <StatCard
              title="Ingresos de la sesión"
              value={loading ? '...' : formatCurrency(resumen?.ingresos ?? 0)}
              detail={`${resumen?.cantidadMovimientos ?? 0} movimientos confirmados de efectivo`}
              icon={HandCoins}
              tone="success"
            />
            <StatCard
              title="Egresos de la sesión"
              value={loading ? '...' : formatCurrency(resumen?.egresos ?? 0)}
              detail={`Retiros ${formatCurrency(resumen?.retiros ?? 0)} · Gastos ${formatCurrency(resumen?.gastos ?? 0)}`}
              icon={ShoppingCart}
              tone="warning"
            />
            <StatCard
              title="Ventas cobradas"
              value={loading ? '...' : formatCurrency(resumen?.ventasCobradas ?? 0)}
              detail={`${resumen?.cantidadCobros ?? 0} cobros confirmados`}
              icon={CreditCard}
            />
          </div>

          <div className="grid grid-cols-1 xl:grid-cols-2 gap-4 sm:gap-6">
            <Panel
              title={`Sesión #${sesion.id} · ${sesion.cajaNombre}`}
              subtitle="Datos de la sesión abierta"
              action={
                <div className="flex gap-2">
                  <button type="button" className={buttonSecondary} onClick={() => goto('operar')}>Operar</button>
                  <button type="button" className={buttonSecondary} onClick={() => goto('arqueo')}>Arqueo / cierre</button>
                </div>
              }
            >
              <dl className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-sm">
                <div><dt className="text-xs text-[var(--firme-muted)]">Estado</dt><dd className="mt-1"><StatusBadge value={sesion.estado} /></dd></div>
                <div><dt className="text-xs text-[var(--firme-muted)]">Usuario de apertura</dt><dd className="mt-1 font-medium">{sesion.usuarioApertura}</dd></div>
                <div><dt className="text-xs text-[var(--firme-muted)]">Fecha de apertura</dt><dd className="mt-1 font-medium">{formatDateTime(sesion.fechaApertura)}</dd></div>
                <div><dt className="text-xs text-[var(--firme-muted)]">Fondo inicial</dt><dd className="mt-1 font-medium">{formatCurrency(sesion.importeInicial)}</dd></div>
                <div><dt className="text-xs text-[var(--firme-muted)]">Arqueos confirmados</dt><dd className="mt-1 font-medium">{resumen?.cantidadArqueos ?? 0}</dd></div>
                <div><dt className="text-xs text-[var(--firme-muted)]">Último arqueo</dt><dd className="mt-1 font-medium">{formatDateTime(resumen?.ultimoArqueo)}</dd></div>
                <div><dt className="text-xs text-[var(--firme-muted)]">Traspasos recibidos</dt><dd className="mt-1 font-medium">{formatCurrency(resumen?.traspasosRecibidos ?? 0)}</dd></div>
                <div><dt className="text-xs text-[var(--firme-muted)]">Traspasos enviados</dt><dd className="mt-1 font-medium">{formatCurrency(resumen?.traspasosEnviados ?? 0)}</dd></div>
              </dl>
            </Panel>

            <Panel title="Abrir otra sesión" subtitle="Solo para cajas activas sin sesión abierta">
              <div className="space-y-3">
                <Campo label="Caja">
                  <select className={inputClass} value={idCaja} onChange={(e) => setIdCaja(Number(e.target.value))}>
                    <option value={0}>Seleccioná una caja</option>
                    {cajasActivas.map((c) => (
                      <option key={c.id} value={c.id}>{c.nombre}</option>
                    ))}
                  </select>
                </Campo>
                <Campo label="Fondo inicial">
                  <input type="number" min="0" step="0.01" className={inputClass} value={importeInicial} onChange={(e) => setImporteInicial(e.target.value)} />
                </Campo>
                <Campo label="Observaciones">
                  <input className={inputClass} value={observaciones} onChange={(e) => setObservaciones(e.target.value)} placeholder="Opcional" />
                </Campo>
                <button type="button" className={buttonPrimary} onClick={() => void abrirSesion()} disabled={saving}>
                  <Plus size={16} /> {saving ? 'Abriendo...' : 'Abrir sesión'}
                </button>
              </div>
            </Panel>
          </div>
        </>
      )}

      {!sesion && (
        <div className="grid grid-cols-1 xl:grid-cols-2 gap-4 sm:gap-6">
          <Panel title="Sin sesión abierta" subtitle="Abrí una caja para comenzar a operar">
            <EmptyState
              title="No hay una sesión de caja abierta"
              description="Abrí una sesión para registrar cobros, gastos, retiros, traspasos y arqueos."
              icon={Wallet}
            />
            <div className="mt-3">
              <button type="button" className={buttonSecondary} onClick={() => goto('historial')}>
                <History size={16} /> Ver historial de sesiones
              </button>
            </div>
          </Panel>

          <Panel title="Abrir sesión" subtitle="Caja activa y fondo inicial">
            <div className="space-y-3">
              <Campo label="Caja">
                <select className={inputClass} value={idCaja} onChange={(e) => setIdCaja(Number(e.target.value))}>
                  <option value={0}>Seleccioná una caja</option>
                  {cajasActivas.map((c) => (
                    <option key={c.id} value={c.id}>{c.nombre}</option>
                  ))}
                </select>
              </Campo>
              <Campo label="Fondo inicial">
                <input type="number" min="0" step="0.01" className={inputClass} value={importeInicial} onChange={(e) => setImporteInicial(e.target.value)} />
              </Campo>
              <Campo label="Observaciones">
                <input className={inputClass} value={observaciones} onChange={(e) => setObservaciones(e.target.value)} placeholder="Opcional" />
              </Campo>
              <button type="button" className={buttonPrimary} onClick={() => void abrirSesion()} disabled={saving}>
                <Plus size={16} /> {saving ? 'Abriendo...' : 'Abrir sesión'}
              </button>
            </div>
          </Panel>
        </div>
      )}
    </div>
  )
}

/* ===================================================================== */
/* Operar                                                               */
/* ===================================================================== */

function OperarTab({ sesion, sesionesAbiertas, catalogos, isAdmin, usuarioId, refreshKey, onDone }: TabProps) {
  const [resumen, setResumen] = useState<SesionResumen | null>(null)
  const [ventas, setVentas] = useState<VentaCobro[]>([])
  const [traspasos, setTraspasos] = useState<TraspasoCaja[]>([])
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState<string | null>(null)

  const cuentasActivas = useMemo(() => catalogos.cuentas.filter((c) => c.estado === 'ACTIVA'), [catalogos.cuentas])
  const cuentaEfectivo = useMemo(
    () => cuentasActivas.find((c) => c.idCaja === sesion?.idCaja && c.tipo === 'EFECTIVO') ?? null,
    [cuentasActivas, sesion],
  )

  const [movCuenta, setMovCuenta] = useState(0)
  const [movTipo, setMovTipo] = useState('INGRESO')
  const [movSigno, setMovSigno] = useState(1)
  const [movImporte, setMovImporte] = useState('')
  const [movObs, setMovObs] = useState('')

  const [retImporte, setRetImporte] = useState('')
  const [retObs, setRetObs] = useState('')

  const [gastoCategoria, setGastoCategoria] = useState(0)
  const [gastoConcepto, setGastoConcepto] = useState('')
  const [gastoImporte, setGastoImporte] = useState('')
  const [gastoMedio, setGastoMedio] = useState(0)
  const [gastoCuenta, setGastoCuenta] = useState(0)
  const [gastoComprobante, setGastoComprobante] = useState('')
  const [gastoObs, setGastoObs] = useState('')

  const [cobroVenta, setCobroVenta] = useState(0)
  const [cobroMedio, setCobroMedio] = useState(0)
  const [cobroCuenta, setCobroCuenta] = useState(0)
  const [cobroAplicado, setCobroAplicado] = useState('')
  const [cobroRecibido, setCobroRecibido] = useState('')
  const [cobroObs, setCobroObs] = useState('')

  const [trapCaja, setTrapCaja] = useState(0)
  const [trapUsuario, setTrapUsuario] = useState(usuarioId)
  const [trapImporte, setTrapImporte] = useState('')
  const [trapObs, setTrapObs] = useState('')

  useEffect(() => {
    if (!movCuenta && cuentaEfectivo) setMovCuenta(cuentaEfectivo.id)
  }, [cuentaEfectivo, movCuenta])

  useEffect(() => {
    if (!gastoMedio && catalogos.medios.length > 0) setGastoMedio(catalogos.medios[0].id)
    if (!gastoCategoria && catalogos.categorias.length > 0) setGastoCategoria(catalogos.categorias[0].id)
    if (!gastoCuenta && cuentaEfectivo) setGastoCuenta(cuentaEfectivo.id)
    if (!cobroMedio && catalogos.medios.length > 0) setCobroMedio(catalogos.medios[0].id)
    if (!cobroCuenta && cuentaEfectivo) setCobroCuenta(cuentaEfectivo.id)
    if (!trapCaja && sesion) setTrapCaja(sesion.idCaja)
  }, [catalogos.medios, catalogos.categorias, cuentaEfectivo, sesion, gastoMedio, gastoCategoria, gastoCuenta, cobroMedio, cobroCuenta, trapCaja])

  useEffect(() => {
    if (!sesion) return
    let active = true
    setError(null)
    Promise.all([
      cajaFinancieroService.resumenSesion(sesion.id),
      cajaFinancieroService.listarVentasCobro({ soloPendientes: true }),
      cajaFinancieroService.listarTraspasos({ estado: 'PENDIENTE' }),
    ])
      .then(([r, v, t]) => {
        if (!active) return
        setResumen(r)
        setVentas(v)
        setTraspasos(t)
      })
      .catch((e) => { if (active) setError(e instanceof Error ? e.message : 'Error cargando la operación') })
    return () => { active = false }
  }, [sesion, refreshKey])

  if (!sesion) {
    return <EmptyState title="No hay sesión abierta" description="Abrí una sesión en la pestaña Resumen para operar." icon={Wallet} />
  }

  async function ejecutar(nombre: string, fn: () => Promise<unknown>, exito: string) {
    try {
      setSaving(nombre)
      setError(null)
      await fn()
      onDone({ type: 'success', text: exito })
    } catch (e) {
      const text = e instanceof Error ? e.message : 'No se pudo completar la operación'
      setError(text)
      onDone({ type: 'error', text })
    } finally {
      setSaving(null)
    }
  }

  async function registrarMovimiento() {
    const importe = Number(movImporte)
    if (!movCuenta || !(importe > 0)) {
      onDone({ type: 'error', text: 'Cuenta e importe son obligatorios.' })
      return
    }
    await ejecutar('mov', () => cajaFinancieroService.registrarMovimiento({
      idCuentaFinanciera: movCuenta,
      idSesionCaja: catalogos.cuentas.find((c) => c.id === movCuenta)?.tipo === 'EFECTIVO' ? sesion!.id : null,
      tipoMovimiento: movTipo,
      signo: movTipo === 'INGRESO' ? 1 : movTipo === 'EGRESO' ? -1 : movSigno,
      importe,
      observacion: movObs.trim() || null,
      claveIdempotencia: nuevaClave('MOV'),
    }), 'Movimiento registrado.')
    setMovImporte('')
    setMovObs('')
  }

  async function registrarRetiro() {
    const importe = Number(retImporte)
    if (!(importe > 0)) {
      onDone({ type: 'error', text: 'El importe del retiro debe ser mayor a cero.' })
      return
    }
    await ejecutar('retiro', () => cajaFinancieroService.registrarRetiro({
      idSesionCaja: sesion!.id,
      importe,
      observacion: retObs.trim() || null,
      claveIdempotencia: nuevaClave('RET'),
    }), 'Retiro registrado.')
    setRetImporte('')
    setRetObs('')
  }

  async function registrarGasto() {
    const importe = Number(gastoImporte)
    if (!gastoCategoria || !gastoMedio || !gastoCuenta || !gastoConcepto.trim() || !(importe > 0)) {
      onDone({ type: 'error', text: 'Completá categoría, concepto, importe, medio y cuenta.' })
      return
    }
    await ejecutar('gasto', () => cajaFinancieroService.registrarGasto({
      idCategoriaGasto: gastoCategoria,
      concepto: gastoConcepto.trim(),
      importe,
      idMedioPago: gastoMedio,
      idCuentaFinanciera: gastoCuenta,
      idSesionCaja: sesion!.id,
      comprobante: gastoComprobante.trim() || null,
      observaciones: gastoObs.trim() || null,
      claveIdempotencia: nuevaClave('GAS'),
    }), 'Gasto registrado.')
    setGastoConcepto('')
    setGastoImporte('')
    setGastoComprobante('')
    setGastoObs('')
  }

  async function registrarCobro() {
    const aplicado = Number(cobroAplicado)
    const recibido = Number(cobroRecibido)
    if (!cobroVenta || !cobroMedio || !cobroCuenta || !(aplicado > 0) || !(recibido > 0)) {
      onDone({ type: 'error', text: 'Completá la venta, medio, cuenta e importes del cobro.' })
      return
    }
    await ejecutar('cobro', () => cajaFinancieroService.registrarPagoVenta({
      idVenta: cobroVenta,
      idMedioPago: cobroMedio,
      idCuentaFinanciera: cobroCuenta,
      idSesionCaja: sesion!.id,
      importeAplicado: aplicado,
      importeRecibido: recibido,
      observacion: cobroObs.trim() || null,
      claveIdempotencia: nuevaClave('COB'),
    }), 'Cobro de venta registrado.')
    setCobroVenta(0)
    setCobroAplicado('')
    setCobroRecibido('')
    setCobroObs('')
  }

  async function registrarTraspaso() {
    const importe = Number(trapImporte)
    if (!trapCaja || !trapUsuario || !(importe > 0)) {
      onDone({ type: 'error', text: 'Completá caja destino, usuario entrante e importe.' })
      return
    }
    await ejecutar('traspaso', () => cajaFinancieroService.registrarTraspaso({
      idCaja: sesion!.idCaja,
      idSesionOrigen: sesion!.id,
      idUsuarioEntrante: trapUsuario,
      importe,
      observacion: trapObs.trim() || null,
      claveIdempotencia: nuevaClave('TRP'),
    }), 'Traspaso creado. Debe confirmarlo el usuario entrante.')
    setTrapImporte('')
    setTrapObs('')
  }

  async function confirmarTraspaso(t: TraspasoCaja, idSesionDestino: number) {
    await ejecutar(`conf-${t.id}`, () => cajaFinancieroService.confirmarTraspaso(t.id, {
      idSesionDestino,
      claveIdempotencia: nuevaClave('CFT'),
    }), 'Traspaso confirmado.')
  }

  async function rechazarTraspaso(t: TraspasoCaja, motivo: string) {
    await ejecutar(`rech-${t.id}`, () => cajaFinancieroService.rechazarTraspaso(t.id, {
      motivo: motivo.trim() || null,
      claveIdempotencia: nuevaClave('RCT'),
    }), 'Traspaso rechazado.')
  }

  const pendientesVisibles = traspasos.filter(
    (t) => isAdmin || t.idUsuarioEntrante === usuarioId,
  )

  return (
    <div className="space-y-4 sm:space-y-6">
      {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        <StatCard title="Efectivo esperado" value={formatCurrency(resumen?.efectivoEsperado ?? 0)} detail="Saldo teórico de la sesión" icon={Wallet} />
        <StatCard title="Cobros" value={formatCurrency(resumen?.ventasCobradas ?? 0)} detail={`${resumen?.cantidadCobros ?? 0} cobros`} icon={HandCoins} tone="success" />
        <StatCard title="Gastos" value={formatCurrency(resumen?.gastos ?? 0)} detail={`${resumen?.cantidadGastos ?? 0} gastos`} icon={ShoppingCart} tone="warning" />
        <StatCard title="Retiros" value={formatCurrency(resumen?.retiros ?? 0)} detail={`${resumen?.cantidadRetiros ?? 0} retiros`} icon={Banknote} tone="danger" />
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-2 gap-4 sm:gap-6">
        <Panel title="Cobro de venta" subtitle="Aplica un pago a una venta pendiente">
          <div className="space-y-3">
            <Campo label="Venta pendiente">
              <select
                className={inputClass}
                value={cobroVenta}
                onChange={(e) => {
                  const id = Number(e.target.value)
                  setCobroVenta(id)
                  const v = ventas.find((x) => x.idVenta === id)
                  if (v) {
                    setCobroAplicado(String(v.pendiente))
                    setCobroRecibido(String(v.pendiente))
                  }
                }}
              >
                <option value={0}>Seleccioná una venta</option>
                {ventas.map((v) => (
                  <option key={v.idVenta} value={v.idVenta}>
                    #{v.idVenta} · {v.cliente} · pendiente {formatCurrency(v.pendiente)}
                  </option>
                ))}
              </select>
            </Campo>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <Campo label="Medio de pago">
                <select className={inputClass} value={cobroMedio} onChange={(e) => setCobroMedio(Number(e.target.value))}>
                  {catalogos.medios.map((m) => <option key={m.id} value={m.id}>{m.nombre}</option>)}
                </select>
              </Campo>
              <Campo label="Cuenta">
                <select className={inputClass} value={cobroCuenta} onChange={(e) => setCobroCuenta(Number(e.target.value))}>
                  {cuentasActivas.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
                </select>
              </Campo>
              <Campo label="Importe aplicado">
                <input type="number" min="0.01" step="0.01" className={inputClass} value={cobroAplicado} onChange={(e) => { setCobroAplicado(e.target.value); setCobroRecibido(e.target.value) }} />
              </Campo>
              <Campo label="Importe recibido">
                <input type="number" min="0.01" step="0.01" className={inputClass} value={cobroRecibido} onChange={(e) => setCobroRecibido(e.target.value)} />
              </Campo>
            </div>
            <Campo label="Observación">
              <input className={inputClass} value={cobroObs} onChange={(e) => setCobroObs(e.target.value)} />
            </Campo>
            <button type="button" className={buttonPrimary} disabled={saving !== null} onClick={() => void registrarCobro()}>
              <HandCoins size={16} /> Registrar cobro
            </button>
          </div>
        </Panel>

        <Panel title="Gasto" subtitle="Gasto operativo de la caja">
          <div className="space-y-3">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <Campo label="Categoría">
                <select className={inputClass} value={gastoCategoria} onChange={(e) => setGastoCategoria(Number(e.target.value))}>
                  {catalogos.categorias.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
                </select>
              </Campo>
              <Campo label="Medio de pago">
                <select className={inputClass} value={gastoMedio} onChange={(e) => setGastoMedio(Number(e.target.value))}>
                  {catalogos.medios.map((m) => <option key={m.id} value={m.id}>{m.nombre}</option>)}
                </select>
              </Campo>
            </div>
            <Campo label="Concepto">
              <input className={inputClass} value={gastoConcepto} onChange={(e) => setGastoConcepto(e.target.value)} />
            </Campo>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <Campo label="Importe">
                <input type="number" min="0.01" step="0.01" className={inputClass} value={gastoImporte} onChange={(e) => setGastoImporte(e.target.value)} />
              </Campo>
              <Campo label="Cuenta">
                <select className={inputClass} value={gastoCuenta} onChange={(e) => setGastoCuenta(Number(e.target.value))}>
                  {cuentasActivas.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
                </select>
              </Campo>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <Campo label="Comprobante">
                <input className={inputClass} value={gastoComprobante} onChange={(e) => setGastoComprobante(e.target.value)} />
              </Campo>
              <Campo label="Observaciones">
                <input className={inputClass} value={gastoObs} onChange={(e) => setGastoObs(e.target.value)} />
              </Campo>
            </div>
            <button type="button" className={buttonPrimary} disabled={saving !== null} onClick={() => void registrarGasto()}>
              <ShoppingCart size={16} /> Registrar gasto
            </button>
          </div>
        </Panel>

        <Panel title="Movimiento manual" subtitle={isAdmin ? 'Solo Administrador' : 'Requiere rol Administrador'}>
          <div className="space-y-3">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <Campo label="Cuenta">
                <select className={inputClass} value={movCuenta} onChange={(e) => setMovCuenta(Number(e.target.value))}>
                  {cuentasActivas.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
                </select>
              </Campo>
              <Campo label="Tipo">
                <select
                  className={inputClass}
                  value={movTipo}
                  onChange={(e) => {
                    setMovTipo(e.target.value)
                    if (e.target.value === 'INGRESO') setMovSigno(1)
                    if (e.target.value === 'EGRESO') setMovSigno(-1)
                  }}
                >
                  <option value="INGRESO">Ingreso</option>
                  <option value="EGRESO">Egreso</option>
                  <option value="AJUSTE">Ajuste</option>
                </select>
              </Campo>
              <Campo label="Signo">
                <select className={inputClass} value={movSigno} onChange={(e) => setMovSigno(Number(e.target.value))} disabled={movTipo !== 'AJUSTE'}>
                  <option value={1}>Ingreso (+)</option>
                  <option value={-1}>Egreso (-)</option>
                </select>
              </Campo>
              <Campo label="Importe">
                <input type="number" min="0.01" step="0.01" className={inputClass} value={movImporte} onChange={(e) => setMovImporte(e.target.value)} />
              </Campo>
            </div>
            <Campo label="Observación">
              <input className={inputClass} value={movObs} onChange={(e) => setMovObs(e.target.value)} />
            </Campo>
            <button type="button" className={buttonPrimary} disabled={!isAdmin || saving !== null} onClick={() => void registrarMovimiento()}>
              <Plus size={16} /> Registrar movimiento
            </button>
          </div>
        </Panel>

        <Panel title="Retiro de efectivo" subtitle={isAdmin ? 'Solo Administrador' : 'Requiere rol Administrador'}>
          <div className="space-y-3">
            <Campo label="Importe">
              <input type="number" min="0.01" step="0.01" className={inputClass} value={retImporte} onChange={(e) => setRetImporte(e.target.value)} />
            </Campo>
            <Campo label="Observación">
              <input className={inputClass} value={retObs} onChange={(e) => setRetObs(e.target.value)} />
            </Campo>
            <button type="button" className={buttonSecondary} disabled={!isAdmin || saving !== null} onClick={() => void registrarRetiro()}>
              <Banknote size={16} /> Registrar retiro
            </button>
          </div>
        </Panel>
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-2 gap-4 sm:gap-6">
        <Panel title="Traspaso entre cajas" subtitle="El usuario entrante debe confirmarlo">
          <div className="space-y-3">
            <Campo label="Usuario entrante">
              {isAdmin ? (
                <select className={inputClass} value={trapUsuario} onChange={(e) => setTrapUsuario(Number(e.target.value))}>
                  {catalogos.usuarios.map((u) => (
                    <option key={u.id} value={u.id}>{u.nombre} {u.apellido} ({u.rol})</option>
                  ))}
                </select>
              ) : (
                <input type="number" className={inputClass} value={trapUsuario} onChange={(e) => setTrapUsuario(Number(e.target.value))} />
              )}
            </Campo>
            <Campo label="Importe">
              <input type="number" min="0.01" step="0.01" className={inputClass} value={trapImporte} onChange={(e) => setTrapImporte(e.target.value)} />
            </Campo>
            <Campo label="Observación">
              <input className={inputClass} value={trapObs} onChange={(e) => setTrapObs(e.target.value)} />
            </Campo>
            <button type="button" className={buttonPrimary} disabled={saving !== null || !trapCaja} onClick={() => void registrarTraspaso()}>
              <ArrowLeftRight size={16} /> Crear traspaso
            </button>
          </div>
        </Panel>

        <Panel title="Traspasos pendientes" subtitle="Confirmación o rechazo">
          {pendientesVisibles.length === 0 ? (
            <EmptyState title="Sin traspasos pendientes" description="No hay traspasos esperando confirmación para tu usuario." icon={ArrowLeftRight} />
          ) : (
            <div className="space-y-3">
              {pendientesVisibles.map((t) => {
                const candidatas = sesionesAbiertas.filter(
                  (s) => s.idCaja !== t.idCaja && s.idUsuarioApertura === t.idUsuarioEntrante,
                )
                return (
                  <TraspasoPendiente
                    key={t.id}
                    traspaso={t}
                    candidatas={candidatas}
                    saving={saving === `conf-${t.id}` || saving === `rech-${t.id}`}
                    onConfirm={(idSesion) => void confirmarTraspaso(t, idSesion)}
                    onReject={(motivo) => void rechazarTraspaso(t, motivo)}
                  />
                )
              })}
            </div>
          )}
        </Panel>
      </div>
    </div>
  )
}

function TraspasoPendiente({ traspaso, candidatas, saving, onConfirm, onReject }: {
  traspaso: TraspasoCaja
  candidatas: SesionCaja[]
  saving: boolean
  onConfirm: (idSesionDestino: number) => void
  onReject: (motivo: string) => void
}) {
  const [idSesion, setIdSesion] = useState(candidatas[0]?.id ?? 0)
  const [motivo, setMotivo] = useState('')

  useEffect(() => {
    if (!idSesion && candidatas.length > 0) setIdSesion(candidatas[0].id)
  }, [candidatas, idSesion])

  return (
    <div className="rounded-xl border border-[var(--firme-border)] p-3 space-y-2">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="text-sm font-medium">Traspaso #{traspaso.id} · {traspaso.cajaNombre}</div>
        <StatusBadge value={traspaso.estado} />
      </div>
      <p className="text-sm text-[var(--firme-muted)]">
        {formatCurrency(traspaso.importe)} · entrante: {traspaso.usuarioEntrante} · {formatDateTime(traspaso.fechaHora)}
      </p>
      {candidatas.length === 0 ? (
        <p className="text-xs text-amber-700">El usuario entrante no tiene una sesión abierta en otra caja.</p>
      ) : (
        <select className={inputClass} value={idSesion} onChange={(e) => setIdSesion(Number(e.target.value))}>
          {candidatas.map((s) => (
            <option key={s.id} value={s.id}>Sesión #{s.id} · {s.cajaNombre}</option>
          ))}
        </select>
      )}
      <input className={inputClass} placeholder="Motivo de rechazo (opcional)" value={motivo} onChange={(e) => setMotivo(e.target.value)} />
      <div className="flex flex-wrap gap-2">
        <button type="button" className={buttonPrimary} disabled={saving || !idSesion} onClick={() => onConfirm(idSesion)}>
          <CheckCircle2 size={16} /> Confirmar
        </button>
        <button type="button" className={buttonSecondary} disabled={saving} onClick={() => onReject(motivo)}>
          Rechazar
        </button>
      </div>
    </div>
  )
}

/* ===================================================================== */
/* Movimientos                                                          */
/* ===================================================================== */

function MovimientosTab({ sesion, isAdmin, refreshKey, onDone }: TabProps) {
  const [movimientos, setMovimientos] = useState<MovimientoFinanciero[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [tipo, setTipo] = useState('')
  const [estado, setEstado] = useState('')
  const [desde, setDesde] = useState('')
  const [hasta, setHasta] = useState('')
  const [selected, setSelected] = useState<MovimientoFinanciero | null>(null)
  const [motivo, setMotivo] = useState('')
  const [saving, setSaving] = useState(false)

  const cargar = useCallback(async () => {
    try {
      setLoading(true)
      setError(null)
      const data = await cajaFinancieroService.listarMovimientos({
        idSesionCaja: sesion?.id,
        tipo: tipo || undefined,
        estado: estado || undefined,
        desde: desde || undefined,
        hasta: hasta || undefined,
      })
      setMovimientos(data)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando movimientos')
    } finally {
      setLoading(false)
    }
  }, [sesion, tipo, estado, desde, hasta])

  useEffect(() => { void cargar() }, [cargar, refreshKey])

  async function reversar() {
    if (!selected) return
    if (!motivo.trim()) {
      onDone({ type: 'error', text: 'El motivo de reversión es obligatorio.' })
      return
    }
    try {
      setSaving(true)
      await cajaFinancieroService.reversarMovimiento(selected.id, {
        motivo: motivo.trim(),
        claveIdempotencia: nuevaClave('REV'),
        idSesionCajaReversion: sesion?.id ?? null,
      })
      setSelected(null)
      setMotivo('')
      onDone({ type: 'success', text: 'Movimiento reversado.' })
      await cargar()
    } catch (e) {
      onDone({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo reversar el movimiento' })
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="space-y-4 sm:space-y-6">
      <Panel title="Filtros" subtitle={sesion ? `Sesión #${sesion.id} · ${sesion.cajaNombre}` : 'Todas las sesiones'}>
        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-5 gap-3">
          <Campo label="Tipo">
            <select className={inputClass} value={tipo} onChange={(e) => setTipo(e.target.value)}>
              <option value="">Todos</option>
              {['INGRESO', 'EGRESO', 'RETIRO', 'TRANSFERENCIA', 'GASTO', 'COBRO_VENTA', 'PAGO_COMPRA', 'APERTURA', 'CIERRE', 'TRASPASO', 'REVERSION', 'AJUSTE', 'LIQUIDACION'].map((t) => (
                <option key={t} value={t}>{t}</option>
              ))}
            </select>
          </Campo>
          <Campo label="Estado">
            <select className={inputClass} value={estado} onChange={(e) => setEstado(e.target.value)}>
              <option value="">Todos</option>
              <option value="CONFIRMADO">Confirmado</option>
              <option value="ANULADO">Anulado</option>
            </select>
          </Campo>
          <Campo label="Desde">
            <input type="date" className={inputClass} value={desde} onChange={(e) => setDesde(e.target.value)} />
          </Campo>
          <Campo label="Hasta">
            <input type="date" className={inputClass} value={hasta} onChange={(e) => setHasta(e.target.value)} />
          </Campo>
          <div className="flex items-end">
            <button type="button" className={buttonSecondary} onClick={() => void cargar()} disabled={loading}>
              <RefreshCw size={16} /> {loading ? 'Cargando...' : 'Aplicar'}
            </button>
          </div>
        </div>
      </Panel>

      {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

      <Panel title="Movimientos" subtitle={`${movimientos.length} registros`}>
        {loading ? (
          <Cargando />
        ) : movimientos.length === 0 ? (
          <EmptyState title="Sin movimientos" description="No hay movimientos para los filtros seleccionados." icon={ArrowLeftRight} />
        ) : (
          <div className="overflow-x-auto">
            <table className={tableClass}>
              <thead>
                <tr>
                  <th className={thClass}>#</th>
                  <th className={thClass}>Fecha</th>
                  <th className={thClass}>Tipo</th>
                  <th className={thClass}>Cuenta</th>
                  <th className={thClass}>Caja</th>
                  <th className={thClass}>Usuario</th>
                  <th className={thClass}>Importe</th>
                  <th className={thClass}>Origen</th>
                  <th className={thClass}>Estado</th>
                  <th className={thClass}>Acción</th>
                </tr>
              </thead>
              <tbody>
                {movimientos.map((m) => (
                  <tr key={m.id}>
                    <td className={tdClass}>{m.id}</td>
                    <td className={tdClass}>{formatDateTime(m.fecha)}</td>
                    <td className={tdClass}><StatusBadge value={m.tipoMovimiento} /></td>
                    <td className={tdClass}>{m.cuentaNombre}</td>
                    <td className={tdClass}>{m.cajaNombre ?? '-'}</td>
                    <td className={tdClass}>{m.usuario ?? m.idUsuario}</td>
                    <td className={`${tdClass} font-medium ${m.signo === 1 ? 'text-emerald-700' : 'text-red-700'}`}>
                      {m.signo === 1 ? '+' : '-'}{formatCurrency(m.importe)}
                    </td>
                    <td className={tdClass}>{m.origen}</td>
                    <td className={tdClass}><StatusBadge value={m.estado} /></td>
                    <td className={tdClass}>
                      {isAdmin && m.estado === 'CONFIRMADO' && m.tipoMovimiento !== 'REVERSION' ? (
                        <button type="button" className="text-xs text-[var(--firme-primary)] underline" onClick={() => { setSelected(m); setMotivo('') }}>
                          Reversar
                        </button>
                      ) : (
                        <span className="text-xs text-[var(--firme-muted)]">-</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>

      {selected && (
        <Panel title={`Reversar movimiento #${selected.id}`} subtitle={`${selected.tipoMovimiento} · ${formatCurrency(selected.importe)}`}>
          <div className="space-y-3 max-w-xl">
            <Campo label="Motivo">
              <input className={inputClass} value={motivo} onChange={(e) => setMotivo(e.target.value)} />
            </Campo>
            <div className="flex flex-wrap gap-2">
              <button type="button" className={buttonPrimary} disabled={saving} onClick={() => void reversar()}>
                Confirmar reversión
              </button>
              <button type="button" className={buttonSecondary} onClick={() => setSelected(null)}>Cancelar</button>
            </div>
          </div>
        </Panel>
      )}
    </div>
  )
}

/* ===================================================================== */
/* Gastos                                                               */
/* ===================================================================== */

function GastosTab({ sesion, catalogos, refreshKey, onDone }: TabProps) {
  const [gastos, setGastos] = useState<Gasto[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const cargar = useCallback(async () => {
    try {
      setLoading(true)
      setError(null)
      setGastos(await cajaFinancieroService.listarGastos(sesion?.id))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando gastos')
    } finally {
      setLoading(false)
    }
  }, [sesion])

  useEffect(() => { void cargar() }, [cargar, refreshKey])

  const cuentasActivas = useMemo(() => catalogos.cuentas.filter((c) => c.estado === 'ACTIVA'), [catalogos.cuentas])
  const [categoria, setCategoria] = useState(0)
  const [concepto, setConcepto] = useState('')
  const [importe, setImporte] = useState('')
  const [medio, setMedio] = useState(0)
  const [cuenta, setCuenta] = useState(0)
  const [comprobante, setComprobante] = useState('')
  const [observaciones, setObservaciones] = useState('')
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!categoria && catalogos.categorias.length > 0) setCategoria(catalogos.categorias[0].id)
    if (!medio && catalogos.medios.length > 0) setMedio(catalogos.medios[0].id)
    if (!cuenta && cuentasActivas.length > 0) setCuenta(cuentasActivas[0].id)
  }, [catalogos, cuentasActivas, categoria, medio, cuenta])

  async function registrar() {
    try {
      setSaving(true)
      await cajaFinancieroService.registrarGasto({
        idCategoriaGasto: categoria,
        concepto: concepto.trim(),
        importe: Number(importe),
        idMedioPago: medio,
        idCuentaFinanciera: cuenta,
        idSesionCaja: sesion?.id ?? null,
        comprobante: comprobante.trim() || null,
        observaciones: observaciones.trim() || null,
        claveIdempotencia: nuevaClave('GAS'),
      })
      setConcepto('')
      setImporte('')
      setComprobante('')
      setObservaciones('')
      onDone({ type: 'success', text: 'Gasto registrado.' })
      await cargar()
    } catch (e) {
      onDone({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo registrar el gasto' })
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="space-y-4 sm:space-y-6">
      <Panel title="Registrar gasto" subtitle={sesion ? `Sesión #${sesion.id}` : 'Sin sesión asociada'}>
        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-3">
          <Campo label="Categoría">
            <select className={inputClass} value={categoria} onChange={(e) => setCategoria(Number(e.target.value))}>
              {catalogos.categorias.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
            </select>
          </Campo>
          <Campo label="Concepto">
            <input className={inputClass} value={concepto} onChange={(e) => setConcepto(e.target.value)} />
          </Campo>
          <Campo label="Importe">
            <input type="number" min="0.01" step="0.01" className={inputClass} value={importe} onChange={(e) => setImporte(e.target.value)} />
          </Campo>
          <Campo label="Medio de pago">
            <select className={inputClass} value={medio} onChange={(e) => setMedio(Number(e.target.value))}>
              {catalogos.medios.map((m) => <option key={m.id} value={m.id}>{m.nombre}</option>)}
            </select>
          </Campo>
          <Campo label="Cuenta">
            <select className={inputClass} value={cuenta} onChange={(e) => setCuenta(Number(e.target.value))}>
              {cuentasActivas.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
            </select>
          </Campo>
          <Campo label="Comprobante">
            <input className={inputClass} value={comprobante} onChange={(e) => setComprobante(e.target.value)} />
          </Campo>
          <Campo label="Observaciones">
            <input className={inputClass} value={observaciones} onChange={(e) => setObservaciones(e.target.value)} />
          </Campo>
          <div className="flex items-end">
            <button type="button" className={buttonPrimary} disabled={saving} onClick={() => void registrar()}>
              <Plus size={16} /> {saving ? 'Guardando...' : 'Registrar gasto'}
            </button>
          </div>
        </div>
      </Panel>

      {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

      <Panel title="Gastos registrados" subtitle={`${gastos.length} registros`}>
        {loading ? <Cargando /> : gastos.length === 0 ? (
          <EmptyState title="Sin gastos" description="No hay gastos registrados para la sesión." icon={ShoppingCart} />
        ) : (
          <div className="overflow-x-auto">
            <table className={tableClass}>
              <thead>
                <tr>
                  <th className={thClass}>#</th>
                  <th className={thClass}>Fecha</th>
                  <th className={thClass}>Categoría</th>
                  <th className={thClass}>Concepto</th>
                  <th className={thClass}>Medio</th>
                  <th className={thClass}>Cuenta</th>
                  <th className={thClass}>Importe</th>
                  <th className={thClass}>Estado</th>
                </tr>
              </thead>
              <tbody>
                {gastos.map((g) => (
                  <tr key={g.id}>
                    <td className={tdClass}>{g.id}</td>
                    <td className={tdClass}>{formatDateTime(g.fecha)}</td>
                    <td className={tdClass}>{g.categoria}</td>
                    <td className={tdClass}>{g.concepto}</td>
                    <td className={tdClass}>{g.medioPago}</td>
                    <td className={tdClass}>{g.cuentaNombre}</td>
                    <td className={`${tdClass} font-medium`}>{formatCurrency(g.importe)}</td>
                    <td className={tdClass}><StatusBadge value={g.estado} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>
    </div>
  )
}

/* ===================================================================== */
/* Arqueo y cierre                                                      */
/* ===================================================================== */

function ArqueoTab({ sesion, refreshKey, onDone }: TabProps) {
  const [arqueos, setArqueos] = useState<ArqueoCaja[]>([])
  const [resumen, setResumen] = useState<SesionResumen | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [efectivoContado, setEfectivoContado] = useState('')
  const [observacion, setObservacion] = useState('')
  const [detalles, setDetalles] = useState<DetalleArqueoRequest[]>([])
  const [denominacion, setDenominacion] = useState('')
  const [cantidad, setCantidad] = useState('1')
  const [tipoDetalle, setTipoDetalle] = useState('BILLETE')
  const [saving, setSaving] = useState(false)
  const [cierreContado, setCierreContado] = useState('')
  const [cierreObs, setCierreObs] = useState('')
  const [closing, setClosing] = useState(false)

  const cargar = useCallback(async () => {
    if (!sesion) {
      setArqueos([])
      setResumen(null)
      return
    }
    try {
      setLoading(true)
      setError(null)
      const [a, r] = await Promise.all([
        cajaFinancieroService.listarArqueos(sesion.id),
        cajaFinancieroService.resumenSesion(sesion.id),
      ])
      setArqueos(a)
      setResumen(r)
      const confirmado = a.find((x) => x.estado === 'CONFIRMADO')
      if (confirmado && !cierreContado) setCierreContado(String(confirmado.efectivoContado))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando arqueos')
    } finally {
      setLoading(false)
    }
  }, [sesion, cierreContado])

  useEffect(() => { void cargar() }, [cargar, refreshKey])

  if (!sesion) {
    return <EmptyState title="No hay sesión abierta" description="Abrí una sesión para registrar arqueos y cerrar la caja." icon={Scale} />
  }

  function agregarDetalle() {
    const d = Number(denominacion)
    const c = Number(cantidad)
    if (!(d > 0) || !(c > 0)) return
    setDetalles((prev) => [...prev, { denominacion: d, cantidad: c, tipo: tipoDetalle }])
    setDenominacion('')
    setCantidad('1')
  }

  async function registrarArqueo() {
    const contado = Number(efectivoContado)
    if (!(contado >= 0)) {
      onDone({ type: 'error', text: 'El efectivo contado es obligatorio.' })
      return
    }
    try {
      setSaving(true)
      await cajaFinancieroService.registrarArqueo({
        idSesionCaja: sesion!.id,
        efectivoContado: contado,
        observacion: observacion.trim() || null,
        detalles,
        claveIdempotencia: nuevaClave('ARQ'),
      })
      setEfectivoContado('')
      setObservacion('')
      setDetalles([])
      onDone({ type: 'success', text: 'Arqueo registrado.' })
      await cargar()
    } catch (e) {
      onDone({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo registrar el arqueo' })
    } finally {
      setSaving(false)
    }
  }

  async function cerrarSesion() {
    if (!window.confirm('¿Confirmás el cierre de la sesión? No se puede reabrir.')) return
    try {
      setClosing(true)
      const res = await cajaFinancieroService.cerrarSesion(sesion!.id, {
        importeContado: Number(cierreContado),
        observaciones: cierreObs.trim() || null,
        claveIdempotencia: nuevaClave('CLS'),
      })
      setCierreContado('')
      setCierreObs('')
      onDone({ type: 'success', text: `Sesión cerrada. Diferencia: ${formatCurrency(res.diferencia)}` })
    } catch (e) {
      onDone({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo cerrar la sesión' })
    } finally {
      setClosing(false)
    }
  }

  const arqueoConfirmado = arqueos.find((a) => a.estado === 'CONFIRMADO') ?? null
  const diferenciaCierre = arqueoConfirmado ? Number(cierreContado) - arqueoConfirmado.efectivoEsperado : null

  return (
    <div className="space-y-4 sm:space-y-6">
      {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <StatCard title="Efectivo esperado" value={formatCurrency(resumen?.efectivoEsperado ?? 0)} detail="Calculado por el sistema" icon={Scale} />
        <StatCard title="Arqueos confirmados" value={resumen?.cantidadArqueos ?? 0} detail={formatDateTime(resumen?.ultimoArqueo)} icon={ClipboardList} />
        <StatCard title="Diferencia cierre" value={diferenciaCierre === null ? '-' : formatCurrency(diferenciaCierre)} detail="Contado - esperado" icon={Banknote} tone={diferenciaCierre !== null && diferenciaCierre !== 0 ? 'warning' : 'default'} />
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-2 gap-4 sm:gap-6">
        <Panel title="Registrar arqueo" subtitle="Detalle opcional de billetes y monedas">
          <div className="space-y-3">
            <Campo label="Efectivo contado">
              <input type="number" min="0" step="0.01" className={inputClass} value={efectivoContado} onChange={(e) => setEfectivoContado(e.target.value)} />
            </Campo>
            <div className="grid grid-cols-3 gap-2">
              <Campo label="Denominación">
                <input type="number" min="0.01" step="0.01" className={inputClass} value={denominacion} onChange={(e) => setDenominacion(e.target.value)} />
              </Campo>
              <Campo label="Cantidad">
                <input type="number" min="1" step="1" className={inputClass} value={cantidad} onChange={(e) => setCantidad(e.target.value)} />
              </Campo>
              <Campo label="Tipo">
                <select className={inputClass} value={tipoDetalle} onChange={(e) => setTipoDetalle(e.target.value)}>
                  <option value="BILLETE">Billete</option>
                  <option value="MONEDA">Moneda</option>
                </select>
              </Campo>
            </div>
            <button type="button" className={buttonSecondary} onClick={agregarDetalle}>
              <Plus size={16} /> Agregar detalle
            </button>
            {detalles.length > 0 && (
              <ul className="space-y-1 text-sm">
                {detalles.map((d, i) => (
                  <li key={`${d.denominacion}-${i}`} className="flex items-center justify-between gap-2 rounded-lg border border-[var(--firme-border)] px-3 py-1.5">
                    <span>{d.tipo} {formatCurrency(d.denominacion)} × {d.cantidad} = {formatCurrency(d.denominacion * d.cantidad)}</span>
                    <button type="button" className="text-red-600" onClick={() => setDetalles((prev) => prev.filter((_, idx) => idx !== i))} aria-label="Quitar detalle">
                      <Trash2 size={15} />
                    </button>
                  </li>
                ))}
              </ul>
            )}
            <Campo label="Observación">
              <input className={inputClass} value={observacion} onChange={(e) => setObservacion(e.target.value)} />
            </Campo>
            <button type="button" className={buttonPrimary} disabled={saving} onClick={() => void registrarArqueo()}>
              <ClipboardList size={16} /> {saving ? 'Guardando...' : 'Registrar arqueo'}
            </button>
          </div>
        </Panel>

        <Panel title="Cerrar sesión" subtitle="Requiere un arqueo confirmado">
          <div className="space-y-3">
            {!arqueoConfirmado && (
              <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-800">
                Registrá un arqueo confirmado antes de cerrar la sesión.
              </p>
            )}
            <Campo label="Efectivo contado final">
              <input type="number" min="0" step="0.01" className={inputClass} value={cierreContado} onChange={(e) => setCierreContado(e.target.value)} />
            </Campo>
            <Campo label="Observaciones">
              <input className={inputClass} value={cierreObs} onChange={(e) => setCierreObs(e.target.value)} />
            </Campo>
            <button type="button" className={buttonPrimary} disabled={closing || !arqueoConfirmado} onClick={() => void cerrarSesion()}>
              <LockKeyhole size={16} /> {closing ? 'Cerrando...' : 'Cerrar sesión'}
            </button>
          </div>
        </Panel>
      </div>

      <Panel title="Arqueos de la sesión" subtitle={`${arqueos.length} registros`}>
        {loading ? <Cargando /> : arqueos.length === 0 ? (
          <EmptyState title="Sin arqueos" description="Todavía no se registraron arqueos para esta sesión." icon={ClipboardList} />
        ) : (
          <div className="overflow-x-auto">
            <table className={tableClass}>
              <thead>
                <tr>
                  <th className={thClass}>#</th>
                  <th className={thClass}>Fecha</th>
                  <th className={thClass}>Esperado</th>
                  <th className={thClass}>Contado</th>
                  <th className={thClass}>Diferencia</th>
                  <th className={thClass}>Estado</th>
                  <th className={thClass}>Observación</th>
                </tr>
              </thead>
              <tbody>
                {arqueos.map((a) => (
                  <tr key={a.id}>
                    <td className={tdClass}>{a.id}</td>
                    <td className={tdClass}>{formatDateTime(a.fecha)}</td>
                    <td className={tdClass}>{formatCurrency(a.efectivoEsperado)}</td>
                    <td className={tdClass}>{formatCurrency(a.efectivoContado)}</td>
                    <td className={`${tdClass} font-medium ${a.diferencia === 0 ? '' : 'text-amber-700'}`}>{formatCurrency(a.diferencia)}</td>
                    <td className={tdClass}><StatusBadge value={a.estado} /></td>
                    <td className={tdClass}>{a.observacion ?? '-'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>
    </div>
  )
}

/* ===================================================================== */
/* Historial                                                             */
/* ===================================================================== */

function HistorialTab({ catalogos, refreshKey }: TabProps) {
  const [sesiones, setSesiones] = useState<HistorialSesion[]>([])
  const [detalle, setDetalle] = useState<SesionDetalle | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [estado, setEstado] = useState('')
  const [idCaja, setIdCaja] = useState(0)
  const [desde, setDesde] = useState('')
  const [hasta, setHasta] = useState('')

  const cargar = useCallback(async () => {
    try {
      setLoading(true)
      setError(null)
      setSesiones(await cajaFinancieroService.historialSesiones({
        estado: estado || undefined,
        idCaja: idCaja || undefined,
        desde: desde || undefined,
        hasta: hasta || undefined,
      }))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando el historial')
    } finally {
      setLoading(false)
    }
  }, [estado, idCaja, desde, hasta])

  useEffect(() => { void cargar() }, [cargar, refreshKey])

  async function verDetalle(id: number) {
    try {
      setLoading(true)
      setDetalle(await cajaFinancieroService.detalleSesion(id))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando el detalle')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="space-y-4 sm:space-y-6">
      <Panel title="Filtros" subtitle="Historial de sesiones de caja">
        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-5 gap-3">
          <Campo label="Estado">
            <select className={inputClass} value={estado} onChange={(e) => setEstado(e.target.value)}>
              <option value="">Todos</option>
              <option value="ABIERTA">Abierta</option>
              <option value="CERRADA">Cerrada</option>
            </select>
          </Campo>
          <Campo label="Caja">
            <select className={inputClass} value={idCaja} onChange={(e) => setIdCaja(Number(e.target.value))}>
              <option value={0}>Todas</option>
              {catalogos.cajas.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
            </select>
          </Campo>
          <Campo label="Desde">
            <input type="date" className={inputClass} value={desde} onChange={(e) => setDesde(e.target.value)} />
          </Campo>
          <Campo label="Hasta">
            <input type="date" className={inputClass} value={hasta} onChange={(e) => setHasta(e.target.value)} />
          </Campo>
          <div className="flex items-end">
            <button type="button" className={buttonSecondary} onClick={() => void cargar()} disabled={loading}>
              <RefreshCw size={16} /> {loading ? 'Cargando...' : 'Aplicar'}
            </button>
          </div>
        </div>
      </Panel>

      {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

      <Panel title="Sesiones" subtitle={`${sesiones.length} registros`}>
        {loading && sesiones.length === 0 ? <Cargando /> : sesiones.length === 0 ? (
          <EmptyState title="Sin sesiones" description="No hay sesiones para los filtros seleccionados." icon={History} />
        ) : (
          <div className="overflow-x-auto">
            <table className={tableClass}>
              <thead>
                <tr>
                  <th className={thClass}>#</th>
                  <th className={thClass}>Caja</th>
                  <th className={thClass}>Apertura</th>
                  <th className={thClass}>Cierre</th>
                  <th className={thClass}>Usuario</th>
                  <th className={thClass}>Inicial</th>
                  <th className={thClass}>Esperado</th>
                  <th className={thClass}>Contado</th>
                  <th className={thClass}>Diferencia</th>
                  <th className={thClass}>Estado</th>
                  <th className={thClass}>Detalle</th>
                </tr>
              </thead>
              <tbody>
                {sesiones.map((s) => (
                  <tr key={s.idSesionCaja}>
                    <td className={tdClass}>{s.idSesionCaja}</td>
                    <td className={tdClass}>{s.cajaNombre}</td>
                    <td className={tdClass}>{formatDateTime(s.fechaApertura)}</td>
                    <td className={tdClass}>{formatDateTime(s.fechaCierre)}</td>
                    <td className={tdClass}>{s.usuarioApertura}</td>
                    <td className={tdClass}>{formatCurrency(s.importeInicial)}</td>
                    <td className={tdClass}>{formatCurrency(s.importeEsperado)}</td>
                    <td className={tdClass}>{formatCurrency(s.importeContado)}</td>
                    <td className={`${tdClass} font-medium ${s.diferencia && s.diferencia !== 0 ? 'text-amber-700' : ''}`}>{formatCurrency(s.diferencia)}</td>
                    <td className={tdClass}><StatusBadge value={s.estado} /></td>
                    <td className={tdClass}>
                      <button type="button" className="text-xs text-[var(--firme-primary)] underline" onClick={() => void verDetalle(s.idSesionCaja)}>
                        Ver
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>

      {detalle && <DetalleSesion detalle={detalle} onClose={() => setDetalle(null)} />}
    </div>
  )
}

function DetalleSesion({ detalle, onClose }: { detalle: SesionDetalle; onClose: () => void }) {
  const r = detalle.resumen
  return (
    <div className="space-y-4">
      <Panel
        title={`Detalle sesión #${r.idSesionCaja} · ${r.cajaNombre}`}
        subtitle={`${r.estado} · ${r.usuarioApertura}`}
        action={<button type="button" className={buttonSecondary} onClick={onClose}>Cerrar detalle</button>}
      >
        <dl className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-sm">
          <div><dt className="text-xs text-[var(--firme-muted)]">Inicial</dt><dd className="font-medium">{formatCurrency(r.importeInicial)}</dd></div>
          <div><dt className="text-xs text-[var(--firme-muted)]">Ingresos</dt><dd className="font-medium">{formatCurrency(r.ingresos)}</dd></div>
          <div><dt className="text-xs text-[var(--firme-muted)]">Egresos</dt><dd className="font-medium">{formatCurrency(r.egresos)}</dd></div>
          <div><dt className="text-xs text-[var(--firme-muted)]">Esperado</dt><dd className="font-medium">{formatCurrency(r.efectivoEsperado)}</dd></div>
          <div><dt className="text-xs text-[var(--firme-muted)]">Contado</dt><dd className="font-medium">{formatCurrency(r.importeContado)}</dd></div>
          <div><dt className="text-xs text-[var(--firme-muted)]">Diferencia</dt><dd className="font-medium">{formatCurrency(r.diferencia)}</dd></div>
          <div><dt className="text-xs text-[var(--firme-muted)]">Cobros</dt><dd className="font-medium">{r.cantidadCobros} · {formatCurrency(r.ventasCobradas)}</dd></div>
          <div><dt className="text-xs text-[var(--firme-muted)]">Gastos</dt><dd className="font-medium">{r.cantidadGastos} · {formatCurrency(r.gastos)}</dd></div>
        </dl>
      </Panel>

      <Panel title="Movimientos" subtitle={`${detalle.movimientos.length} registros`}>
        {detalle.movimientos.length === 0 ? <EmptyState title="Sin movimientos" description="La sesión no tiene movimientos." icon={ArrowLeftRight} /> : (
          <div className="overflow-x-auto max-h-72">
            <table className={tableClass}>
              <thead><tr><th className={thClass}>#</th><th className={thClass}>Fecha</th><th className={thClass}>Tipo</th><th className={thClass}>Cuenta</th><th className={thClass}>Importe</th><th className={thClass}>Estado</th></tr></thead>
              <tbody>
                {detalle.movimientos.map((m) => (
                  <tr key={m.id}>
                    <td className={tdClass}>{m.id}</td>
                    <td className={tdClass}>{formatDateTime(m.fecha)}</td>
                    <td className={tdClass}>{m.tipoMovimiento}</td>
                    <td className={tdClass}>{m.cuentaNombre}</td>
                    <td className={tdClass}>{m.signo === 1 ? '+' : '-'}{formatCurrency(m.importe)}</td>
                    <td className={tdClass}><StatusBadge value={m.estado} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>

      <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
        <Panel title="Gastos" subtitle={`${detalle.gastos.length} registros`}>
          {detalle.gastos.length === 0 ? <EmptyState title="Sin gastos" description="La sesión no tiene gastos." icon={ShoppingCart} /> : (
            <ul className="space-y-2 text-sm">
              {detalle.gastos.map((g) => (
                <li key={g.id} className="flex justify-between gap-2 border-b border-[var(--firme-border)]/60 pb-2">
                  <span>{g.categoria} · {g.concepto}</span>
                  <span className="font-medium">{formatCurrency(g.importe)}</span>
                </li>
              ))}
            </ul>
          )}
        </Panel>
        <Panel title="Cobros" subtitle={`${detalle.cobros.length} registros`}>
          {detalle.cobros.length === 0 ? <EmptyState title="Sin cobros" description="La sesión no tiene cobros." icon={HandCoins} /> : (
            <ul className="space-y-2 text-sm">
              {detalle.cobros.map((c) => (
                <li key={c.id} className="flex justify-between gap-2 border-b border-[var(--firme-border)]/60 pb-2">
                  <span>Venta #{c.idVenta} · {c.medioPago}</span>
                  <span className="font-medium">{formatCurrency(c.importeAplicado)}</span>
                </li>
              ))}
            </ul>
          )}
        </Panel>
        <Panel title="Arqueos" subtitle={`${detalle.arqueos.length} registros`}>
          {detalle.arqueos.length === 0 ? <EmptyState title="Sin arqueos" description="La sesión no tiene arqueos." icon={ClipboardList} /> : (
            <ul className="space-y-2 text-sm">
              {detalle.arqueos.map((a) => (
                <li key={a.id} className="flex justify-between gap-2 border-b border-[var(--firme-border)]/60 pb-2">
                  <span>{formatDateTime(a.fecha)} · esperado {formatCurrency(a.efectivoEsperado)}</span>
                  <span className="font-medium">contado {formatCurrency(a.efectivoContado)}</span>
                </li>
              ))}
            </ul>
          )}
        </Panel>
        <Panel title="Traspasos" subtitle={`${detalle.traspasos.length} registros`}>
          {detalle.traspasos.length === 0 ? <EmptyState title="Sin traspasos" description="La sesión no tiene traspasos." icon={ArrowLeftRight} /> : (
            <ul className="space-y-2 text-sm">
              {detalle.traspasos.map((t) => (
                <li key={t.id} className="flex justify-between gap-2 border-b border-[var(--firme-border)]/60 pb-2">
                  <span>#{t.id} · {t.cajaNombre} · {formatCurrency(t.importe)}</span>
                  <StatusBadge value={t.estado} />
                </li>
              ))}
            </ul>
          )}
        </Panel>
      </div>
    </div>
  )
}

/* ===================================================================== */
/* Balance                                                              */
/* ===================================================================== */

function BalanceTab({ refreshKey }: TabProps) {
  const [balance, setBalance] = useState<Balance | null>(null)
  const [desde, setDesde] = useState(inicioMesISO())
  const [hasta, setHasta] = useState(hoyISO())
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const cargar = useCallback(async () => {
    try {
      setLoading(true)
      setError(null)
      setBalance(await cajaFinancieroService.balance(desde || undefined, hasta || undefined))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando el balance')
    } finally {
      setLoading(false)
    }
  }, [desde, hasta])

  useEffect(() => { void cargar() }, [cargar, refreshKey])

  return (
    <div className="space-y-4 sm:space-y-6">
      <Panel title="Período" subtitle="Balance financiero de caja">
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <Campo label="Desde">
            <input type="date" className={inputClass} value={desde} onChange={(e) => setDesde(e.target.value)} />
          </Campo>
          <Campo label="Hasta">
            <input type="date" className={inputClass} value={hasta} onChange={(e) => setHasta(e.target.value)} />
          </Campo>
          <div className="flex items-end">
            <button type="button" className={buttonSecondary} onClick={() => void cargar()} disabled={loading}>
              <RefreshCw size={16} /> {loading ? 'Cargando...' : 'Actualizar'}
            </button>
          </div>
        </div>
      </Panel>

      {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

      {balance && (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
            <StatCard title="Ingresos" value={formatCurrency(balance.ingresos)} detail="Sin aperturas" icon={HandCoins} tone="success" />
            <StatCard title="Egresos" value={formatCurrency(balance.egresos)} detail="Gastos, retiros, pagos y traspasos" icon={Banknote} tone="warning" />
            <StatCard title="Neto" value={formatCurrency(balance.neto)} detail="Ingresos - egresos" icon={Scale} tone={balance.neto < 0 ? 'danger' : 'default'} />
            <StatCard title="Aperturas" value={formatCurrency(balance.apertura)} detail="Fondos iniciales del período" icon={Landmark} />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
            <StatCard title="Ventas cobradas" value={formatCurrency(balance.ventasCobradas)} detail="Cobros confirmados" icon={CreditCard} />
            <StatCard title="Gastos" value={formatCurrency(balance.gastos)} detail="Gastos operativos" icon={ShoppingCart} />
            <StatCard title="Retiros" value={formatCurrency(balance.retiros)} detail="Retiros de efectivo" icon={Banknote} />
            <StatCard title="Pagos de compra" value={formatCurrency(balance.pagosCompra)} detail="Pagos a proveedores" icon={ShoppingCart} />
          </div>

          <div className="grid grid-cols-1 xl:grid-cols-2 gap-4 sm:gap-6">
            <BalanceTable title="Por tipo de movimiento" items={balance.porTipoMovimiento} />
            <BalanceTable title="Por cuenta" items={balance.porCuenta} />
            <BalanceTable title="Por medio de pago" items={balance.porMedioPago} />
            <BalanceTable title="Por día" items={balance.porDia} />
          </div>
        </>
      )}
    </div>
  )
}

function BalanceTable({ title, items }: { title: string; items: BalanceItem[] }) {
  return (
    <Panel title={title} subtitle={`${items.length} grupos`}>
      {items.length === 0 ? (
        <EmptyState title="Sin datos" description="No hay movimientos en el período." icon={Scale} />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm min-w-[420px]">
            <thead>
              <tr>
                <th className={thClass}>Concepto</th>
                <th className={thClass}>Ingresos</th>
                <th className={thClass}>Egresos</th>
                <th className={thClass}>Neto</th>
                <th className={thClass}>Cant.</th>
              </tr>
            </thead>
            <tbody>
              {items.map((i) => (
                <tr key={i.clave}>
                  <td className={tdClass}>{i.descripcion}</td>
                  <td className={tdClass}>{formatCurrency(i.ingresos)}</td>
                  <td className={tdClass}>{formatCurrency(i.egresos)}</td>
                  <td className={`${tdClass} font-medium ${i.neto < 0 ? 'text-red-700' : ''}`}>{formatCurrency(i.neto)}</td>
                  <td className={tdClass}>{i.cantidad}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Panel>
  )
}

/* ===================================================================== */
/* Página                                                               */
/* ===================================================================== */

export function CajaPage() {
  const { hasRole, user } = useAuth()
  const isAdmin = hasRole('Administrador')
  const [catalogos, setCatalogos] = useState<Catalogos>({ cajas: [], cuentas: [], medios: [], categorias: [], usuarios: [] })
  const [sesiones, setSesiones] = useState<SesionCaja[]>([])
  const [sesionId, setSesionId] = useState<number | null>(null)
  const [tab, setTab] = useState<Tab>('resumen')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<Notice>(null)
  const [refreshKey, setRefreshKey] = useState(0)

  const sesion = useMemo(
    () => sesiones.find((s) => s.id === sesionId) ?? null,
    [sesiones, sesionId],
  )

  const cargarSesiones = useCallback(async (preferId?: number) => {
    try {
      const abiertas = await cajaFinancieroService.listarSesiones({ estado: 'ABIERTA' })
      setSesiones(abiertas)
      setSesionId((prev) => {
        if (preferId && abiertas.some((s) => s.id === preferId)) return preferId
        if (prev && abiertas.some((s) => s.id === prev)) return prev
        return abiertas[0]?.id ?? null
      })
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando sesiones de caja')
    }
  }, [])

  const cargarCatalogos = useCallback(async () => {
    try {
      setLoading(true)
      setError(null)
      const [cajas, cuentas, medios, categorias] = await Promise.all([
        cajaFinancieroService.listarCajas(),
        cajaFinancieroService.listarCuentas(),
        cajaFinancieroService.listarMediosPago(),
        cajaFinancieroService.listarCategoriasGasto(),
      ])
      const usuarios = isAdmin ? await getUsuarios(undefined, true).catch(() => []) : []
      setCatalogos({ cajas, cuentas, medios, categorias, usuarios })
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando catálogos de caja')
    } finally {
      setLoading(false)
    }
  }, [isAdmin])

  useEffect(() => { void cargarCatalogos() }, [cargarCatalogos])
  useEffect(() => { void cargarSesiones() }, [cargarSesiones])

  const notificar = useCallback((n: NonNullable<Notice>, selectSesionId?: number) => {
    setNotice(n)
    setRefreshKey((k) => k + 1)
    void cargarSesiones(selectSesionId)
  }, [cargarSesiones])

  const props: TabProps = {
    sesion,
    sesionesAbiertas: sesiones,
    catalogos,
    isAdmin,
    usuarioId: user?.id ?? 0,
    refreshKey,
    onDone: notificar,
    goto: setTab,
  }

  return (
    <>
      <Header title="Caja Operativa" subtitle="Sesiones, cobros, gastos, arqueos, cierre y balance" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6 min-w-0">
        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
            <span>{error}</span>
            <button type="button" className={buttonSecondary} onClick={() => { void cargarCatalogos(); void cargarSesiones() }}>
              Reintentar
            </button>
          </div>
        )}

        <Aviso notice={notice} />

        <Panel
          title="Sesión de trabajo"
          subtitle="Seleccioná la sesión abierta que querés operar"
          action={
            <button type="button" className={buttonSecondary} onClick={() => { void cargarSesiones(); setRefreshKey((k) => k + 1) }} disabled={loading}>
              <RefreshCw size={16} /> Actualizar
            </button>
          }
        >
          {loading && sesiones.length === 0 ? (
            <Cargando text="Cargando caja..." />
          ) : (
            <div className="grid grid-cols-1 lg:grid-cols-3 gap-3 items-end">
              <Campo label="Sesión abierta">
                <select
                  className={inputClass}
                  value={sesionId ?? 0}
                  onChange={(e) => setSesionId(Number(e.target.value) || null)}
                  disabled={sesiones.length === 0}
                >
                  {sesiones.length === 0 && <option value={0}>Sin sesiones abiertas</option>}
                  {sesiones.map((s) => (
                    <option key={s.id} value={s.id}>
                      #{s.id} · {s.cajaNombre} · {s.usuarioApertura}
                    </option>
                  ))}
                </select>
              </Campo>
              <div className="text-sm text-[var(--firme-muted)]">
                {sesion ? (
                  <span className="inline-flex flex-wrap items-center gap-2">
                    <StatusBadge value={sesion.estado} />
                    <span>Apertura {formatDateTime(sesion.fechaApertura)}</span>
                  </span>
                ) : (
                  'No hay una sesión abierta. Podés abrir una desde Resumen.'
                )}
              </div>
              <div className="text-xs text-[var(--firme-muted)]">
                Roles habilitados: Administrador y Vendedor. Consulta no accede a la operación financiera.
              </div>
            </div>
          )}
        </Panel>

        <div className="flex flex-wrap gap-2">
          <TabButton active={tab === 'resumen'} onClick={() => setTab('resumen')} icon={Wallet}>Resumen</TabButton>
          <TabButton active={tab === 'operar'} onClick={() => setTab('operar')} icon={ArrowLeftRight}>Operar</TabButton>
          <TabButton active={tab === 'movimientos'} onClick={() => setTab('movimientos')} icon={ClipboardList}>Movimientos</TabButton>
          <TabButton active={tab === 'gastos'} onClick={() => setTab('gastos')} icon={ShoppingCart}>Gastos</TabButton>
          <TabButton active={tab === 'arqueo'} onClick={() => setTab('arqueo')} icon={Scale}>Arqueo / cierre</TabButton>
          <TabButton active={tab === 'historial'} onClick={() => setTab('historial')} icon={History}>Historial</TabButton>
          <TabButton active={tab === 'balance'} onClick={() => setTab('balance')} icon={Landmark}>Balance</TabButton>
        </div>

        {tab === 'resumen' && <ResumenTab {...props} />}
        {tab === 'operar' && <OperarTab {...props} />}
        {tab === 'movimientos' && <MovimientosTab {...props} />}
        {tab === 'gastos' && <GastosTab {...props} />}
        {tab === 'arqueo' && <ArqueoTab {...props} />}
        {tab === 'historial' && <HistorialTab {...props} />}
        {tab === 'balance' && <BalanceTab {...props} />}
      </main>
    </>
  )
}
