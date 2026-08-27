ALTER TABLE variantes_producto
DROP FOREIGN KEY fk_variante_talle;

ALTER TABLE variantes_producto
DROP INDEX idx_variante_talle;

ALTER TABLE variantes_producto
DROP COLUMN talle_id;