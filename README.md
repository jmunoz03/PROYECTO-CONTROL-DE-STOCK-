# Firme38 Stock — Backend

Sistema de gestion, ventas e inventario para un local de ropa urbana.

## Stack

- Java 17
- Spring Boot 3.3.4
- Spring Data JPA
- MySQL
- Flyway (migraciones de base de datos)
- Maven

## Como abrir el proyecto en IntelliJ

1. `File > Open...` y seleccionar la carpeta `backend` (la que contiene `pom.xml`).
2. IntelliJ va a detectar que es un proyecto Maven y va a ofrecer importarlo. Aceptar.
3. Esperar a que descargue las dependencias (primera vez puede tardar unos minutos).
4. Verificar el SDK del proyecto: `File > Project Structure > Project` → Java 17.
5. Si usas Lombok (ya esta en el `pom.xml`), instalar el plugin "Lombok" desde
   `Settings > Plugins` y habilitar "Annotation Processing" en
   `Settings > Build, Execution, Deployment > Compiler > Annotation Processors`.

## Estado actual

Este es el esqueleto inicial del proyecto (Paso 4 del plan de trabajo).
Contiene:

- Estructura de paquetes en capas (`controller`, `service`, `repository`,
  `model`, `dto`, `mapper`, `exception`, `config`).
- `pom.xml` con las dependencias base.
- Clase principal `StockApplication`.
- `application.properties` con configuracion de MySQL y Flyway
  (valores por defecto, se ajustan en el Paso 5).

Todavia NO contiene entidades, ni la base de datos configurada, ni
endpoints. Eso corresponde a los pasos siguientes del plan.

## Proximos pasos

- Paso 5: configurar la base de datos MySQL. (LISTO)
- Paso 6: crear las primeras entidades (`Categoria`, `Producto`, `VarianteProducto`).
- Paso 7: CRUD completo de productos.
- Paso 8: control y movimientos de stock.
- Paso 9: sistema de ventas.
