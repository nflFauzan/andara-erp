#!/bin/bash
# ==============================================================================
# Sistem Manajemen Operasional & Transaksi CV. ANDARA
# Production Data Cleanup Script — Opsi A (Clean Slate / Go-Live Total)
#
# Ruang lingkup terkonfirmasi klien:
#   - HAPUS (TRUNCATE RESTART IDENTITY):
#       receipts, payment_allocations, deposit_transactions, payments,
#       invoice_details, invoices, penawaran_details, sph_kegiatan, penawaran,
#       kegiatan_items, kegiatan, customers, attachments, item_catalog
#   - RESET COUNTER:
#       numbering_configurations (current_counter = 0, current_period = '')
#       -> format/prefix/suffix/digit tetap dipertahankan
#   - PERTAHANKAN:
#       flyway_schema_history, users (beserta password saat ini), audit_logs
#       (+ tambah 1 baris berita acara PRODUCTION_DATA_CLEANUP)
#   - STORAGE:
#       hapus file fisik lampiran yang terdaftar di attachments
#       (Cloudflare R2 bucket andara-files atau local /app/uploads)
#
# Usage:
#   bash /opt/andara-erp/infrastructure/scripts/cleanup-production.sh --dry-run
#   bash /opt/andara-erp/infrastructure/scripts/cleanup-production.sh --execute
#   bash /opt/andara-erp/infrastructure/scripts/cleanup-production.sh --execute --yes
# ==============================================================================

set -euo pipefail

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
BLUE='\033[0;34m'
NC='\033[0m'

log()     { echo -e "${GREEN}[OK] $1${NC}"; }
warn()    { echo -e "${YELLOW}[!]  $1${NC}"; }
error()   { echo -e "${RED}[ERR] $1${NC}" >&2; exit 1; }
section() { echo -e "\n${BLUE}=== $1 ===${NC}"; }

APP_DIR="/opt/andara-erp"
COMPOSE_FILE="${APP_DIR}/docker-compose.prod.yml"
ENV_FILE="${APP_DIR}/.env"
BACKUP_DIR="/var/backups/andara"
STAMP=$(date +"%Y%m%d_%H%M%S")

MODE="dry-run"
AUTO_YES="false"

for arg in "$@"; do
    case "$arg" in
        --dry-run) MODE="dry-run" ;;
        --execute) MODE="execute" ;;
        --yes)     AUTO_YES="true" ;;
        -h|--help)
            echo "Usage: $0 [--dry-run | --execute [--yes]]"
            exit 0
            ;;
        *)
            error "Argumen tidak dikenal: $arg (gunakan --dry-run atau --execute)"
            ;;
    esac
done

# Load environment variables if available
if [ -f "${ENV_FILE}" ]; then
    set -a
    # shellcheck disable=SC1090
    source "${ENV_FILE}"
    set +a
fi

POSTGRES_CONTAINER="${POSTGRES_CONTAINER:-andara-postgres-prod}"
BACKEND_CONTAINER="${BACKEND_CONTAINER:-andara-backend-prod}"
POSTGRES_USER="${POSTGRES_USER:-andara_user}"
POSTGRES_DB="${POSTGRES_DB:-andara_erp}"
STORAGE_TYPE="${STORAGE_TYPE:-r2}"
R2_ENDPOINT="${R2_ENDPOINT:-}"
R2_ACCESS_KEY="${R2_ACCESS_KEY:-}"
R2_SECRET_KEY="${R2_SECRET_KEY:-}"
R2_BUCKET_NAME="${R2_BUCKET_NAME:-andara-files}"
R2_REGION="${R2_REGION:-auto}"
BACKUP_R2_BUCKET="${BACKUP_R2_BUCKET:-andara-backups}"

BACKEND_STOPPED="false"
PRE_CLEANUP_BACKUP=""

