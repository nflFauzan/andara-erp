-- V24: Replace legacy amount > 0 check on payment_allocations with non-negative amount and positive settled total (amount + discount_amount > 0)
ALTER TABLE payment_allocations
    DROP CONSTRAINT IF EXISTS payment_allocations_amount_check;

ALTER TABLE payment_allocations
    DROP CONSTRAINT IF EXISTS chk_payment_alloc_amount_nonneg;

ALTER TABLE payment_allocations
    ADD CONSTRAINT chk_payment_alloc_amount_nonneg CHECK (amount >= 0);

ALTER TABLE payment_allocations
    DROP CONSTRAINT IF EXISTS chk_payment_alloc_settled_positive;

ALTER TABLE payment_allocations
    ADD CONSTRAINT chk_payment_alloc_settled_positive CHECK ((amount + discount_amount) > 0);
