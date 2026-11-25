import type { ReactNode } from 'react'

interface PanelProps {
  title: string
  subtitle?: string
  action?: ReactNode
  children: ReactNode
}

export function Panel({ title, subtitle, action, children }: PanelProps) {
  return (
    <section className="bg-white border border-[var(--firme-border)] rounded-2xl shadow-[0_1px_2px_rgba(16,24,40,0.03)] overflow-hidden">
      <div className="px-5 py-4 border-b border-[var(--firme-border)] flex items-center justify-between gap-4">
        <div>
          <h2 className="text-base font-semibold text-[var(--firme-text)]">{title}</h2>
          {subtitle && <p className="text-sm text-[var(--firme-muted)]">{subtitle}</p>}
        </div>
        {action}
      </div>
      <div className="p-5">{children}</div>
    </section>
  )
}