cleanup_on_exit() {
    local exit_code=$?
    if [ "${BACKEND_STOPPED}" = "true" ]; then
        warn "Memastikan container ${BACKEND_CONTAINER} menyala kembali..."
        docker compose -f "${COMPOSE_FILE}" --env-file "${ENV_FILE}" start backend >/dev/null 2>&1 || true
        BACKEND_STOPPED="false"
    fi
    if [ "${exit_code}" -ne 0 ]; then
        echo -e "${RED}[ERR] Script berhenti dengan exit code ${exit_code}.${NC}" >&2
        if [ -n "${PRE_CLEANUP_BACKUP}" ] && [ -f "${PRE_CLEANUP_BACKUP}" ]; then
            echo -e "${YELLOW}[!]  Backup aman tersedia di: ${PRE_CLEANUP_BACKUP}${NC}" >&2
            echo -e "${YELLOW}[!]  Rollback: bash ${APP_DIR}/infrastructure/scripts/restore.sh ${PRE_CLEANUP_BACKUP}${NC}" >&2
        fi
    fi
}
trap cleanup_on_exit EXIT

psql_exec() {
    docker exec -i "${POSTGRES_CONTAINER}" psql -v ON_ERROR_STOP=1 -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" "$@"
}

print_inventory() {
    psql_exec <<'SQL'
SELECT tbl, row_count FROM (
    SELECT 1 AS ord, 'flyway_schema_history (KEEP)' AS tbl, COUNT(*) AS row_count FROM flyway_schema_history
    UNION ALL SELECT 2,  'users (KEEP)',                    COUNT(*) FROM users
    UNION ALL SELECT 3,  'numbering_configurations (RESET)',COUNT(*) FROM numbering_configurations
    UNION ALL SELECT 4,  'audit_logs (KEEP)',               COUNT(*) FROM audit_logs
    UNION ALL SELECT 5,  'item_catalog (TRUNCATE)',         COUNT(*) FROM item_catalog
    UNION ALL SELECT 6,  'customers (TRUNCATE)',            COUNT(*) FROM customers
    UNION ALL SELECT 7,  'kegiatan (TRUNCATE)',             COUNT(*) FROM kegiatan
    UNION ALL SELECT 8,  'kegiatan_items (TRUNCATE)',       COUNT(*) FROM kegiatan_items
    UNION ALL SELECT 9,  'penawaran (TRUNCATE)',            COUNT(*) FROM penawaran
    UNION ALL SELECT 10, 'sph_kegiatan (TRUNCATE)',         COUNT(*) FROM sph_kegiatan
    UNION ALL SELECT 11, 'penawaran_details (TRUNCATE)',    COUNT(*) FROM penawaran_details
    UNION ALL SELECT 12, 'invoices (TRUNCATE)',             COUNT(*) FROM invoices
    UNION ALL SELECT 13, 'invoice_details (TRUNCATE)',      COUNT(*) FROM invoice_details
    UNION ALL SELECT 14, 'payments (TRUNCATE)',             COUNT(*) FROM payments
    UNION ALL SELECT 15, 'payment_allocations (TRUNCATE)',  COUNT(*) FROM payment_allocations
    UNION ALL SELECT 16, 'deposit_transactions (TRUNCATE)', COUNT(*) FROM deposit_transactions
    UNION ALL SELECT 17, 'receipts (TRUNCATE)',             COUNT(*) FROM receipts
    UNION ALL SELECT 18, 'attachments (TRUNCATE)',          COUNT(*) FROM attachments
) t ORDER BY ord;

SELECT document_type, prefix, suffix, counter_digits, reset_period, current_counter, current_period, format_pattern
FROM numbering_configurations
ORDER BY id;
SQL
}

# ==============================================================================
section "Pre-Flight Check"
# ==============================================================================
if [ ! -f "${COMPOSE_FILE}" ]; then
    error "File '${COMPOSE_FILE}' tidak ditemukan!"
fi
if [ ! -f "${ENV_FILE}" ]; then
    error "File '${ENV_FILE}' tidak ditemukan!"
