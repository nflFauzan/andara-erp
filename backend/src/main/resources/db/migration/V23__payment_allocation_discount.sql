-- V23: Add settlement write-off / discount_amount ("diikhlaskan") per payment allocation
ALTER TABLE payment_allocations
    ADD COLUMN IF NOT EXISTS discount_amount NUMERIC(15, 2) NOT NULL DEFAULT 0;

ALTER TABLE payment_allocations
    DROP CONSTRAINT IF EXISTS chk_payment_alloc_discount_nonneg;

ALTER TABLE payment_allocations
    ADD CONSTRAINT chk_payment_alloc_discount_nonneg CHECK (discount_amount >= 0);
