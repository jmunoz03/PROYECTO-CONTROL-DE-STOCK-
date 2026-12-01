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
    <div className="bg-white border border-[var(--firme-border)] rounded-2xl p-4 sm:p-5 shadow-[0_1px_2px_rgba(16,24,40,0.03)] min-w-0">
      <div className="flex items-start justify-between gap-3 sm:gap-4">
        <div className="min-w-0">
          <p className="text-sm text-[var(--firme-muted)] leading-snug">{title}</p>
          <p className="mt-2 text-2xl sm:text-3xl font-semibold tracking-tight text-[var(--firme-text)] break-words">{value}</p>
          <p className="mt-2 text-xs text-[var(--firme-muted)] leading-snug">{detail}</p>
        </div>
        <div className={`h-10 w-10 sm:h-11 sm:w-11 rounded-xl flex items-center justify-center shrink-0 ${toneStyles[tone]}`}>
          <Icon size={20} />
        </div>
      </div>
    </div>
  )
}