fi
if ! docker ps --format '{{.Names}}' | grep -q "^${POSTGRES_CONTAINER}$"; then
    error "Container PostgreSQL '${POSTGRES_CONTAINER}' tidak berjalan!"
fi
log "Container PostgreSQL aktif: ${POSTGRES_CONTAINER} (DB: ${POSTGRES_DB})"
log "Storage mode terdeteksi   : ${STORAGE_TYPE}"

if [ "${MODE}" = "dry-run" ]; then
    section "DRY-RUN: Inventarisasi Data Production Saat Ini (Read-Only)"
    print_inventory
    echo ""
    warn "Mode --dry-run selesai. Tidak ada data yang diubah."
    echo "Untuk eksekusi produksi, jalankan:"
    echo "  bash $0 --execute"
    exit 0
fi

# ==============================================================================
section "Konfirmasi Eksekusi Production Cleanup (Opsi A)"
# ==============================================================================
echo "Tindakan yang akan dijalankan pada database '${POSTGRES_DB}':"
echo "  1. Stop sementara container '${BACKEND_CONTAINER}' (freeze traffic tulis)"
echo "  2. Backup penuh database + verifikasi gzip & SHA-256 (+ upload R2 pre-cleanup/)"
echo "  3. TRUNCATE RESTART IDENTITY: 14 tabel transaksi, operasional, customer, lampiran, item_catalog"
echo "  4. Reset numbering_configurations (current_counter = 0, current_period = '')"
echo "  5. Pertahankan users, audit_logs (+ 1 log berita acara), flyway_schema_history"
echo "  6. Bersihkan file fisik lampiran (${STORAGE_TYPE}) yang terdaftar di tabel attachments"
echo "  7. Start '${BACKEND_CONTAINER}' + verifikasi health & integritas pasca-cleanup"
echo ""

if [ "${AUTO_YES}" != "true" ]; then
    read -r -p "Ketik 'CLEANUP-PRODUCTION' untuk melanjutkan: " CONFIRM
    if [ "${CONFIRM}" != "CLEANUP-PRODUCTION" ]; then
        warn "Dibatalkan oleh operator."
        exit 0
    fi
fi

mkdir -p "${BACKUP_DIR}"
INVENTORY_BEFORE="${BACKUP_DIR}/pre_cleanup_${STAMP}_inventory_before.log"
ATTACHMENTS_LIST="${BACKUP_DIR}/pre_cleanup_${STAMP}_attachments.txt"

# ==============================================================================
section "Fase 0 — Freeze Traffic Tulis (Stop Backend)"
# ==============================================================================
if docker ps --format '{{.Names}}' | grep -q "^${BACKEND_CONTAINER}$"; then
    docker compose -f "${COMPOSE_FILE}" --env-file "${ENV_FILE}" stop backend
    BACKEND_STOPPED="true"
    log "Container '${BACKEND_CONTAINER}' dihentikan sementara."
else
    warn "Container '${BACKEND_CONTAINER}' sudah dalam keadaan berhenti."
fi

# ==============================================================================
section "Fase 1 — Inventarisasi Pra-Cleanup & Export Daftar Lampiran"
# ==============================================================================
print_inventory | tee "${INVENTORY_BEFORE}"

psql_exec -At -c "SELECT object_key FROM attachments WHERE object_key IS NOT NULL AND object_key <> '' ORDER BY id;" > "${ATTACHMENTS_LIST}"
ATT_COUNT=$(wc -l < "${ATTACHMENTS_LIST}" | tr -d ' ')
log "Inventarisasi tersimpan di: ${INVENTORY_BEFORE}"
log "Daftar file lampiran (${ATT_COUNT} objek) tersimpan di: ${ATTACHMENTS_LIST}"

# ==============================================================================
section "Fase 2 — Backup Penuh & Verifikasi Integritas (Mandatory Safety Net)"
# ==============================================================================
if [ -x "${APP_DIR}/infrastructure/scripts/backup.sh" ] || [ -f "${APP_DIR}/infrastructure/scripts/backup.sh" ]; then
    bash "${APP_DIR}/infrastructure/scripts/backup.sh"
