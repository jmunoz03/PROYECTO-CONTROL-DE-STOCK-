import { apiGet } from './apiClient'
import type { Notificacion, NotificacionResumen } from '../types/notificacion'

export async function listarNotificaciones(limite = 30): Promise<Notificacion[]> {
  const params = new URLSearchParams()
  params.set('limite', String(limite))
  return apiGet<Notificacion[]>(`/api/notificaciones?${params.toString()}`)
}

export async function obtenerResumenNotificaciones(): Promise<NotificacionResumen> {
  return apiGet<NotificacionResumen>('/api/notificaciones/resumen')
}

const STORAGE_PREFIX = 'firme38_notificaciones_leidas_'

function storageKey(userId: number | string) {
  return `${STORAGE_PREFIX}${userId}`
}

export function getLeidas(userId: number | string): Set<string> {
  try {
    const raw = localStorage.getItem(storageKey(userId))
    if (!raw) return new Set()
    const parsed = JSON.parse(raw) as unknown
    if (!Array.isArray(parsed)) return new Set()
    return new Set(parsed.filter((x): x is string => typeof x === 'string'))
  } catch {
    return new Set()
  }
}

export function marcarLeida(userId: number | string, clave: string): Set<string> {
  const leidas = getLeidas(userId)
  leidas.add(clave)
  localStorage.setItem(storageKey(userId), JSON.stringify(Array.from(leidas)))
  return leidas
}

export function marcarTodasLeidas(userId: number | string, claves: string[]): Set<string> {
  const leidas = getLeidas(userId)
  claves.forEach((c) => leidas.add(c))
  localStorage.setItem(storageKey(userId), JSON.stringify(Array.from(leidas)))
  return leidas
}
