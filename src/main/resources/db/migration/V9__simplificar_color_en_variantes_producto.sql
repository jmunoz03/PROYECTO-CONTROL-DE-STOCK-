ALTER TABLE variantes_producto
DROP FOREIGN KEY fk_variante_color;

ALTER TABLE variantes_producto
DROP INDEX idx_variante_color;

ALTER TABLE variantes_producto
DROP INDEX uk_variante_producto_color_talle;

ALTER TABLE variantes_producto
DROP COLUMN color_id;