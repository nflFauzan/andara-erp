-- ==============================================================================
-- V22: Soft-Delete Columns for Kegiatan
-- Proyek: Sistem Manajemen Operasional & Transaksi CV. ANDARA
-- ==============================================================================

ALTER TABLE kegiatan
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_by VARCHAR(50),
    ADD COLUMN IF NOT EXISTS delete_reason TEXT;

CREATE INDEX IF NOT EXISTS idx_kegiatan_not_deleted
    ON kegiatan (created_at DESC, id DESC)
    WHERE deleted_at IS NULL;
