import type { ChangeEvent } from 'react'

export interface PeriodValue {
  periodo: string
  desde: string
  hasta: string
}

const PERIODOS = [
  { value: 'HOY', label: 'Hoy' },
  { value: 'AYER', label: 'Ayer' },
  { value: 'ULTIMOS_7_DIAS', label: 'Últimos 7 días' },
  { value: 'ULTIMOS_30_DIAS', label: 'Últimos 30 días' },
  { value: 'ESTA_SEMANA', label: 'Esta semana' },
  { value: 'SEMANA_ANTERIOR', label: 'Semana anterior' },
  { value: 'ESTE_MES', label: 'Este mes' },
  { value: 'MES_ANTERIOR', label: 'Mes anterior' },
  { value: 'ESTE_ANIO', label: 'Este año' },
  { value: 'PERSONALIZADO', label: 'Personalizado' },
]

export function PeriodFilter({ value, onChange }: { value: PeriodValue; onChange: (v: PeriodValue) => void }) {
  function set<K extends keyof PeriodValue>(k: K, v: PeriodValue[K]) {
    onChange({ ...value, [k]: v })
  }
  return (
    <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
      <label className="text-sm">
        <span className="text-[var(--firme-muted)]">Período</span>
        <select className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={value.periodo} onChange={(e: ChangeEvent<HTMLSelectElement>) => set('periodo', e.target.value)}>
          {PERIODOS.map(p => <option key={p.value} value={p.value}>{p.label}</option>)}
        </select>
      </label>
      <label className="text-sm">
        <span className="text-[var(--firme-muted)]">Desde</span>
        <input type="date" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={value.desde} onChange={e => set('desde', e.target.value)} disabled={value.periodo !== 'PERSONALIZADO'} />
      </label>
      <label className="text-sm">
        <span className="text-[var(--firme-muted)]">Hasta</span>
        <input type="date" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={value.hasta} onChange={e => set('hasta', e.target.value)} disabled={value.periodo !== 'PERSONALIZADO'} />
      </label>
    </div>
  )
}