fi

PRE_CLEANUP_BACKUP="${BACKUP_DIR}/pre_cleanup_${STAMP}.sql.gz"
docker exec "${POSTGRES_CONTAINER}" pg_dump -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" --no-owner --clean --if-exists | gzip -9 > "${PRE_CLEANUP_BACKUP}"
(
    cd "${BACKUP_DIR}"
    sha256sum "$(basename "${PRE_CLEANUP_BACKUP}")" > "$(basename "${PRE_CLEANUP_BACKUP}").sha256"
    sha256sum -c "$(basename "${PRE_CLEANUP_BACKUP}").sha256"
)
gzip -t "${PRE_CLEANUP_BACKUP}"
BACKUP_SIZE=$(du -h "${PRE_CLEANUP_BACKUP}" | cut -f1)
log "Arsip pre-cleanup terverifikasi: ${PRE_CLEANUP_BACKUP} (${BACKUP_SIZE})"

if [ -n "${R2_ENDPOINT}" ] && [ -n "${R2_ACCESS_KEY}" ] && [ -n "${R2_SECRET_KEY}" ] && command -v aws >/dev/null 2>&1; then
    AWS_ACCESS_KEY_ID="${R2_ACCESS_KEY}" \
    AWS_SECRET_ACCESS_KEY="${R2_SECRET_KEY}" \
    AWS_DEFAULT_REGION="${R2_REGION}" \
    aws s3 cp "${PRE_CLEANUP_BACKUP}" "s3://${BACKUP_R2_BUCKET}/pre-cleanup/$(basename "${PRE_CLEANUP_BACKUP}")" --endpoint-url="${R2_ENDPOINT}"

    AWS_ACCESS_KEY_ID="${R2_ACCESS_KEY}" \
    AWS_SECRET_ACCESS_KEY="${R2_SECRET_KEY}" \
    AWS_DEFAULT_REGION="${R2_REGION}" \
    aws s3 cp "${PRE_CLEANUP_BACKUP}.sha256" "s3://${BACKUP_R2_BUCKET}/pre-cleanup/$(basename "${PRE_CLEANUP_BACKUP}").sha256" --endpoint-url="${R2_ENDPOINT}"
    log "Arsip pre-cleanup berhasil diunggah ke R2: s3://${BACKUP_R2_BUCKET}/pre-cleanup/"
else
    warn "Upload R2 pre-cleanup dilewati (aws CLI atau kredensial R2 tidak tersedia); arsip lokal tetap aman di ${PRE_CLEANUP_BACKUP}."
fi

# ==============================================================================
section "Fase 4A — Eksekusi Cleanup Database (Transaksi Atomik)"
# ==============================================================================
psql_exec <<SQL
BEGIN;

-- 1. Kosongkan 14 tabel target secara eksplisit (tanpa CASCADE agar tabel lain dijamin aman)
TRUNCATE TABLE
    receipts,
    payment_allocations,
    deposit_transactions,
    payments,
    invoice_details,
    invoices,
    penawaran_details,
    sph_kegiatan,
    penawaran,
    kegiatan_items,
    kegiatan,
    customers,
    attachments,
    item_catalog
RESTART IDENTITY;

-- 2. Reset counter penomoran ke 0 (format, prefix, suffix, digit tetap dipertahankan)
UPDATE numbering_configurations
SET current_counter = 0,
    current_period  = '',
    updated_at      = CURRENT_TIMESTAMP;

