interface Props {
  page: number
  totalPages: number
  totalElements: number
  onPage: (p: number) => void
}

export function PaginationBar({ page, totalPages, totalElements, onPage }: Props) {
  if (totalPages <= 1) return <div className="text-xs text-[var(--firme-muted)] mt-3">{totalElements} registro(s)</div>
  return (
    <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mt-4 text-sm">
      <div className="text-[var(--firme-muted)]">{totalElements} registro(s) · Página {page + 1} de {totalPages}</div>
      <div className="flex gap-2">
        <button type="button" disabled={page <= 0} onClick={() => onPage(page - 1)} className="px-3 py-1.5 rounded border border-[var(--firme-border)] disabled:opacity-50">Anterior</button>
        <button type="button" disabled={page >= totalPages - 1} onClick={() => onPage(page + 1)} className="px-3 py-1.5 rounded border border-[var(--firme-border)] disabled:opacity-50">Siguiente</button>
      </div>
    </div>
  )
}
