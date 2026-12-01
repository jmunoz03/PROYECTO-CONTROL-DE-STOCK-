export interface BusquedaGlobalItem {
  tipo: string
  id: number
  titulo: string
  subtitulo: string
  ruta: string
  estado: string | null
}

export interface BusquedaGlobalGrupo {
  tipo: string
  label: string
  total: number
  items: BusquedaGlobalItem[]
}

export interface BusquedaGlobalResponse {
  query: string
  grupos: BusquedaGlobalGrupo[]
}
