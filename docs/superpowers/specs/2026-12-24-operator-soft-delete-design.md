# Operator Password-Verified Soft Delete (SPH, Faktur, Pembayaran, Kwitansi) — Design Specification

**Date:** 2026-12-24  
**Status:** Draft for Review  
**Scope:** Transaction Soft-Delete across `Penawaran` (SPH), `Invoice` (Faktur Penjualan), `Payment` (Pembayaran), and `Receipt` (Kwitansi)

---

## 1. Intent & Why

Currently, the system only allows deleting `Penawaran` (SPH) and `Invoice` (Faktur) while in `DRAFT` status without downstream records, and provides no deletion action for `Payment` (Pembayaran) or `Receipt` (Kwitansi) — only `CANCELLED` status, which leaves cancelled or mistaken documents visible across lists.

The client wants **Operators** to be able to delete transactions even after they are issued (`SENT`, `APPROVED`, `ISSUED`, `CONFIRMED`, `VALID`, or `CANCELLED`) so that operational lists, dashboards, and financial reports stay clean and uncluttered, without forcing the Operator to manually navigate across multiple modules to delete dependent documents one by one.

At the same time, project engineering rules (`AGENTS.md` Rules 13, 14, 16, 17, 18) forbid silent hard-deletion of financial history, direct customer deposit mutation, and unauthorized payment operations by `ADMIN`.

This design bridges both needs using **Operator-only, password-verified Soft Delete with Cascade/Detach options and full financial reversal + audit logging**:
- Deleted documents disappear completely from all operational lists, detail views, search results, dashboards, recaps, and billing quotas.
- Rows remain preserved in PostgreSQL with `deleted_at`, `deleted_by`, and mandatory `delete_reason`, plus an entry in `audit_logs`.
- Financial invariants (invoice `paid_amount`, `payment_status`, SPH billable quotas, termin percentages, and ledger-based customer deposit balance) remain 100% consistent.

---

## 2. Goals, Non-Goals, and Anti-Goals

