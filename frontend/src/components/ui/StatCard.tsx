import type { LucideIcon } from 'lucide-react'

interface StatCardProps {
  title: string
  value: string | number
  detail: string
  icon: LucideIcon
  tone?: 'default' | 'warning' | 'danger' | 'success'
}

const toneStyles = {
  default: 'bg-[var(--firme-primary-soft)] text-[var(--firme-primary)]',
  warning: 'bg-amber-50 text-amber-700',
  danger: 'bg-red-50 text-red-700',
  success: 'bg-emerald-50 text-emerald-700',
}

export function StatCard({ title, value, detail, icon: Icon, tone = 'default' }: StatCardProps) {
  return (
    <div className="bg-white border border-[var(--firme-border)] rounded-2xl p-5 shadow-[0_1px_2px_rgba(16,24,40,0.03)]">
      <div className="flex items-start justify-between gap-4">
        <div>
          <p className="text-sm text-[var(--firme-muted)]">{title}</p>
          <p className="mt-2 text-3xl font-semibold tracking-tight text-[var(--firme-text)]">{value}</p>
          <p className="mt-2 text-xs text-[var(--firme-muted)]">{detail}</p>
        </div>
        <div className={`h-11 w-11 rounded-xl flex items-center justify-center ${toneStyles[tone]}`}>
          <Icon size={20} />
        </div>
      </div>
    </div>
  )
}