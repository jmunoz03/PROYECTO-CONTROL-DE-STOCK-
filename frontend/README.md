# Firme38 Frontend

Interfaz gráfica (primera etapa) para Firme38 - Sistema de Control de Stock.

## Stack

- React + TypeScript + Vite
- Tailwind CSS v4 (`@tailwindcss/vite`)
- React Router
- Lucide React

## Requisitos

- Node.js 20+ (probado con Node 26)
- npm
- Backend Spring Boot corriendo en modo pruebas

## Configuración de desarrollo (SIAM_TEST)

El frontend **no debe conectarse a producción SIAM**. Para desarrollo, usar el backend apuntando a `SIAM_TEST` en el puerto `8081`.

1. Levantar el backend con configuración temporal a SIAM_TEST (ejemplo PowerShell, desde la raíz del proyecto):

```powershell
cd C:\Users\Jairo\Desktop\PROYECTO-CONTROL-DE-STOCK-
$props = Get-Content ".\src\main\resources\application.properties"
$pw = ($props | Where-Object { $_ -match '^spring.datasource.password=' } | Select-Object -First 1) -replace '^spring.datasource.password=',''
.\mvnw.cmd -DskipTests "-Dspring-boot.run.arguments=--spring.datasource.url=jdbc:sqlserver://localhost;instanceName=SQLEXPRESS;databaseName=SIAM_TEST;encrypt=true;trustServerCertificate=true --server.port=8081 --spring.datasource.password=$pw" spring-boot:run
```

> No modificar `application.properties` permanentemente. Usar solo argumentos temporales.

2. El frontend en desarrollo usa proxy de Vite hacia `http://localhost:8081` (configurado en `vite.config.ts`). El archivo `.env.development` deja `VITE_API_BASE_URL` vacío para usar el proxy.

## Ejecutar en Windows

Desde PowerShell:

```powershell
cd C:\Users\Jairo\Desktop\PROYECTO-CONTROL-DE-STOCK-\frontend
npm install
npm run dev
```

Abrir: http://localhost:5173

## Build de verificación

```powershell
cd C:\Users\Jairo\Desktop\PROYECTO-CONTROL-DE-STOCK-\frontend
npm run build
```

## Estructura

```text
src/
  components/
    layout/      # Sidebar, Header, AppLayout
    ui/          # StatCard, Panel, EmptyState, StatusBadge
  config/        # env
  pages/         # Dashboard y placeholders
  services/      # apiClient, dashboardService
  types/         # Tipos TS basados en DTOs reales
  utils/         # formateo fecha/moneda
```

## Notas de integración

- Se inspeccionaron endpoints reales del backend antes de usarlos.
- Dashboard consume: `GET /productos`, `GET /api/variantes`, `GET /api/movimientos-stock`, `GET /api/compras`.
- "Ventas del día" no tiene endpoint de resumen en backend: se muestra estado no disponible.
- Alertas de stock bajo se calculan desde variantes reales (`stockActual <= stockMinimo`).
- No se realizan operaciones POST/PUT/DELETE desde el frontend en esta etapa.