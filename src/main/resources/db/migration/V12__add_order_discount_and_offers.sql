-- Store promotional discount and applied offers snapshot on Click & Collect orders (SLE-61)
ALTER TABLE orders ADD COLUMN IF NOT EXISTS discount_amount NUMERIC(10, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS applied_offers_json TEXT;

