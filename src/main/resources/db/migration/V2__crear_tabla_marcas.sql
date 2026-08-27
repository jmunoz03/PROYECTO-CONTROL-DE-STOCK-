-- ============================================================
-- Firme38 Stock
-- V2 - Crear tabla marcas
-- ============================================================

CREATE TABLE marcas (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,

                        nombre VARCHAR(100) NOT NULL,

                        activo BOOLEAN NOT NULL DEFAULT TRUE,

                        CONSTRAINT uk_marca_nombre UNIQUE (nombre)
);