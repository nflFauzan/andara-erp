-- ==============================================================================
-- V21: Soft-Delete Columns for Financial Transactions & Partial Receipt Index
-- Proyek: Sistem Manajemen Operasional & Transaksi CV. ANDARA
-- ==============================================================================

-- 1. Penawaran
ALTER TABLE penawaran
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_by VARCHAR(50),
    ADD COLUMN IF NOT EXISTS delete_reason TEXT;

CREATE INDEX IF NOT EXISTS idx_penawaran_not_deleted
    ON penawaran (date DESC, id DESC)
    WHERE deleted_at IS NULL;

-- 2. Invoices
ALTER TABLE invoices
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_by VARCHAR(50),
    ADD COLUMN IF NOT EXISTS delete_reason TEXT;

CREATE INDEX IF NOT EXISTS idx_invoices_not_deleted
    ON invoices (date DESC, id DESC)
    WHERE deleted_at IS NULL;

-- 3. Payments
ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_by VARCHAR(50),
    ADD COLUMN IF NOT EXISTS delete_reason TEXT;

CREATE INDEX IF NOT EXISTS idx_payments_not_deleted
    ON payments (date DESC, id DESC)
    WHERE deleted_at IS NULL;

-- 4. Receipts
ALTER TABLE receipts
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_by VARCHAR(50),
    ADD COLUMN IF NOT EXISTS delete_reason TEXT;

CREATE INDEX IF NOT EXISTS idx_receipts_not_deleted
    ON receipts (date DESC, id DESC)
    WHERE deleted_at IS NULL;

-- Replace unconditional unique constraint on receipts(payment_id) with a partial unique index
-- so a new receipt can be issued for a payment after a previous receipt is soft-deleted.
ALTER TABLE receipts DROP CONSTRAINT IF EXISTS receipts_payment_id_key;

CREATE UNIQUE INDEX IF NOT EXISTS uq_receipts_payment_id_active
    ON receipts (payment_id)
    WHERE deleted_at IS NULL;