### Goals
1. Allow **Operator** (`ROLE_OPERATOR`) to soft-delete `Penawaran` (SPH), `Invoice` (Faktur), `Payment` (Pembayaran), and `Receipt` (Kwitansi) regardless of document status (`DRAFT`, issued, or `CANCELLED`).
2. Enforce **server-side password verification** of the currently authenticated Operator plus a **mandatory deletion reason** on every non-draft or transaction soft-delete (and consistently across all 4 modules' delete modals).
3. Provide a **Delete Impact Preview** before confirmation so the Operator sees every dependent document affected (Addendums, Invoices, Retention Companion Invoices, Payments, Shared-Payment Invoices, Receipts, Deposit impact) before confirming.
4. Support **guided one-step deletion** along the chain `SPH → Faktur → Pembayaran → Kwitansi` with explicit user choice when financial descendants exist:
   - **SPH:** `DETACH_INVOICES` (delete SPH + its Addendums; unlink existing Invoices so Invoices/Payments remain intact in financial reports) OR `CASCADE_ALL` (delete SPH + Addendums + linked Invoices + their Payments & Receipts with full financial reversal).
   - **Faktur:** `CASCADE_ALL` when Payments/Retention companion exist (or direct soft-delete when none exist); blocks deletion if a DP Invoice is still referenced by an active Settlement Invoice (`previous_dp_invoice_id`) unless that Settlement Invoice is deleted first.
   - **Pembayaran:** Soft-delete Payment + automatically soft-delete its linked Receipt (with full financial reversal of allocations and deposit ledger if `CONFIRMED`; **no double-reversal** if already `CANCELLED`).
   - **Kwitansi:** Soft-delete Receipt only (Payment remains intact; a new Receipt can later be issued for that Payment if needed).
5. Exclude soft-deleted records from **every** active list, detail endpoint, dashboard metric, recap report, customer statement, unbilled SPH report, termin summary, and billable item quota.

### Non-Goals
- No "Recycle Bin / Restore" UI in this phase (soft-deleted records remain in PostgreSQL for audit/DB-level recovery only).
- No soft-delete changes to `Customer` (already uses `is_active = false`), `Kegiatan`, `ItemCatalog`, or `Attachment`.
- No discount / rounding / write-off feature (tracked as a separate future design & plan).
- No document number reuse (deleted document numbers remain permanently consumed).

### Anti-Goals (Failure Conditions)
- **Never** let an `ADMIN` user see delete controls for issued/financial transactions or bypass authorization via direct API calls (`403 Forbidden` enforced server-side).
- **Never** log the Operator out on a wrong confirmation password (wrong password must return HTTP `400 BAD_REQUEST` with `INVALID_CONFIRMATION_PASSWORD`, NOT HTTP `401`).
- **Never** double-reverse a `CANCELLED` payment's deposit/invoice allocations when soft-deleting it.
- **Never** allow soft-deletion of a payment whose surplus deposit has already been spent by another transaction (must fail atomically with `409 CONFLICT` and leave zero partial mutations).
- **Never** directly overwrite `customers.deposit_balance`; all deposit reversals must flow through `DepositService` ledger transactions (`DEPOSIT_IN` / `DEPOSIT_REFUND`).
- **Never** break issuing a new `Receipt` for a `Payment` whose previous `Receipt` was soft-deleted.

---

## 3. Hard Constraints (`AGENTS.md` Alignment)

- **Role boundary:** Only `ROLE_OPERATOR` may call delete-preview and delete endpoints on `Penawaran`, `Invoice`, `Payment`, and `Receipt`. Existing `DELETE /api/penawaran/{id}` and `DELETE /api/faktur/{id}` must also be secured with `@PreAuthorize("hasRole('OPERATOR')")` (or deprecated/redirected cleanly; see Section 5).
- **Schema changes via Flyway:** New migration `V21__soft_delete_transactions.sql`. Never modify applied migrations `V1`–`V20`.
- **Monetary precision:** `BigDecimal` / `NUMERIC(15,2)` only.
- **Concurrency:** Pessimistic locking on `Customer` (`findByIdForUpdate`) and `Invoice` (`findByIdForUpdate`) whenever financial reversal runs during delete.
- **Explicit repository filtering:** Use explicit `deletedAt IS NULL` in repository queries (not Hibernate `@SQLRestriction`), so historical references (`existsByNumber`, `audit_logs`, detached relations) never trigger unexpected `EntityNotFoundException`.
- **Transaction atomicity:** Each delete operation runs inside a single `@Transactional` boundary; any blocker (e.g., spent excess deposit, active DP reference) rolls back the entire transaction cleanly.

---

## 4. Database Design (`V21__soft_delete_transactions.sql`)

Add soft-delete columns to all 4 transaction tables:
- `penawaran`
- `invoices`
- `payments`
- `receipts`

Columns added to each table:
- `deleted_at TIMESTAMPTZ NULL`
- `deleted_by VARCHAR(50) NULL`
- `delete_reason TEXT NULL`

Indexes added:
- Partial indexes for active records on each table:
  - `idx_penawaran_not_deleted` on `penawaran (date DESC, id DESC) WHERE deleted_at IS NULL`
  - `idx_invoices_not_deleted` on `invoices (date DESC, id DESC) WHERE deleted_at IS NULL`
  - `idx_payments_not_deleted` on `payments (date DESC, id DESC) WHERE deleted_at IS NULL`
  - `idx_receipts_not_deleted` on `receipts (date DESC, id DESC) WHERE deleted_at IS NULL`

Critical constraint fix on `receipts`:
- Drop the unconditional `UNIQUE (payment_id)` constraint (`receipts_payment_id_key`) from `V8`.
- Replace with a **partial unique index**:
  ```sql
  CREATE UNIQUE INDEX uq_receipts_payment_id_active
      ON receipts (payment_id)
      WHERE deleted_at IS NULL;
  ```
  *Why:* Allows an Operator to soft-delete a mistaken `Receipt` and subsequently generate a fresh `Receipt` for the same `Payment` without hitting a unique constraint crash.

---

## 5. Domain & Cascade Rules (All 4 Modules)

### 5.1 Common Validation Rules (All 4 Modules)
1. **Authorization:** `@PreAuthorize("hasRole('OPERATOR')")`.
2. **Password verification:** Load authenticated `User` by username; verify `passwordEncoder.matches(request.getPassword(), user.getPasswordHash())`. On mismatch, throw `AppException(ErrorCode.INVALID_CONFIRMATION_PASSWORD, "Kata sandi Operator tidak sesuai")` (HTTP `400`).
3. **Mandatory reason:** `reason` must be non-blank (`@NotBlank`, trimmed length >= 3 and <= 500 characters).
4. **Already deleted check:** If target entity has `deletedAt != null`, throw `404 NOT_FOUND` (entity-specific not found error code).
5. **Audit log:** Write a structured `AuditLog` entry (`SOFT_DELETE_PENAWARAN`, `SOFT_DELETE_INVOICE`, `SOFT_DELETE_PAYMENT`, `SOFT_DELETE_RECEIPT`) recording document number, delete mode, reason, and summary of cascaded/detached related document numbers.

### 5.2 Delete Chain & Edge-Case Matrix

#### A. Delete `Penawaran` (SPH)
- **Scope of linked documents:**
  - Active Addendums (`parent_penawaran_id = sph.id AND deleted_at IS NULL`).
  - Active Invoices linked via `invoices.source_penawaran_id IN (sph.id, addendumIds)` **OR** via `invoice_details.source_penawaran_id IN (sph.id, addendumIds)` (multi-SPH invoicing support from `V18`!).
  - Companion Retention Invoices (`parent_settlement_invoice_id IN (linkedInvoiceIds) AND deleted_at IS NULL`).
  - Active Payments (`deleted_at IS NULL`) that have any `PaymentAllocation` to any of the linked Invoices.
  - Direct Deposit Usages (`deposit_transactions` where `type = 'DEPOSIT_USED' AND reference_type = 'INVOICE' AND reference_id IN (linkedInvoiceIds)`).
  - Active Receipts (`deleted_at IS NULL`) belonging to those Payments.
- **Delete Modes (`DeleteCascadeMode`):**
  - `DETACH_ONLY` (*Hapus SPH saja*):
    - Soft-delete target SPH (and its active Addendums, since Addendums cannot exist meaningfully without their parent SPH; preview clearly lists Addendums).
    - For every linked active Invoice: set `sourcePenawaran = null` (if it pointed to the deleted SPH/Addendum) and on any `InvoiceDetail` pointing to the deleted SPH/Addendum, set `sourcePenawaran = null` and `sourcePenawaranDetail = null` so the Invoice stands cleanly as a standalone Invoice with zero broken references.
    - All Invoices, Payments, Deposits, and Receipts remain intact in financial reports.
  - `CASCADE_ALL` (*Hapus SPH beserta Faktur & Pembayaran terkait*):
    - Pre-check blockers:
      1. **Multi-SPH Consolidated Invoice Blocker *(our call)*:** If any linked Invoice also references another active SPH outside `{sph.id} ∪ addendumIds` (via `invoices.source_penawaran_id` or `invoice_details.source_penawaran_id`) → **Block (`409 CONFLICT`)** naming the consolidated Invoice and external SPH (Operator should use `DETACH_ONLY` or delete that consolidated Invoice directly).
      2. **Active DP Reference Blocker:** If any linked Invoice is referenced as `previous_dp_invoice_id` by an active Settlement Invoice *outside* the cascade set → **Block (`409 CONFLICT`)** with the Settlement Invoice number.
      3. **Net Excess Deposit Blocker *(our call)*:** Compute net deposit impact per customer across all `CONFIRMED` Payments and direct `DEPOSIT_USED` invoice usages in the cascade set: `projectedBalance = currentBalance + sum(payment.depositAmount) + sum(directInvoiceDepositUsed) - sum(payment.excessAmount)`. If `projectedBalance < 0` → **Block (`409 CONFLICT`)** before mutating anything.
    - Execute inside single transaction (locking `Customer` via `findByIdForUpdate` first):
      1. **Two-phase deposit reversal *(our call)*:** First record all `DEPOSIT_IN` refunds (for `CONFIRMED` payments' `depositAmount` AND direct `DEPOSIT_USED` on linked invoices); second record all `DEPOSIT_REFUND` deductions (for `CONFIRMED` payments' `excessAmount`). This allows self-contained cascades where Payment 1 created surplus deposit and Payment 2 spent it.
      2. Roll back `paidAmount` / `paymentStatus` on all Invoices allocated by the `CONFIRMED` Payments (including any **shared-payment** external Invoices, which preview explicitly warns about!), mark Payments `CANCELLED` + `deleted_at`, and soft-delete their active Receipts. (Skip financial reversal for any Payment already `CANCELLED`.)
      3. For each linked active Invoice (retention companions first, then settlement/regular): mark `status = CANCELLED`, `deleted_at`, `deleted_by`, `delete_reason`.
      4. Soft-delete active Addendums, then target SPH: mark `status = CANCELLED`, `deleted_at`, `deleted_by`, `delete_reason`.
- **When SPH has NO active linked Invoices:** Both modes behave identically (soft-delete SPH + Addendums if any).

#### B. Delete `Invoice` (Faktur Penjualan)
- **Scope of linked documents:**
  - Active Companion Retention Invoices (`parent_settlement_invoice_id = invoice.id AND deleted_at IS NULL`).
  - Active Settlement Invoices referencing this Invoice as `previous_dp_invoice_id`.
  - Active Payments allocated to this Invoice (or its companion Retention Invoice).
  - Direct Deposit Usages (`deposit_transactions` where `type = 'DEPOSIT_USED' AND reference_type = 'INVOICE' AND reference_id IN (target + companionIds)`) created via `POST /api/deposits/use` without a `Payment` record *(our call)*.
  - Active Receipts of those Payments.
- **Rules:**
  - **Blocker 1 (Active DP Reference):** If this Invoice is referenced by an active Settlement Invoice (`previous_dp_invoice_id = invoice.id`), **block (`409 CONFLICT`)** with message naming the Settlement Invoice ("Faktur DP ini masih digunakan sebagai potongan pada Faktur Pelunasan {number}. Hapus Faktur Pelunasan tersebut terlebih dahulu.").
  - **Blocker 2 (Net Excess Deposit):** Check `currentBalance + sum(payment.depositAmount) + sum(directInvoiceDepositUsed) - sum(payment.excessAmount) >= 0`; if `< 0`, **block (`409 CONFLICT`)**.
  - **Mode:**
    - If Invoice (and any companion Retention Invoice) has **no active Payments and no direct `DEPOSIT_USED` transactions**: direct soft-delete (`status = CANCELLED`, `deleted_at`, `deleted_by`, `delete_reason`). Companion unpaid Retention Invoice is also soft-deleted in the same transaction. SPH billable quantities and termin percentages automatically become available again because queries filter `deleted_at IS NULL`.
    - If Invoice has **active Payments or direct `DEPOSIT_USED` transactions**: require `cascadeMode = CASCADE_ALL` (confirmed in modal after seeing affected Payments, Receipts, direct deposit refunds, and any shared-payment external Invoices). Runs two-phase deposit reversal (refunding direct `DEPOSIT_USED` via `DepositService.recordDepositIn(..., "INVOICE_DELETE", invoice.id, ...)` and reversing `CONFIRMED` Payments), then soft-deletes companion Retention Invoice (if any) and target Invoice.
    - *(Our call: For Invoice deletion, we do NOT offer a "detach payment into floating deposit" option in v1 because creating unallocated floating deposit surprises users; instead we clearly show the exact Payments, direct deposit refunds, & Receipts that will be reversed/deleted.)*

#### C. Delete `Payment` (Pembayaran)
- **Scope of linked documents:**
  - All `Invoice`s allocated by this Payment (whose `paidAmount` and `paymentStatus` will roll back to `PARTIAL` or `UNPAID` if Payment is currently `CONFIRMED`).
  - Active `Receipt` linked to this Payment (will automatically be soft-deleted together).
  - Deposit impact: if `CONFIRMED` and `depositAmount > 0` (will refund deposit via `DEPOSIT_IN`), or `excessAmount > 0` (will reverse surplus deposit via `DEPOSIT_REFUND`, blocked with `409 CONFLICT` if current deposit balance < `excessAmount`).
- **Rules:**
  - Lock `Customer` (`findByIdForUpdate`).
  - **Only if `payment.status == CONFIRMED`** (critical guard against double-reversal!):
    - Validate excess deposit availability (`currentDeposit >= excess`).
    - Record ledger reversal via `DepositService` (`recordDepositIn` for `depositAmount`, `recordDepositRefund` for `excess`).
    - Lock each allocated `Invoice` (`findByIdForUpdate`), subtract `allocation.amount` from `paidAmount` (floor at `0`), call `updatePaymentStatus()`, and save.
    - Set `payment.status = PaymentStatus.CANCELLED`.
  - If `payment.status == CANCELLED`: skip financial reversal (already reversed when cancelled).
  - Set `deletedAt`, `deletedBy`, `deleteReason` on `Payment`.
  - If an active `Receipt` exists for this Payment: set `status = ReceiptStatus.CANCELLED`, `deletedAt`, `deletedBy`, `deleteReason`.
  - Log `SOFT_DELETE_PAYMENT` to `audit_logs`.

#### D. Delete `Receipt` (Kwitansi)
- **Scope of linked documents:** None downstream (Payment stays untouched).
- **Rules:**
  - Set `receipt.status = ReceiptStatus.CANCELLED`, `deletedAt`, `deletedBy`, `deleteReason`.
  - Log `SOFT_DELETE_RECEIPT` to `audit_logs`.
  - Because `uq_receipts_payment_id_active` is a partial unique index (`WHERE deleted_at IS NULL`), Operator can later generate a new Receipt for the same `Payment` if needed.

---

## 6. API Contract

Use `GET` for impact preview and `POST` for password-verified soft-delete (avoiding `DELETE` with JSON body, which proxies/Nginx/clients can strip).

### 6.1 Shared Request & Response DTOs
- **`DeleteTransactionRequest`:**
  ```json
  {
    "password": "string (required, @NotBlank)",
    "reason": "string (required, @NotBlank, 3..500 chars)",
    "cascadeMode": "DETACH_ONLY | CASCADE_ALL (optional, defaults per entity)"
  }
  ```
- **`DeleteImpactPreviewDTO`:**
  ```json
  {
    "entityType": "PENAWARAN | INVOICE | PAYMENT | RECEIPT",
    "entityId": 123,
    "entityNumber": "SPH/2026/001",
    "entityStatus": "APPROVED",
    "entityAmount": 10000000.00,
    "canDelete": true,
    "blockers": ["string"],
    "warnings": ["string"],
    "supportsModeSelection": true,
    "defaultMode": "DETACH_ONLY",
    "affectedAddendums": [{ "id": 1, "number": "...", "status": "...", "amount": 0 }],
    "affectedInvoices": [{ "id": 2, "number": "...", "status": "...", "paymentStatus": "PAID", "amount": 0, "paidAmount": 0 }],
    "affectedPayments": [{ "id": 3, "number": "...", "status": "CONFIRMED", "amount": 0 }],
    "affectedReceipts": [{ "id": 4, "number": "...", "status": "VALID", "amount": 0 }],
    "sharedPaymentExternalInvoices": [{ "id": 5, "number": "...", "status": "ISSUED", "paymentStatus": "PAID", "amount": 0, "paidAmount": 0 }],
    "directDepositRefundAmount": 0.00
  }
  ```
- **`DeleteResultDTO`:**
  ```json
  {
    "deletedEntityType": "PENAWARAN",
    "deletedEntityId": 123,
    "deletedEntityNumber": "SPH/2026/001",
    "cascadeMode": "CASCADE_ALL",
    "cascadedCount": {
      "addendums": 1,
      "invoices": 2,
      "payments": 1,
      "receipts": 1
    },
    "detachedInvoicesCount": 0
  }
  ```

### 6.2 Endpoints (All `@PreAuthorize("hasRole('OPERATOR')")`)
- **SPH (`/api/penawaran`):**
  - `GET /api/penawaran/{id}/delete-preview` → `ApiResponse<DeleteImpactPreviewDTO>`
  - `POST /api/penawaran/{id}/delete` → `ApiResponse<DeleteResultDTO>`
  - *(Legacy `DELETE /api/penawaran/{id}`: keep secured with `@PreAuthorize("hasRole('OPERATOR')")` and restricted to `DRAFT` only for backward compatibility with existing tests, or route through soft-delete for drafts without breaking existing controller tests.)*
- **Faktur (`/api/faktur`):**
  - `GET /api/faktur/{id}/delete-preview` → `ApiResponse<DeleteImpactPreviewDTO>`
  - `POST /api/faktur/{id}/delete` → `ApiResponse<DeleteResultDTO>`
  - *(Legacy `DELETE /api/faktur/{id}`: keep secured with `@PreAuthorize("hasRole('OPERATOR')")` for backward compatibility.)*
- **Pembayaran (`/api/pembayaran`):**
  - `GET /api/pembayaran/{id}/delete-preview` → `ApiResponse<DeleteImpactPreviewDTO>`
  - `POST /api/pembayaran/{id}/delete` → `ApiResponse<DeleteResultDTO>`
- **Kwitansi (`/api/kwitansi`):**
  - `GET /api/kwitansi/{id}/delete-preview` → `ApiResponse<DeleteImpactPreviewDTO>`
  - `POST /api/kwitansi/{id}/delete` → `ApiResponse<DeleteResultDTO>`

### 6.3 New Error Code
- `ErrorCode.INVALID_CONFIRMATION_PASSWORD("INVALID_CONFIRMATION_PASSWORD", "Kata sandi Operator tidak sesuai", HttpStatus.BAD_REQUEST)` — HTTP `400` so frontend Axios `401` interceptor does NOT log out the Operator.

---

## 7. Query & Reporting Audit (Zero Leakage of Soft-Deleted Data)

Every active read path across the backend must filter `deletedAt IS NULL`:
1. **`PenawaranRepository`:** `findByIdAndDeletedAtIsNull`, `findByIdWithAllDetails`, `findPenawaranByKegiatanId`, `findByCustomerIdOrderByDateDesc`, `findByParentPenawaranIdOrderByAddendumNumberIndexAsc`, `findByParentPenawaranIdAndStatusOrderByAddendumNumberIndexAsc`, `countByParentPenawaranId`, `countByCustomerId`, all `countActive*`, `sumTotalAmountActive*`, `countByStatus*`, `sumTotalAmountByStatus*`, `findWithFilters`.
2. **`InvoiceRepository`:** `findByIdAndDeletedAtIsNull`, `findByIdForUpdate`, `findByCustomerIdOrderByDateDesc`, `findBySourcePenawaranId`, `findByParentSettlementInvoiceId`, `countByCustomerId`, all `countActive*`, `sumTotalAmountActive*`, `sumOutstandingActive*`, `countUnpaidActive*`, `findRecentUnpaidInvoices*`, `findWithFilters`, `countActiveByPenawaranId`, `sumTotalAmountActiveByPenawaranId`, `findAllOutstanding*`, `sumBilledTerminPercentageBySourcePenawaranId`, `findActiveTerminInvoicesByPenawaranId`, `findAvailableDpInvoices`, `findActiveRetentionInvoices`, `findAllRetentionRelatedInvoices`.
3. **`InvoiceDetailRepository`:** `sumBilledQuantityBySourcePenawaranDetailId` (`AND d.invoice.deletedAt IS NULL`), `findInvoicesByKegiatanId` (`AND d.invoice.deletedAt IS NULL`).
4. **`PaymentRepository`:** `findByIdAndDeletedAtIsNull`, `findByCustomerIdOrderByDateDesc`, `countByCustomerId`, `sumAmountConfirmed*`, `findRecentConfirmedPayments*`, `findWithFilters`.
5. **`PaymentAllocationRepository`:** `findByInvoiceId` (only non-deleted payments), `sumAllocatedAmountByInvoiceId` (`AND a.payment.deletedAt IS NULL`), `sumAllocatedConfirmed*` (`AND a.payment.deletedAt IS NULL`).
6. **`ReceiptRepository`:** `findByIdAndDeletedAtIsNull`, `findByPaymentId` (`AND deletedAt IS NULL`), `existsByPaymentId` (`AND deletedAt IS NULL`), `findWithFilters` (`AND r.deletedAt IS NULL AND p.deletedAt IS NULL`).
7. **`RekapService` & `DashboardService`:** Verify every aggregation and customer statement query goes through filtered repository methods so deleted records never appear in Dashboard cards, monthly trends, customer statements, unbilled SPH, or piutang recaps.
8. **Immutable Deposit Ledger (`deposit_transactions`) *(our call)*:** Original and reversal `deposit_transactions` rows remain immutable and visible in Deposit History and `CustomerStatement` as a net-zero ledger audit trail (per `AGENTS.md` Rule 10.4). `DepositService.mapToDTO` continues using unfiltered `findById` when resolving `referenceNumber` so historical ledger entries never break.
9. **Strict Operator-Only Delete Policy *(our call)*:** All delete endpoints (including legacy `DELETE /api/penawaran/{id}` and `DELETE /api/faktur/{id}`) and UI delete buttons across all 4 modules are strictly restricted to `ROLE_OPERATOR` (revoking `ADMIN` draft-delete access so deletion permissions are uniform and unambiguous).

---

## 8. Frontend UX Design (Operate Mode — Precision & Safety)

Following Impeccable **Operate** mode principles (scanability, restraint, clear danger hierarchy, mobile + desktop usability, zero ambiguous actions):

1. **Reusable Component: `TransactionDeleteModal`** (`frontend/src/components/common/TransactionDeleteModal.tsx`)
   - **Step 1 (Instant Preview Fetch):** Opens immediately with a clean loading skeleton while fetching `GET /{resource}/{id}/delete-preview`.
   - **Document Identity Header:** Shows document type, number, status badge, and nominal value in crisp tabular numerals (`tabular-nums`).
   - **Blocker State (`canDelete === false`):** Red alert callout listing exact blockers (e.g., spent excess deposit or active Settlement Invoice using this DP). Password & submit button are disabled; only "Tutup" is active.
   - **Impact Summary Panel:** Compact, scannable list of related documents that will be affected (Addendums, Invoices with payment status badges, Payments, Receipts) + prominent amber warning callout if `sharedPaymentExternalInvoices` is non-empty ("Pembayaran lintas faktur: status lunas pada faktur lain akan ikut berubah").
   - **Mode Selector (SPH with linked Invoices only):** Two clear radio cards:
     - **Hapus SPH saja (Disarankan jika uang sudah masuk)** — Faktur & Pembayaran tetap utuh di laporan keuangan, hanya tautan ke SPH dilepas.
     - **Hapus SPH beserta Faktur & Pembayaran terkait** — Seluruh rangkaian dokumen & mutasi pembayarannya ikut dihapus dari laporan keuangan.
   - **Mandatory Reason Field:** Textarea (`Alasan penghapusan *`, min 3 chars, clear helper text e.g., "Contoh: Salah input nominal / proyek dibatalkan klien").
   - **Operator Password Field:** Password input with show/hide toggle (`Kata Sandi Operator *`), `autoComplete="current-password"`. Inline error message directly under the password field if server returns `INVALID_CONFIRMATION_PASSWORD` (keeping modal open, preserving reason, never logging user out).
   - **Double-submit Protection:** Submit button (`Hapus Permanen dari Daftar`) shows spinner & disables while request is in flight.
   - **Accessibility & Responsive:** Escape to close (when not submitting), focus trap / autofocus on reason field, scrollable body on small mobile screens (`max-h-[90vh] flex flex-col`) so footer actions stay reachable.

2. **Integration Points (Operator-only: `user?.role === 'OPERATOR'`):**
   - `PenawaranListPage` & `PenawaranDetailPage`: Show Delete button for **all** statuses (not just `DRAFT`). On detail page, redirect to `/penawaran` after successful delete.
   - `InvoiceListPage` & `InvoiceDetailPage`: Show Delete button for **all** statuses (not just `DRAFT`). On detail page, redirect to `/faktur` after successful delete.
   - `PaymentListPage` & `PaymentDetailPage`: Add Delete button for **all** statuses (`CONFIRMED` and `CANCELLED`). On detail page, redirect to `/pembayaran` after successful delete.
   - `ReceiptListPage` & `ReceiptDetailPage`: Add Delete button for **all** statuses (`VALID` and `CANCELLED`). On detail page, redirect to `/kwitansi` after successful delete.
   - **Cache Invalidation:** On successful delete, invalidate TanStack Query caches for affected domains (`penawaran`, `invoices`, `payments`, `receipts`, `deposits`, `dashboard`, `rekap`) so Dashboard & Rekap update immediately.

---

## 9. Decisions Left to the Builder

- Exact Tailwind utility classes matching the existing `andara-erp` modal/button palette and dark-mode classes.
- Exact service helper decomposition (e.g., a dedicated `OperatorPasswordVerifier` component or `TransactionDeleteService` coordinating cross-module cascade to avoid circular dependencies between `PenawaranService`, `InvoiceService`, `PaymentService`, and `ReceiptService`).
- Exact toast notification wording (consistent with existing Indonesian copy in the app).
