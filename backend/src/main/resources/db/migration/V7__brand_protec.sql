INSERT INTO brand (name, slug)
VALUES ('Protec', 'protec')
ON CONFLICT (slug) DO NOTHING;

SELECT setval(pg_get_serial_sequence('brand', 'id'), COALESCE((SELECT max(id) FROM brand), 1));
