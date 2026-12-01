import { Download } from 'lucide-react'

interface Props {
  onExportExcel: () => void
  onExportPdf: () => void
  disabled?: boolean
}

export function ExportButtons({ onExportExcel, onExportPdf, disabled }: Props) {
  return (
    <div className="flex gap-2 flex-wrap">
      <button type="button" disabled={disabled} onClick={onExportExcel} className="inline-flex items-center gap-2 px-3 py-2 rounded-lg border border-[var(--firme-border)] bg-white text-sm hover:bg-gray-50 disabled:opacity-50">
        <Download size={15} /> Excel
      </button>
      <button type="button" disabled={disabled} onClick={onExportPdf} className="inline-flex items-center gap-2 px-3 py-2 rounded-lg border border-[var(--firme-border)] bg-white text-sm hover:bg-gray-50 disabled:opacity-50">
        <Download size={15} /> PDF
      </button>
    </div>
  )
}
