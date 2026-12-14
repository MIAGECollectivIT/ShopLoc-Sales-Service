-- Story SLE-52 (SLE-351): Per-store Click & Collect pickup validation code

ALTER TABLE order_store_pickups
    ADD COLUMN IF NOT EXISTS pickup_code VARCHAR(16);