-- 3. Catat berita acara cleanup pada audit_logs (histori audit lama tetap dipertahankan)
INSERT INTO audit_logs (action, entity_type, entity_id, username, details, created_at)
VALUES (
    'PRODUCTION_DATA_CLEANUP',
    'SYSTEM',
    'OPTION_A_CLEAN_SLATE',
    'operator',
    jsonb_build_object(
        'mode', 'OPTION_A_CLEAN_SLATE',
        'item_catalog', 'TRUNCATED',
        'numbering_counter', 'RESET_TO_0',
        'users', 'PRESERVED',
        'audit_logs', 'PRESERVED',
        'attachments_exported_count', ${ATT_COUNT},
        'backup_archive', '$(basename "${PRE_CLEANUP_BACKUP}")',
        'executed_at', '${STAMP}'
    ),
    CURRENT_TIMESTAMP
);

COMMIT;
SQL
log "Transaksi cleanup database berhasil di-COMMIT secara atomik."

# ==============================================================================
section "Fase 4B — Pembersihan File Fisik Lampiran (${STORAGE_TYPE})"
# ==============================================================================
if [ "${ATT_COUNT}" -eq 0 ]; then
    log "Tidak ada lampiran terdaftar di database; pembersihan storage dilewati."
elif [ "${STORAGE_TYPE}" = "r2" ]; then
    if [ -n "${R2_ENDPOINT}" ] && [ -n "${R2_ACCESS_KEY}" ] && [ -n "${R2_SECRET_KEY}" ] && command -v aws >/dev/null 2>&1; then
        DELETED_COUNT=0
        while IFS= read -r key; do
            [ -z "${key}" ] && continue
            AWS_ACCESS_KEY_ID="${R2_ACCESS_KEY}" \
            AWS_SECRET_ACCESS_KEY="${R2_SECRET_KEY}" \
            AWS_DEFAULT_REGION="${R2_REGION}" \
            aws s3 rm "s3://${R2_BUCKET_NAME}/${key}" --endpoint-url="${R2_ENDPOINT}"
            DELETED_COUNT=$((DELETED_COUNT + 1))
        done < "${ATTACHMENTS_LIST}"
        log "Berhasil menghapus ${DELETED_COUNT} file lampiran dari Cloudflare R2 bucket '${R2_BUCKET_NAME}'."
    else
        warn "STORAGE_TYPE=r2 tetapi aws CLI / kredensial R2 belum tersedia. Daftar key tersimpan di ${ATTACHMENTS_LIST} untuk dibersihkan manual."
    fi
elif [ "${STORAGE_TYPE}" = "local" ]; then
    # Bersihkan via container sementara atau setelah backend menyala (dilakukan setelah backend start di bawah)
    log "STORAGE_TYPE=local terdeteksi; penghapusan ${ATT_COUNT} file di /app/uploads akan dijalankan segera setelah container backend aktif."
else
    warn "STORAGE_TYPE tidak dikenal: '${STORAGE_TYPE}'. Daftar key tersimpan di ${ATTACHMENTS_LIST}."
fi

# ==============================================================================
section "Fase 5 — Restart Backend & Verifikasi Pasca-Cleanup"
# ==============================================================================
docker compose -f "${COMPOSE_FILE}" --env-file "${ENV_FILE}" start backend
BACKEND_STOPPED="false"
log "Container '${BACKEND_CONTAINER}' dinyalakan kembali."

