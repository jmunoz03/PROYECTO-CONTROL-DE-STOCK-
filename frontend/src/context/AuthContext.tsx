import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import type { AuthUser, LoginRequest } from '../types/auth'
import * as authService from '../services/authService'
import { clearStoredAuth, getStoredAuth, setStoredAuth } from '../services/authStorage'

interface AuthContextValue {
  user: AuthUser | null
  loading: boolean
  login: (req: LoginRequest) => Promise<void>
  logout: () => Promise<void>
  hasRole: (...roles: string[]) => boolean
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined)

function toAuthUser(res: { token: string | null; id: number; nombreUsuario: string; nombre: string; apellido: string; email: string; rol: string; idRol: number }, token: string): AuthUser {
  return {
    id: res.id,
    nombreUsuario: res.nombreUsuario,
    nombre: res.nombre,
    apellido: res.apellido,
    email: res.email,
    rol: res.rol,
    idRol: res.idRol,
    token,
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(() => getStoredAuth())
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const onUnauthorized = () => {
      clearStoredAuth()
      setUser(null)
    }
    window.addEventListener('firme38:unauthorized', onUnauthorized)
    return () => window.removeEventListener('firme38:unauthorized', onUnauthorized)
  }, [])

  useEffect(() => {
    let active = true
    ;(async () => {
      const stored = getStoredAuth()
      if (!stored?.token) {
        if (active) setLoading(false)
        return
      }
      try {
        const me = await authService.me()
        if (!active) return
        const next = toAuthUser(me, stored.token)
        setStoredAuth(next)
        setUser(next)
      } catch {
        if (!active) return
        clearStoredAuth()
        setUser(null)
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { active = false }
  }, [])

  const value = useMemo<AuthContextValue>(() => ({
    user,
    loading,
    async login(req: LoginRequest) {
      const res = await authService.login(req)
      if (!res.token) throw new Error('No se recibió token de autenticación')
      const next = toAuthUser(res, res.token)
      setStoredAuth(next)
      setUser(next)
    },
    async logout() {
      try { await authService.logout() } catch { /* ignore */ }
      clearStoredAuth()
      setUser(null)
    },
    hasRole: (...roles: string[]) => {
      if (!user) return false
      return roles.includes(user.rol)
    },
  }), [user, loading])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth debe usarse dentro de AuthProvider')
  return ctx
}
