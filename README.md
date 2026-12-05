# Firme38 Stock

Sistema de gestión comercial, ventas e inventario para **Firme38**, un negocio de indumentaria urbana. El objetivo es centralizar la administración de productos, variantes, compras, ventas, stock y operaciones financieras, con una arquitectura preparada para crecer hacia una solución integral de gestión comercial.

## Tecnologías

### Backend
- Java 17
- Spring Boot 3.3.4
- Spring Data JPA
- Maven
- SQL Server
- API REST
- Autenticación y autorización mediante JWT y roles

### Frontend
- React
- TypeScript
- Vite
- Tailwind CSS v4
- React Router
- Lucide React

### Base de datos
- Microsoft SQL Server Express
- Procedimientos almacenados (Stored Procedures)
- Triggers
- Claves primarias y foráneas
- Restricciones e integridad referencial
- Scripts SQL versionados

## Arquitectura

El proyecto está organizado en dos aplicaciones independientes:

```text
PROYECTO-CONTROL-DE-STOCK/
│
├── backend/
│   ├── src/
│   │   └── main/
│   │       ├── java/
│   │       └── resources/
│   ├── pom.xml
│   └── ...
│
├── frontend/
│   ├── src/
│   ├── package.json
│   └── ...
│
├── docs/
│   └── Documentación técnica
│
└── README.md
```

### Backend

Implementa la lógica de negocio y expone los endpoints REST que consume el frontend.

Se utiliza una arquitectura por capas, con separación de responsabilidades:

- `controller`: endpoints y recepción de solicitudes.
- `service`: lógica de negocio.
- `repository`: acceso a datos.
- `model`: modelos y entidades.
- `dto`: objetos de transferencia de datos.
- `mapper`: transformación de objetos.
- `exception`: manejo de excepciones.
- `config`: configuración de la aplicación.

### Frontend

Aplicación web desarrollada con React y TypeScript.

Incluye navegación entre módulos, componentes reutilizables, comunicación con la API y diseño responsive para distintos tamaños de pantalla.

## Funcionalidades implementadas

El sistema cuenta con los siguientes módulos:

| Módulo | Funcionalidades |
|---|---|
| Dashboard | Resumen e indicadores del negocio |
| Productos | Consulta, filtros y detalle de productos |
| Variantes | Gestión y consulta de variantes |
| Stock | Consulta de existencias y alertas de stock bajo |
| Movimientos de stock | Registro y consulta de movimientos |
| Ventas | Registro, consulta, detalle y anulación |
| Compras | Registro, recepción y consulta |
| Proveedores | Consulta de proveedores |
| Clientes | Gestión y consulta |
| Usuarios y roles | Autenticación y control de acceso |
| Categorías y marcas | Organización del catálogo |
| Caja | Diagnóstico y consulta de información financiera |
| Configuración | Parámetros de configuración del negocio |

**Nota:** el alcance de cada pantalla y operación puede variar según el estado de implementación. No todas las funcionalidades tienen todavía una interfaz completa.

## Base de datos y seguridad

El proyecto utiliza SQL Server y mantiene una separación entre el entorno de producción y el entorno de pruebas.

- `SIAM`: base de datos de producción.
- `SIAM_TEST`: base de datos destinada a pruebas y verificaciones.

### Reglas de seguridad

- Las pruebas y escrituras de desarrollo deben realizarse exclusivamente sobre `SIAM_TEST`.
- No ejecutar pruebas mutantes contra producción.
- No modificar manualmente el stock actual.
- Las modificaciones de stock deben realizarse mediante los procedimientos almacenados y triggers correspondientes.
- No eliminar ventas, compras ni movimientos históricos.
- No exponer SQL Server directamente a Internet.
- No almacenar contraseñas, tokens ni credenciales en el repositorio.

Las operaciones financieras utilizan procedimientos almacenados, controles de autorización, transacciones, validaciones e idempotencia.

## Requisitos para ejecutar el proyecto

- Java 17.
- Maven.
- Node.js y npm.
- Microsoft SQL Server Express.
- IntelliJ IDEA u otro IDE compatible con Java.
- Un editor compatible con React y TypeScript.

## Cómo abrir el proyecto

### Backend

1. Abrir IntelliJ IDEA.
2. Seleccionar `File > Open`.
3. Elegir la carpeta `backend`.
4. Importar el proyecto como Maven.
5. Configurar Java 17 como SDK.
6. Esperar a que Maven descargue las dependencias.

Para compilar:

```bash
mvn clean compile
```

Para ejecutar las pruebas:

```bash
mvn test
```

**Importante:** antes de iniciar el backend, verificar la configuración de conexión y el puerto. Las pruebas de integración y las operaciones de desarrollo deben utilizar exclusivamente `SIAM_TEST` y el puerto de pruebas `8081`. No iniciar accidentalmente el entorno de producción en el puerto `8080`.

### Frontend

1. Abrir una terminal.
2. Ingresar a la carpeta `frontend`.
3. Instalar las dependencias.
4. Iniciar el servidor de desarrollo.

```bash
cd frontend
npm install
npm run dev
```

Para generar una compilación de producción:

```bash
npm run build
```

Vite mostrará la dirección local donde se puede abrir la aplicación.

## Documentación

La carpeta `docs/` contiene documentación técnica de las etapas de desarrollo, decisiones de arquitectura, verificaciones y cambios de base de datos.

Se recomienda consultar esa documentación antes de modificar procedimientos almacenados, triggers, migraciones o módulos existentes.

## Estado del desarrollo

El proyecto se encuentra en desarrollo incremental.

Las etapas funcionales iniciales (1 a 9) están implementadas. La etapa 10 incorpora las funcionalidades de caja y balance.

### Etapa 10 — Caja y balance

- 10.1: diagnóstico financiero y consultas históricas.
- 10.2: infraestructura financiera, pagos, movimientos y reversiones.
- 10.2.1: campaña de verificación, auditoría y cierre de seguridad.

**Estado de 10.2.1: pendiente de cierre definitivo.**

No se debe considerar finalizada hasta completar las verificaciones técnicas, pruebas de integración, concurrencia, auditoría y reconciliación de stock por variante.

## Próximas funcionalidades

El roadmap contempla:

1. Caja y balance completos.
2. Punto de venta avanzado.
3. Cuentas por cobrar y pagar.
4. Costos y ganancias reales.
5. Gestión avanzada de inventario.
6. Reportes y estadísticas.
7. Empleados y permisos personalizados.
8. Catálogo virtual.
9. Pedidos mediante WhatsApp.
10. Evaluación de integración con ARCA.

## Objetivo

Construir una plataforma de gestión integral para Firme38, con información centralizada, trazabilidad de las operaciones, seguridad en el manejo de datos y una experiencia de uso adaptada tanto a computadoras como a dispositivos móviles.
