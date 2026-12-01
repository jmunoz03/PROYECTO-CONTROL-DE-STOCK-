import type { ReactNode } from 'react'

interface PanelProps {
  title: string
  subtitle?: string
  action?: ReactNode
  children: ReactNode
}

export function Panel({ title, subtitle, action, children }: PanelProps) {
  return (
    <section className="bg-white border border-[var(--firme-border)] rounded-2xl shadow-[0_1px_2px_rgba(16,24,40,0.03)] overflow-hidden min-w-0">
      <div className="px-4 sm:px-5 py-4 border-b border-[var(--firme-border)] flex flex-col sm:flex-row sm:items-center justify-between gap-3 sm:gap-4">
        <div className="min-w-0">
          <h2 className="text-base font-semibold text-[var(--firme-text)]">{title}</h2>
          {subtitle && <p className="text-sm text-[var(--firme-muted)] leading-snug">{subtitle}</p>}
        </div>
        {action ? <div className="shrink-0 flex flex-wrap gap-2">{action}</div> : null}
      </div>
      <div className="p-4 sm:p-5 min-w-0">{children}</div>
    </section>
  )
}