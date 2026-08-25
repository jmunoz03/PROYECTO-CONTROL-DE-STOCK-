-- ============================================================
-- Firme38 Stock
-- V1 - Estructura inicial de la base de datos
-- ============================================================


-- ============================================================
-- 1. CATEGORIAS
-- ============================================================

CREATE TABLE categorias (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE,

    CONSTRAINT uk_categoria_nombre UNIQUE (nombre)
);


-- ============================================================
-- 2. COLORES
-- ============================================================

CREATE TABLE colores (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(50) NOT NULL,
    codigo_hex VARCHAR(7),

    CONSTRAINT uk_color_nombre UNIQUE (nombre)
);


-- ============================================================
-- 3. TALLES
-- ============================================================

CREATE TABLE talles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(20) NOT NULL,
    orden INT NOT NULL,

    CONSTRAINT uk_talle_nombre UNIQUE (nombre)
);


-- ============================================================
-- 4. PRODUCTOS
-- ============================================================

CREATE TABLE productos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    nombre VARCHAR(150) NOT NULL,
    descripcion VARCHAR(500),

    precio_compra DECIMAL(10,2) NOT NULL,
    precio_venta DECIMAL(10,2) NOT NULL,

    categoria_id BIGINT NOT NULL,

    activo BOOLEAN NOT NULL DEFAULT TRUE,

    fecha_creacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_producto_categoria
        FOREIGN KEY (categoria_id)
        REFERENCES categorias(id)
);


-- ============================================================
-- 5. VARIANTES DE PRODUCTO
-- ============================================================

CREATE TABLE variantes_producto (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    producto_id BIGINT NOT NULL,
    color_id BIGINT NOT NULL,
    talle_id BIGINT NOT NULL,

    codigo VARCHAR(50),

    stock INT NOT NULL DEFAULT 0,
    stock_minimo INT NOT NULL DEFAULT 0,

    activo BOOLEAN NOT NULL DEFAULT TRUE,

    fecha_creacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT fk_variante_producto
        FOREIGN KEY (producto_id)
        REFERENCES productos(id),

    CONSTRAINT fk_variante_color
        FOREIGN KEY (color_id)
        REFERENCES colores(id),

    CONSTRAINT fk_variante_talle
        FOREIGN KEY (talle_id)
        REFERENCES talles(id),

    CONSTRAINT uk_variante_codigo
        UNIQUE (codigo),

    CONSTRAINT uk_variante_producto_color_talle
        UNIQUE (producto_id, color_id, talle_id),

    CONSTRAINT chk_variante_stock
        CHECK (stock >= 0),

    CONSTRAINT chk_variante_stock_minimo
        CHECK (stock_minimo >= 0)
);


-- ============================================================
-- 6. MOVIMIENTOS DE STOCK
-- ============================================================

CREATE TABLE movimientos_stock (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    variante_producto_id BIGINT NOT NULL,

    tipo VARCHAR(30) NOT NULL,

    cantidad INT NOT NULL,

    stock_anterior INT NOT NULL,
    stock_posterior INT NOT NULL,

    motivo VARCHAR(255),

    fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_movimiento_variante
        FOREIGN KEY (variante_producto_id)
        REFERENCES variantes_producto(id),

    CONSTRAINT chk_movimiento_cantidad
        CHECK (cantidad > 0)
);


-- ============================================================
-- 7. VENTAS
-- ============================================================

CREATE TABLE ventas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    total DECIMAL(10,2) NOT NULL DEFAULT 0,

    metodo_pago VARCHAR(30),

    observaciones VARCHAR(500)
);


-- ============================================================
-- 8. DETALLES DE VENTA
-- ============================================================

CREATE TABLE detalles_venta (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    venta_id BIGINT NOT NULL,
    variante_producto_id BIGINT NOT NULL,

    cantidad INT NOT NULL,

    precio_unitario DECIMAL(10,2) NOT NULL,

    subtotal DECIMAL(10,2) NOT NULL,

    CONSTRAINT fk_detalle_venta
        FOREIGN KEY (venta_id)
        REFERENCES ventas(id),

    CONSTRAINT fk_detalle_variante
        FOREIGN KEY (variante_producto_id)
        REFERENCES variantes_producto(id),

    CONSTRAINT chk_detalle_cantidad
        CHECK (cantidad > 0),

    CONSTRAINT chk_detalle_precio
        CHECK (precio_unitario >= 0)
);


-- ============================================================
-- 9. INDICES
-- ============================================================

CREATE INDEX idx_producto_categoria
    ON productos(categoria_id);

CREATE INDEX idx_variante_producto
    ON variantes_producto(producto_id);

CREATE INDEX idx_variante_color
    ON variantes_producto(color_id);

CREATE INDEX idx_variante_talle
    ON variantes_producto(talle_id);

CREATE INDEX idx_movimiento_variante
    ON movimientos_stock(variante_producto_id);

CREATE INDEX idx_movimiento_fecha
    ON movimientos_stock(fecha);

CREATE INDEX idx_venta_fecha
    ON ventas(fecha);

CREATE INDEX idx_detalle_venta
    ON detalles_venta(venta_id);

CREATE INDEX idx_detalle_variante
    ON detalles_venta(variante_producto_id);