import { useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { Store, LogIn } from 'lucide-react'
import { useAuth } from '../context/AuthContext'

export function LoginPage() {
  const { user, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from || '/'

  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  if (user) return <Navigate to={from} replace />

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    setLoading(true)
    try {
      await login({ username: username.trim(), password })
      navigate(from, { replace: true })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'No se pudo iniciar sesión')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-screen bg-[var(--firme-bg)] flex items-center justify-center p-4">
      <div className="w-full max-w-md bg-white border border-[var(--firme-border)] rounded-2xl shadow-sm p-8">
        <div className="flex items-center gap-3 mb-6">
          <div className="h-11 w-11 rounded-xl bg-[var(--firme-primary)] flex items-center justify-center text-white">
            <Store size={22} />
          </div>
          <div>
            <h1 className="text-xl font-semibold text-[var(--firme-text)]">FIRME38</h1>
            <p className="text-sm text-[var(--firme-muted)]">Iniciar sesión</p>
          </div>
        </div>

        {error && <div className="mb-4 rounded-lg border border-red-200 bg-red-50 text-red-700 px-3 py-2 text-sm">{error}</div>}

        <form onSubmit={onSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-[var(--firme-text)] mb-1">Usuario o email</label>
            <input
              className="w-full rounded-lg border border-[var(--firme-border)] px-3 py-2.5 text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)]"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              autoComplete="username"
              required
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-[var(--firme-text)] mb-1">Contraseña</label>
            <input
              type="password"
              className="w-full rounded-lg border border-[var(--firme-border)] px-3 py-2.5 text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)]"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete="current-password"
              required
            />
          </div>
          <button
            type="submit"
            disabled={loading}
            className="w-full inline-flex items-center justify-center gap-2 rounded-lg bg-[var(--firme-primary)] text-white px-4 py-2.5 text-sm font-medium hover:opacity-95 disabled:opacity-60"
          >
            <LogIn size={16} />
            {loading ? 'Ingresando...' : 'Ingresar'}
          </button>
        </form>
      </div>
    </div>
  )
}
