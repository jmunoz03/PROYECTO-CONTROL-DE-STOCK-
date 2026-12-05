interface StatusBadgeProps {
  value: string
}

const styles: Record<string, string> = {
  PENDIENTE: 'bg-amber-50 text-amber-700 border-amber-200',
  RECIBIDA: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  ANULADA: 'bg-red-50 text-red-700 border-red-200',
  CONFIRMADA: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  ENTRADA: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  SALIDA: 'bg-red-50 text-red-700 border-red-200',
  VENTA: 'bg-blue-50 text-blue-700 border-blue-200',
  DEVOLUCION: 'bg-violet-50 text-violet-700 border-violet-200',
  AJUSTE: 'bg-slate-100 text-slate-700 border-slate-200',
  ABIERTA: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  CERRADA: 'bg-slate-100 text-slate-700 border-slate-200',
  CONFIRMADO: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  ANULADO: 'bg-red-50 text-red-700 border-red-200',
  RECHAZADO: 'bg-red-50 text-red-700 border-red-200',
  ACTIVA: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  INACTIVA: 'bg-slate-100 text-slate-700 border-slate-200',
}

export function StatusBadge({ value }: StatusBadgeProps) {
  const cls = styles[value.toUpperCase()] ?? 'bg-slate-100 text-slate-700 border-slate-200'
  return (
    <span className={`inline-flex items-center px-2.5 py-1 rounded-full text-xs font-medium border ${cls}`}>
      {value}
    </span>
  )
}