# Jika STORAGE_TYPE=local dan ada file yang perlu dihapus, hapus file eksak dari /app/uploads
if [ "${STORAGE_TYPE}" = "local" ] && [ "${ATT_COUNT}" -gt 0 ]; then
    DELETED_LOCAL=0
    while IFS= read -r key; do
        [ -z "${key}" ] && continue
        case "${key}" in
            *..* | /*) warn "Lewati object_key tidak valid: ${key}"; continue ;;
        esac
        docker exec "${BACKEND_CONTAINER}" rm -f "/app/uploads/${key}"
        DELETED_LOCAL=$((DELETED_LOCAL + 1))
    done < "${ATTACHMENTS_LIST}"
    log "Berhasil menghapus ${DELETED_LOCAL} file lampiran lokal dari /app/uploads."
fi

echo "Menunggu backend siap (/actuator/health)..."
HEALTH_OK="false"
for i in $(seq 1 20); do
    if docker exec "${BACKEND_CONTAINER}" curl -sf http://localhost:8080/actuator/health >/dev/null 2>&1 \
       || curl -sf --max-time 5 https://cvandaraerp.web.id/actuator/health >/dev/null 2>&1; then
        HEALTH_OK="true"
        log "Health check backend: UP (attempt ${i}/20)"
        break
    fi
    sleep 3
done

if [ "${HEALTH_OK}" != "true" ]; then
    error "Health check backend belum UP setelah 60 detik! Cek: docker compose -f ${COMPOSE_FILE} logs --tail=100 backend"
fi

section "Verifikasi Jumlah Baris & Invarian Pasca-Cleanup"
print_inventory

# Validasi otomatis: semua 14 tabel target harus = 0, users > 0, numbering_configurations counter = 0
NON_ZERO_TARGETS=$(psql_exec -At -c "
SELECT SUM(cnt) FROM (
    SELECT COUNT(*) AS cnt FROM item_catalog
    UNION ALL SELECT COUNT(*) FROM customers
    UNION ALL SELECT COUNT(*) FROM kegiatan
    UNION ALL SELECT COUNT(*) FROM kegiatan_items
    UNION ALL SELECT COUNT(*) FROM penawaran
    UNION ALL SELECT COUNT(*) FROM sph_kegiatan
    UNION ALL SELECT COUNT(*) FROM penawaran_details
    UNION ALL SELECT COUNT(*) FROM invoices
    UNION ALL SELECT COUNT(*) FROM invoice_details
    UNION ALL SELECT COUNT(*) FROM payments
    UNION ALL SELECT COUNT(*) FROM payment_allocations
    UNION ALL SELECT COUNT(*) FROM deposit_transactions
    UNION ALL SELECT COUNT(*) FROM receipts
    UNION ALL SELECT COUNT(*) FROM attachments
) s;
")

USERS_COUNT=$(psql_exec -At -c "SELECT COUNT(*) FROM users;")
NON_ZERO_COUNTERS=$(psql_exec -At -c "SELECT COUNT(*) FROM numbering_configurations WHERE current_counter <> 0;")
AUDIT_EVENT=$(psql_exec -At -c "SELECT COUNT(*) FROM audit_logs WHERE action = 'PRODUCTION_DATA_CLEANUP' AND details->>'executed_at' = '${STAMP}';")

if [ "${NON_ZERO_TARGETS}" != "0" ]; then
    error "Verifikasi GAGAL: masih ada ${NON_ZERO_TARGETS} baris tersisa pada tabel target!"
fi
if [ "${USERS_COUNT}" -lt 1 ]; then
    error "Verifikasi GAGAL: tabel users kosong!"
fi
if [ "${NON_ZERO_COUNTERS}" != "0" ]; then
    error "Verifikasi GAGAL: masih ada ${NON_ZERO_COUNTERS} konfigurasi penomoran dengan counter != 0!"
fi
if [ "${AUDIT_EVENT}" != "1" ]; then
    error "Verifikasi GAGAL: log berita acara PRODUCTION_DATA_CLEANUP tidak tercatat!"
fi

echo ""
log "================================================================"
log "CLEANUP PRODUCTION SELESAI & SELURUH VERIFIKASI LULUS (100%)"
log "================================================================"
echo "  - 14 tabel target       : 0 baris (sequence ID reset ke 1)"
echo "  - numbering_configurations: semua counter = 0 (mulai dari 0001)"
echo "  - users dipertahankan   : ${USERS_COUNT} akun"
echo "  - audit_logs            : dipertahankan + 1 berita acara cleanup"
echo "  - Backup rollback aman  : ${PRE_CLEANUP_BACKUP}"
echo "  - Inventarisasi awal    : ${INVENTORY_BEFORE}"
echo "  - Daftar file lampiran  : ${ATTACHMENTS_LIST}"
echo ""
