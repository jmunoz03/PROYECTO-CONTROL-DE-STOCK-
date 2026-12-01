import { createContext, useContext } from 'react'

interface LayoutContextValue {
  sidebarOpen: boolean
  openSidebar: () => void
  closeSidebar: () => void
  toggleSidebar: () => void
}

export const LayoutContext = createContext<LayoutContextValue | null>(null)

export function useLayout() {
  const ctx = useContext(LayoutContext)
  if (!ctx) throw new Error('useLayout must be used within LayoutContext')
  return ctx
}
