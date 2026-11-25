import type { LucideIcon } from 'lucide-react'
import { Inbox } from 'lucide-react'

interface EmptyStateProps {
  title: string
  description: string
  icon?: LucideIcon
}

export function EmptyState({ title, description, icon: Icon = Inbox }: EmptyStateProps) {
  return (
    <div className="py-10 px-4 text-center flex flex-col items-center">
      <div className="h-12 w-12 rounded-xl bg-[var(--firme-surface-alt)] text-[var(--firme-muted)] flex items-center justify-center mb-3">
        <Icon size={22} />
      </div>
      <p className="font-medium text-[var(--firme-text)]">{title}</p>
      <p className="text-sm text-[var(--firme-muted)] mt-1 max-w-md">{description}</p>
    </div>
  )
}