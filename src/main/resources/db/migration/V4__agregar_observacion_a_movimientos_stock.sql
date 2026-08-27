-- ============================================================
-- V4 - Agregar observacion a movimientos_stock
-- ============================================================

ALTER TABLE movimientos_stock
    ADD COLUMN observacion VARCHAR(255);