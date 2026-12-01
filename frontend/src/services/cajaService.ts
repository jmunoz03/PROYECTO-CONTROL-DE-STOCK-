import { apiDownload, apiGet } from './apiClient'
import type { CajaDiagnostico } from '../types/caja'

function qs(params: Record<string, string | number | undefined | null>): string {
  const sp = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') sp.set(k, String(v))
  }
  const s = sp.toString()
  return s ? `?${s}` : ''
}

export const cajaService = {
  diagnostico: (p: Record<string, string | undefined>) =>
    apiGet<CajaDiagnostico>(`/api/caja/diagnostico${qs(p)}`),
  exportExcel: (p: Record<string, string | undefined>) =>
    apiDownload(`/api/caja/diagnostico/export/excel${qs(p)}`, 'caja_diagnostico_teorico.xlsx'),
  exportPdf: (p: Record<string, string | undefined>) =>
    apiDownload(`/api/caja/diagnostico/export/pdf${qs(p)}`, 'caja_diagnostico_teorico.pdf'),
}
