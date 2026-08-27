-- ============================================================
-- Firme38 Stock
-- V3 - Agregar descripción a marcas
-- ============================================================

ALTER TABLE marcas
    ADD COLUMN descripcion VARCHAR(255);