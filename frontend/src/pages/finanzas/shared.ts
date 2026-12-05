export const inputClass =
  'w-full rounded-lg border border-[var(--firme-border)] bg-white px-3 py-2 text-sm text-[var(--firme-text)] focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/30'
export const labelClass = 'block text-xs font-medium text-[var(--firme-muted)] mb-1'
export const buttonPrimary =
  'inline-flex items-center justify-center gap-2 rounded-lg bg-[var(--firme-primary)] px-3 py-2 text-sm font-medium text-white hover:brightness-95 disabled:opacity-60'
export const buttonSecondary =
  'inline-flex items-center justify-center gap-2 rounded-lg border border-[var(--firme-border)] bg-white px-3 py-2 text-sm hover:bg-gray-50 disabled:opacity-60'
export const tableClass = 'w-full text-sm min-w-[720px]'
export const thClass =
  'text-left text-xs font-semibold uppercase tracking-wide text-[var(--firme-muted)] px-3 py-2 border-b border-[var(--firme-border)]'
export const tdClass = 'px-3 py-2 border-b border-[var(--firme-border)]/60 align-top'

export function nuevaClave(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}

export function hoyISO(): string {
  return new Date().toISOString().slice(0, 10)
}

export function inicioMesISO(): string {
  const hoy = new Date()
  return new Date(hoy.getFullYear(), hoy.getMonth(), 1).toISOString().slice(0, 10)
}

export function finMesISO(): string {
  const hoy = new Date()
  return new Date(hoy.getFullYear(), hoy.getMonth() + 1, 0).toISOString().slice(0, 10)
}

export function formatFecha(value: string | null | undefined): string {
  if (!value) return '-'
  const soloFecha = value.slice(0, 10)
  const [anio, mes, dia] = soloFecha.split('-')
  if (!anio || !mes || !dia) return value
  return `${dia}/${mes}/${anio}`
}
