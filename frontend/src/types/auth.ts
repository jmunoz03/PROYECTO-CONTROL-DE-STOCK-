export interface AuthUser {
  id: number
  nombreUsuario: string
  nombre: string
  apellido: string
  email: string
  rol: string
  idRol: number
  token: string
}

export interface LoginRequest {
  username: string
  password: string
}

export interface AuthResponse {
  token: string | null
  tipo: string
  id: number
  nombreUsuario: string
  nombre: string
  apellido: string
  email: string
  rol: string
  idRol: number
}
