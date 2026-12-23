# Operator Password-Verified Soft Delete Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enable Operators to soft-delete `Penawaran` (SPH), `Invoice` (Faktur), `Payment` (Pembayaran), and `Receipt` (Kwitansi) across all statuses via password verification, mandatory reason, impact preview, and safe cascade/detach financial reversal — and simplify `PaymentFormPage` UI to a calm, scannable Operate-mode layout without changing any payment logic.

**Architecture:** Add soft-delete metadata columns via Flyway `V21` (with a partial unique index on `receipts.payment_id`), filter active queries explicitly via `deletedAt IS NULL`, centralize cross-entity preview and transactional cascade/detach deletion inside a new `TransactionDeleteService` (avoiding circular dependencies across existing services), expose `GET /delete-preview` and `POST /delete` endpoints restricted to `ROLE_OPERATOR`, and build a reusable `TransactionDeleteModal` wired into all 8 list/detail pages.

**Tech Stack:** Java 17+, Spring Boot 3, Spring Data JPA, Spring Security, PostgreSQL, Flyway, JUnit 5 + MockMvc, React 18, TypeScript, TanStack Query, Tailwind CSS, Lucide Icons.

**Spec:** [2026-12-24-operator-soft-delete-design.md](file:///c:/project/andara-erp/docs/superpowers/specs/2026-12-24-operator-soft-delete-design.md)

## Global Constraints

- Only `ROLE_OPERATOR` may preview or execute deletion on SPH, Faktur, Pembayaran, and Kwitansi (`ADMIN` receives HTTP `403 Forbidden`).
- Wrong confirmation password MUST return HTTP `400 BAD_REQUEST` with code `INVALID_CONFIRMATION_PASSWORD` (never HTTP `401`, which triggers frontend session logout).
- Deletion reason is mandatory (`@NotBlank`, trimmed length 3–500 chars) on every soft-delete.
- Monetary values use `BigDecimal` / `NUMERIC(15,2)` exclusively; customer deposit balances are mutated strictly via `DepositService` ledger rows (never direct column overwrites).
- Schema changes use Flyway migration `V21__soft_delete_transactions.sql`; never edit `V1`–`V20`.
- Active read queries use explicit `deletedAt IS NULL` (not Hibernate `@SQLRestriction`); `DepositService.mapToDTO` keeps unfiltered `findById` so immutable ledger rows never fail to resolve `referenceNumber`.
- Deleted document numbers are never reused.

## Review Focus

1. **Double-reversal on already-`CANCELLED` Payment soft-delete:** Soft-deleting a `Payment` that was previously cancelled must NOT refund `depositAmount` or subtract `paidAmount` a second time. *(Pinned in Task 4)*
2. **Direct `DEPOSIT_USED` on Invoice (`POST /api/deposits/use`) without a `Payment` record:** Deleting an Invoice paid directly from deposit must refund that amount back via `DEPOSIT_IN` ledger entry, not silently destroy customer deposit balance. *(Pinned in Task 5)*
3. **Self-contained multi-payment net deposit cascade:** When SPH `CASCADE_ALL` includes Payment 1 (creating Rp10jt surplus deposit) and Payment 2 (spending that Rp10jt deposit) so current balance is Rp0, two-phase net-deposit reversal must succeed instead of false-blocking. *(Pinned in Task 6)*
4. **Re-issuing a `Receipt` after soft-deleting the previous `Receipt`:** Deleting a Receipt must leave its Payment active and allow creating a new Receipt for the same `payment_id` without a PostgreSQL unique constraint violation. *(Pinned in Task 4)*
5. **Wrong confirmation password must NOT log out Operator:** Submitting an invalid password in `TransactionDeleteModal` must return HTTP `400` (`INVALID_CONFIRMATION_PASSWORD`), display an inline error under the password input, keep the modal open with the typed reason preserved, and keep the session alive. *(Pinned in Task 7 & Task 8)*

---

## File Structure

### Backend — Create
- `backend/src/main/resources/db/migration/V21__soft_delete_transactions.sql` — Soft-delete columns, partial active indexes, and partial unique index on `receipts(payment_id)`.
- `backend/src/main/java/com/andara/erp/dto/delete/DeleteCascadeMode.java` — Enum `DETACH_ONLY`, `CASCADE_ALL`.
- `backend/src/main/java/com/andara/erp/dto/delete/DeleteTransactionRequest.java` — Validated request DTO (`password`, `reason`, `cascadeMode`).
- `backend/src/main/java/com/andara/erp/dto/delete/DeleteImpactItemDTO.java` — Compact related-document summary item (`id`, `number`, `status`, `paymentStatus`, `amount`, `paidAmount`).
- `backend/src/main/java/com/andara/erp/dto/delete/DeleteImpactPreviewDTO.java` — Full delete preview payload (blockers, warnings, affected docs, `directDepositRefundAmount`, `sharedPaymentExternalInvoices`).
- `backend/src/main/java/com/andara/erp/dto/delete/DeleteResultDTO.java` — Structured deletion summary response.
- `backend/src/main/java/com/andara/erp/service/OperatorPasswordVerifier.java` — Verifies current authenticated Operator's password via `UserRepository` + `PasswordEncoder`.
- `backend/src/main/java/com/andara/erp/service/TransactionDeleteService.java` — Centralized preview + transactional soft-delete orchestrator for SPH, Invoice, Payment, and Receipt.
- `backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java` — Service integration tests covering all cascade, detach, deposit, and edge-case invariants.
- `backend/src/test/java/com/andara/erp/controller/TransactionDeleteControllerTest.java` — MockMvc authorization (`OPERATOR` vs `ADMIN`), password validation (`400`), and API contract tests.

### Backend — Modify
- `backend/src/main/java/com/andara/erp/common/exception/ErrorCode.java` — Add `INVALID_CONFIRMATION_PASSWORD` (HTTP `400`).
- `backend/src/main/java/com/andara/erp/entity/{Penawaran,Invoice,Payment,Receipt}.java` — Add `deletedAt`, `deletedBy`, `deleteReason` fields + `isDeleted()` helper.
- `backend/src/main/java/com/andara/erp/repository/{PenawaranRepository,InvoiceRepository,InvoiceDetailRepository,PaymentRepository,PaymentAllocationRepository,ReceiptRepository,DepositTransactionRepository}.java` — Add `deletedAt IS NULL` filters and cascade lookup queries.
- `backend/src/main/java/com/andara/erp/service/{PenawaranService,InvoiceService,PaymentService,ReceiptService,RekapService}.java` — Guard single-item reads/mutations against soft-deleted rows; use active-filtered repository methods.
- `backend/src/main/java/com/andara/erp/controller/{PenawaranController,InvoiceController,PaymentController,ReceiptController}.java` — Add `GET /{id}/delete-preview`, `POST /{id}/delete`, and enforce `@PreAuthorize("hasRole('OPERATOR')")` on legacy `DELETE`.

### Frontend — Create
- `frontend/src/types/delete.ts` — TypeScript interfaces matching backend delete DTOs.
- `frontend/src/components/common/TransactionDeleteModal.tsx` — Reusable Operate-mode confirmation modal with preview, blockers, warnings, mode selector, mandatory reason, and password input.

### Frontend — Modify
- `frontend/src/api/{penawaranApi,invoiceApi,paymentApi,receiptApi}.ts` — Add `getDeletePreview(id)` and `softDelete(id, payload)`.
- `frontend/src/pages/{PenawaranListPage,PenawaranDetailPage,InvoiceListPage,InvoiceDetailPage,PaymentListPage,PaymentDetailPage,ReceiptListPage,ReceiptDetailPage}.tsx` — Wire Operator-only Delete buttons for all statuses to `TransactionDeleteModal` + cache invalidation & detail redirect.
- `frontend/src/pages/PaymentFormPage.tsx` — Simplify layout, visual hierarchy, and Indonesian copy to calm Operate-mode design (zero state/calculation/validation logic changes).

---

### Task 1: Flyway Migration, Entity Soft-Delete Fields, and ErrorCode

**Files:**
- Create: `backend/src/main/resources/db/migration/V21__soft_delete_transactions.sql`
- Modify: `backend/src/main/java/com/andara/erp/common/exception/ErrorCode.java`
- Modify: `backend/src/main/java/com/andara/erp/entity/Penawaran.java`
- Modify: `backend/src/main/java/com/andara/erp/entity/Invoice.java`
- Modify: `backend/src/main/java/com/andara/erp/entity/Payment.java`
- Modify: `backend/src/main/java/com/andara/erp/entity/Receipt.java`

**Interfaces:**
- Produces:
  - Columns `deleted_at TIMESTAMPTZ`, `deleted_by VARCHAR(50)`, `delete_reason TEXT` on `penawaran`, `invoices`, `payments`, `receipts`.
  - Partial unique index `uq_receipts_payment_id_active` on `receipts(payment_id) WHERE deleted_at IS NULL` (replacing `receipts_payment_id_key`).
  - Methods `getDeletedAt()/setDeletedAt(OffsetDateTime)`, `getDeletedBy()/setDeletedBy(String)`, `getDeleteReason()/setDeleteReason(String)`, `isDeleted()` on `Penawaran`, `Invoice`, `Payment`, `Receipt`.
  - `ErrorCode.INVALID_CONFIRMATION_PASSWORD` (HTTP `400`).

- [ ] **Step 1: Create Flyway migration `V21__soft_delete_transactions.sql`**

Add `deleted_at TIMESTAMPTZ`, `deleted_by VARCHAR(50)`, `delete_reason TEXT` (`ADD COLUMN IF NOT EXISTS`) to `penawaran`, `invoices`, `payments`, `receipts`. Create partial indexes `idx_{table}_not_deleted` (`WHERE deleted_at IS NULL`). Drop `receipts_payment_id_key` (`ALTER TABLE receipts DROP CONSTRAINT IF EXISTS receipts_payment_id_key`) and create `CREATE UNIQUE INDEX IF NOT EXISTS uq_receipts_payment_id_active ON receipts (payment_id) WHERE deleted_at IS NULL`.

- [ ] **Step 2: Add `INVALID_CONFIRMATION_PASSWORD` to `ErrorCode.java`**

```java
INVALID_CONFIRMATION_PASSWORD("INVALID_CONFIRMATION_PASSWORD", "Kata sandi Operator tidak sesuai", HttpStatus.BAD_REQUEST),
```

- [ ] **Step 3: Add soft-delete fields and `isDeleted()` to `Penawaran`, `Invoice`, `Payment`, `Receipt`**

Add `@Column(name = "deleted_at") private OffsetDateTime deletedAt;`, `@Column(name = "deleted_by", length = 50) private String deletedBy;`, `@Column(name = "delete_reason", columnDefinition = "TEXT") private String deleteReason;`, getters/setters, and `public boolean isDeleted() { return deletedAt != null; }`. Also remove `unique = true` from `@JoinColumn(name = "payment_id", nullable = false)` on `Receipt.java` (now enforced by the partial unique index).

- [ ] **Step 4: Run Maven compile and Flyway migration smoke test**

Run: `cd backend; mvn test -Dtest=HealthControllerTest`
Expected: PASS (Flyway applies `V21__soft_delete_transactions.sql` cleanly on PostgreSQL and Spring context boots).

- [ ] **Step 5: Commit**

```powershell
git add backend/src/main/resources/db/migration/V21__soft_delete_transactions.sql backend/src/main/java/com/andara/erp/common/exception/ErrorCode.java backend/src/main/java/com/andara/erp/entity/Penawaran.java backend/src/main/java/com/andara/erp/entity/Invoice.java backend/src/main/java/com/andara/erp/entity/Payment.java backend/src/main/java/com/andara/erp/entity/Receipt.java
git commit -m "feat(db): add soft-delete columns and partial receipt unique index (V21)"
```

---

### Task 2: Active-Record Repository Filtering & Service Read/Mutation Guards

**Files:**
- Modify: `backend/src/main/java/com/andara/erp/repository/PenawaranRepository.java`
- Modify: `backend/src/main/java/com/andara/erp/repository/InvoiceRepository.java`
- Modify: `backend/src/main/java/com/andara/erp/repository/InvoiceDetailRepository.java`
- Modify: `backend/src/main/java/com/andara/erp/repository/PaymentRepository.java`
- Modify: `backend/src/main/java/com/andara/erp/repository/PaymentAllocationRepository.java`
- Modify: `backend/src/main/java/com/andara/erp/repository/ReceiptRepository.java`
- Modify: `backend/src/main/java/com/andara/erp/repository/DepositTransactionRepository.java`
- Modify: `backend/src/main/java/com/andara/erp/service/{PenawaranService,InvoiceService,PaymentService,ReceiptService,RekapService}.java`
- Test: `backend/src/test/java/com/andara/erp/service/RekapServiceTest.java`

**Interfaces:**
- Consumes: `deletedAt` field on all 4 entities from Task 1.
- Produces:
  - `PenawaranRepository.findByIdAndDeletedAtIsNull(Long id)`
  - `PenawaranRepository.findByParentPenawaranIdAndDeletedAtIsNullOrderByAddendumNumberIndexAsc(Long parentId)`
  - `InvoiceRepository.findByIdAndDeletedAtIsNull(Long id)`
  - `InvoiceRepository.findActiveByAnyPenawaranIdIn(Collection<Long> penawaranIds)` (checks both `inv.sourcePenawaran.id` and `InvoiceDetail.sourcePenawaran.id`)
  - `InvoiceRepository.findActiveByPreviousDpInvoiceId(Long dpInvoiceId)`
  - `InvoiceRepository.findActiveByParentSettlementInvoiceId(Long settlementInvoiceId)`
  - `PaymentRepository.findByIdAndDeletedAtIsNull(Long id)`
  - `PaymentRepository.findActivePaymentsByInvoiceIdIn(Collection<Long> invoiceIds)`
  - `ReceiptRepository.findByIdAndDeletedAtIsNull(Long id)`
  - `ReceiptRepository.findByPaymentIdAndDeletedAtIsNull(Long paymentId)`
  - `ReceiptRepository.existsByPaymentIdAndDeletedAtIsNull(Long paymentId)`
  - `DepositTransactionRepository.sumDirectDepositUsedByInvoiceIdIn(Collection<Long> invoiceIds)` (sums `DEPOSIT_USED` where `referenceType = 'INVOICE' AND referenceId IN :invoiceIds`)

- [ ] **Step 1: Add failing test in `RekapServiceTest.java` verifying soft-deleted SPH/Invoice/Payment are excluded from Dashboard/Rekap totals**

Write `testSoftDeletedTransactionsExcludedFromRekap()` that marks an SPH, Invoice, and Payment with `deletedAt = OffsetDateTime.now()`, saves them, and asserts `RekapService` invoice/payment/penawaran/customer totals exclude them.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend; mvn test -Dtest=RekapServiceTest#testSoftDeletedTransactionsExcludedFromRekap`
Expected: FAIL (totals still include soft-deleted rows).

- [ ] **Step 3: Add `deletedAt IS NULL` filters to all active queries in the 6 transaction repositories + add cascade lookup queries & `DepositTransactionRepository.sumDirectDepositUsedByInvoiceIdIn`**

Keep `existsByNumber` / `findByNumber` unfiltered so deleted numbers remain reserved. Filter all `findWithFilters`, `countActive*`, `sum*`, `findRecent*`, `findAllOutstanding*`, `sumBilledQuantity*`, `sumBilledTerminPercentage*`, `findActiveTermin*`, `findAvailableDp*`, `findActiveRetention*`, `findInvoicesByKegiatanId`, `findPenawaranByKegiatanId`, `findByCustomerId*`, `countByCustomerId` (use `countByCustomerIdAndDeletedAtIsNull`), and `findByPaymentId` (`findByPaymentIdAndDeletedAtIsNull`).

- [ ] **Step 4: Update `PenawaranService`, `InvoiceService`, `PaymentService`, `ReceiptService`, `RekapService` to use `findByIdAndDeletedAtIsNull` and active-filtered counts**

Ensure `getById`, `update`, `updateStatus`, `duplicate`, `createAddendum`, `createPayment` (invoice lookup), `cancelPayment`, `generateReceipt` (checks `existsByPaymentIdAndDeletedAtIsNull`), and `cancelReceipt` reject soft-deleted records with `404 NOT_FOUND`. Leave `DepositService.mapToDTO` on unfiltered `findById` so immutable deposit ledger rows continue resolving `referenceNumber`.

- [ ] **Step 5: Run existing backend test suite to verify zero regressions**

Run: `cd backend; mvn test -Dtest=RekapServiceTest,DashboardControllerTest,PenawaranControllerTest,InvoiceControllerTest,PaymentControllerTest,ReceiptControllerTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```powershell
git add backend/src/main/java/com/andara/erp/repository/ backend/src/main/java/com/andara/erp/service/ backend/src/test/java/com/andara/erp/service/RekapServiceTest.java
git commit -m "feat(repo): filter soft-deleted transactions from active queries and reporting"
```

---

### Task 3: Delete DTOs and `OperatorPasswordVerifier`

**Files:**
- Create: `backend/src/main/java/com/andara/erp/dto/delete/DeleteCascadeMode.java`
- Create: `backend/src/main/java/com/andara/erp/dto/delete/DeleteTransactionRequest.java`
- Create: `backend/src/main/java/com/andara/erp/dto/delete/DeleteImpactItemDTO.java`
- Create: `backend/src/main/java/com/andara/erp/dto/delete/DeleteImpactPreviewDTO.java`
- Create: `backend/src/main/java/com/andara/erp/dto/delete/DeleteResultDTO.java`
- Create: `backend/src/main/java/com/andara/erp/service/OperatorPasswordVerifier.java`
- Test: `backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java`

**Interfaces:**
- Consumes: `UserRepository`, `PasswordEncoder`, `ErrorCode.INVALID_CONFIRMATION_PASSWORD`.
- Produces:
  - `OperatorPasswordVerifier.verifyCurrentOperatorPassword(String username, String rawPassword)` -> throws `AppException(ErrorCode.INVALID_CONFIRMATION_PASSWORD)` on mismatch, `AppException(ErrorCode.FORBIDDEN)` if user is not active `ROLE_OPERATOR`.
  - All 5 DTOs in `com.andara.erp.dto.delete`.

- [ ] **Step 1: Write failing unit/integration test for `OperatorPasswordVerifier` in `TransactionDeleteServiceTest.java`**

Assert valid operator password passes; invalid password throws `AppException` with `ErrorCode.INVALID_CONFIRMATION_PASSWORD` (HTTP `400`); non-operator (`admin`) throws `ErrorCode.FORBIDDEN` (HTTP `403`).

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend; mvn test -Dtest=TransactionDeleteServiceTest#testOperatorPasswordVerifier`
Expected: FAIL (class does not exist).

- [ ] **Step 3: Create the 5 DTOs and `OperatorPasswordVerifier`**

`DeleteTransactionRequest` validates `@NotBlank String password`, `@NotBlank @Size(min = 3, max = 500) String reason`, `DeleteCascadeMode cascadeMode`. `OperatorPasswordVerifier` loads user via `userRepository.findByUsername(username)`, verifies `user.isActive() && user.getRole() == Role.OPERATOR`, and verifies `passwordEncoder.matches(rawPassword, user.getPasswordHash())`.

- [ ] **Step 4: Run test to verify it passes**

Run: `cd backend; mvn test -Dtest=TransactionDeleteServiceTest#testOperatorPasswordVerifier`
Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add backend/src/main/java/com/andara/erp/dto/delete/ backend/src/main/java/com/andara/erp/service/OperatorPasswordVerifier.java backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java
git commit -m "feat(delete): add transaction delete DTOs and OperatorPasswordVerifier"
```

---

### Task 4: `TransactionDeleteService` — Receipt & Payment Soft-Delete (with Reversal & Anti-Double-Reversal)

**Files:**
- Create: `backend/src/main/java/com/andara/erp/service/TransactionDeleteService.java`
- Test: `backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java`

**Interfaces:**
- Consumes: `OperatorPasswordVerifier`, `DepositService`, `AuditLogService`, repositories from Task 2, DTOs from Task 3.
- Produces:
  - `previewDeleteReceipt(Long receiptId) -> DeleteImpactPreviewDTO`
  - `softDeleteReceipt(Long receiptId, DeleteTransactionRequest req, String username) -> DeleteResultDTO`
  - `previewDeletePayment(Long paymentId) -> DeleteImpactPreviewDTO`
  - `softDeletePayment(Long paymentId, DeleteTransactionRequest req, String username) -> DeleteResultDTO`
  - Package-private reusable reversal helpers for Task 5 & Task 6.

- [ ] **Step 1: Write failing tests in `TransactionDeleteServiceTest.java` (including Review Focus #1 & #4)**

1. `testSoftDeleteReceiptAllowsReissuingNewReceiptForSamePayment()` — soft-deletes a `VALID` receipt, asserts `getReceiptById` fails with `404`, and calls `receiptService.generateReceipt(...)` for the same `paymentId` -> succeeds (verifies partial unique index `uq_receipts_payment_id_active`).
2. `testSoftDeleteConfirmedPaymentReversesInvoiceDepositAndCascadesReceipt()` — deletes a `CONFIRMED` payment with deposit usage + allocation + receipt; asserts invoice reverts to `UNPAID`, deposit balance restored via ledger, receipt soft-deleted, audit log written.
3. `testSoftDeleteAlreadyCancelledPaymentDoesNotDoubleReverse()` *(Review Focus #1)* — cancels a `CONFIRMED` payment first, then soft-deletes it; asserts deposit balance and invoice `paidAmount` are unchanged (no double refund).
4. `testSoftDeletePaymentBlockedWhenExcessDepositAlreadySpent()` — payment created surplus deposit that was spent on another payment; asserts `previewDeletePayment` returns `canDelete = false` with blocker, and `softDeletePayment` throws `409 CONFLICT` with zero DB mutation.

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd backend; mvn test -Dtest=TransactionDeleteServiceTest`
Expected: FAIL.

- [ ] **Step 3: Implement Receipt and Payment preview + soft-delete in `TransactionDeleteService.java`**

Enforce `OperatorPasswordVerifier.verifyCurrentOperatorPassword(username, req.getPassword())`, lock `Customer` (`findByIdForUpdate`) and allocated `Invoice`s (`findByIdForUpdate`), guard reversal behind `payment.getStatus() == PaymentStatus.CONFIRMED`, soft-delete active `Receipt` alongside `Payment`, and log `SOFT_DELETE_RECEIPT` / `SOFT_DELETE_PAYMENT`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd backend; mvn test -Dtest=TransactionDeleteServiceTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add backend/src/main/java/com/andara/erp/service/TransactionDeleteService.java backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java
git commit -m "feat(delete): implement Receipt and Payment soft-delete with reversal guards"
```

---

### Task 5: `TransactionDeleteService` — Invoice Soft-Delete (Direct Deposit Refund, Retention Companion, DP Blocker)

**Files:**
- Modify: `backend/src/main/java/com/andara/erp/service/TransactionDeleteService.java`
- Test: `backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java`

**Interfaces:**
- Consumes: Payment reversal helpers from Task 4, `InvoiceRepository`, `DepositTransactionRepository`, `InvoiceDetailRepository`.
- Produces:
  - `previewDeleteInvoice(Long invoiceId) -> DeleteImpactPreviewDTO`
  - `softDeleteInvoice(Long invoiceId, DeleteTransactionRequest req, String username) -> DeleteResultDTO`

- [ ] **Step 1: Write failing tests in `TransactionDeleteServiceTest.java` (including Review Focus #2)**

1. `testSoftDeleteIssuedInvoiceWithoutPaymentsReleasesSphBillableQuota()` — creates ISSUED invoice from SPH, soft-deletes it, asserts SPH billable quantity / termin percentage is restored to 100% and invoice disappears from lists.
2. `testSoftDeleteInvoiceWithDirectDepositUsageRefundsCustomerDeposit()` *(Review Focus #2)* — applies deposit directly via `depositService.useDeposit(invoiceId, ...)`, asserts `previewDeleteInvoice` reports `directDepositRefundAmount > 0`, soft-deletes with `CASCADE_ALL`, asserts customer deposit balance is restored via `DEPOSIT_IN` (`referenceType = "INVOICE_DELETE"`).
3. `testSoftDeleteDpInvoiceBlockedWhenReferencedByActiveSettlementInvoice()` — asserts `previewDeleteInvoice` returns `canDelete = false` naming the settlement invoice, and `softDeleteInvoice` throws `409 CONFLICT`.
4. `testSoftDeleteInvoiceWithSharedPaymentWarnsExternalInvoiceAndRevertsBoth()` — payment allocated across INV-1 and INV-2; `previewDeleteInvoice(INV-1)` lists INV-2 in `sharedPaymentExternalInvoices`; `softDeleteInvoice(INV-1, CASCADE_ALL)` deletes INV-1 + Payment and rolls back INV-2's `paidAmount`.
5. `testSoftDeleteSettlementInvoiceCascadesRetentionCompanionInvoice()` — deletes settlement invoice with companion retention invoice; both are soft-deleted atomically.

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd backend; mvn test -Dtest=TransactionDeleteServiceTest`
Expected: FAIL.

- [ ] **Step 3: Implement `previewDeleteInvoice` and `softDeleteInvoice` in `TransactionDeleteService.java`**

Use two-phase net deposit check (`currentBalance + sum(payment.depositAmount) + directDepositUsed - sum(payment.excessAmount) >= 0`) and two-phase ledger reversal (`DEPOSIT_IN` refunds first, `DEPOSIT_REFUND` deductions second) before soft-deleting payments, receipts, retention companions, and target invoice. Log `SOFT_DELETE_INVOICE`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd backend; mvn test -Dtest=TransactionDeleteServiceTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add backend/src/main/java/com/andara/erp/service/TransactionDeleteService.java backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java
git commit -m "feat(delete): implement Invoice soft-delete with deposit refund and cascade"
```

---

### Task 6: `TransactionDeleteService` — Penawaran (SPH) Soft-Delete (`DETACH_ONLY` vs `CASCADE_ALL`, Multi-SPH Blocker, Net Deposit)

**Files:**
- Modify: `backend/src/main/java/com/andara/erp/service/TransactionDeleteService.java`
- Test: `backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java`

**Interfaces:**
- Consumes: Invoice & Payment cascade helpers from Tasks 4–5.
- Produces:
  - `previewDeletePenawaran(Long penawaranId) -> DeleteImpactPreviewDTO`
  - `softDeletePenawaran(Long penawaranId, DeleteTransactionRequest req, String username) -> DeleteResultDTO`

- [ ] **Step 1: Write failing tests in `TransactionDeleteServiceTest.java` (including Review Focus #3)**

1. `testSoftDeleteSphDetachOnlyUnlinksPaidInvoiceAndPreservesFinancials()` — SPH with Addendum + PAID Invoice; `softDeletePenawaran(DETACH_ONLY)` soft-deletes SPH + Addendum, sets `invoice.sourcePenawaran = null` and `detail.sourcePenawaran/sourcePenawaranDetail = null`, and keeps Invoice & Payment untouched in Rekap.
2. `testSoftDeleteSphCascadeAllDeletesFullChainAndReversesFinancials()` — SPH + Addendum + Invoice + Payment + Receipt; `CASCADE_ALL` soft-deletes entire chain atomically and zeros out dashboard/rekap totals.
3. `testSoftDeleteSphCascadeAllWithSelfContainedExcessAndUsedDepositSucceeds()` *(Review Focus #3)* — Payment 1 creates Rp10jt surplus deposit, Payment 2 (on Invoice 2 of same SPH) spends Rp10jt deposit (net balance Rp0); `CASCADE_ALL` succeeds via two-phase deposit reversal and leaves customer deposit at Rp0.
4. `testSoftDeleteSphCascadeAllBlockedOnMultiSphConsolidatedInvoice()` — Invoice bills both SPH-A and SPH-B; `CASCADE_ALL` on SPH-A throws `409 CONFLICT` naming SPH-B, while `DETACH_ONLY` succeeds cleanly by unlinking only SPH-A's details.

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd backend; mvn test -Dtest=TransactionDeleteServiceTest`
Expected: FAIL.

- [ ] **Step 3: Implement `previewDeletePenawaran` and `softDeletePenawaran` in `TransactionDeleteService.java`**

Collect target SPH + active Addendums, find all active Invoices via `invoiceRepository.findActiveByAnyPenawaranIdIn(...)` + their retention companions, detect multi-SPH consolidated invoices (block `CASCADE_ALL` only, allow `DETACH_ONLY`), run two-phase net-deposit check/reversal on `CASCADE_ALL`, and log `SOFT_DELETE_PENAWARAN`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd backend; mvn test -Dtest=TransactionDeleteServiceTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add backend/src/main/java/com/andara/erp/service/TransactionDeleteService.java backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java
git commit -m "feat(delete): implement Penawaran soft-delete with DETACH_ONLY and CASCADE_ALL"
```

---

### Task 7: Controller Endpoints & Role/Password Security Tests

**Files:**
- Modify: `backend/src/main/java/com/andara/erp/controller/PenawaranController.java`
- Modify: `backend/src/main/java/com/andara/erp/controller/InvoiceController.java`
- Modify: `backend/src/main/java/com/andara/erp/controller/PaymentController.java`
- Modify: `backend/src/main/java/com/andara/erp/controller/ReceiptController.java`
- Create: `backend/src/test/java/com/andara/erp/controller/TransactionDeleteControllerTest.java`

**Interfaces:**
- Consumes: `TransactionDeleteService` methods from Tasks 4–6.
- Produces:
  - `GET /api/{penawaran|faktur|pembayaran|kwitansi}/{id}/delete-preview` (`@PreAuthorize("hasRole('OPERATOR')")`)
  - `POST /api/{penawaran|faktur|pembayaran|kwitansi}/{id}/delete` (`@PreAuthorize("hasRole('OPERATOR')")`)
  - `@PreAuthorize("hasRole('OPERATOR')")` on legacy `DELETE /api/penawaran/{id}` and `DELETE /api/faktur/{id}`.

- [ ] **Step 1: Write failing MockMvc security & contract tests in `TransactionDeleteControllerTest.java` (including Review Focus #5)**

Test all 4 resources for:
1. `ADMIN` calling `GET .../delete-preview` and `POST .../delete` and legacy `DELETE` -> `403 Forbidden`.
2. `OPERATOR` calling `POST .../delete` with wrong password -> `400 Bad Request` with `$.code == "INVALID_CONFIRMATION_PASSWORD"` (NOT `401`).
3. `OPERATOR` calling `POST .../delete` with blank reason -> `400 Bad Request` (`VALIDATION_ERROR`).
4. `OPERATOR` calling `GET .../delete-preview` and `POST .../delete` with valid password & reason -> `200 OK` with `DeleteResultDTO`, followed by `GET /api/{resource}/{id}` -> `404 Not Found`.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend; mvn test -Dtest=TransactionDeleteControllerTest`
Expected: FAIL (`404`/`405` on new endpoints).

- [ ] **Step 3: Wire endpoints and `@PreAuthorize("hasRole('OPERATOR')")` in all 4 controllers**

Inject `TransactionDeleteService`, pass `authentication.getName()`, and wrap results in `ApiResponse.success(...)`.

- [ ] **Step 4: Run full backend test suite**

Run: `cd backend; mvn test`
Expected: ALL backend tests PASS.

- [ ] **Step 5: Commit**

```powershell
git add backend/src/main/java/com/andara/erp/controller/ backend/src/test/java/com/andara/erp/controller/TransactionDeleteControllerTest.java
git commit -m "feat(api): expose Operator-only delete-preview and soft-delete endpoints"
```

---

### Task 8: Frontend Types, API Clients, and Reusable `TransactionDeleteModal`

**Files:**
- Create: `frontend/src/types/delete.ts`
- Modify: `frontend/src/api/penawaranApi.ts`
- Modify: `frontend/src/api/invoiceApi.ts`
- Modify: `frontend/src/api/paymentApi.ts`
- Modify: `frontend/src/api/receiptApi.ts`
- Create: `frontend/src/components/common/TransactionDeleteModal.tsx`

**Interfaces:**
- Consumes: Endpoints from Task 7.
- Produces:
  - Types `DeleteCascadeMode`, `DeleteTransactionRequest`, `DeleteImpactItem`, `DeleteImpactPreview`, `DeleteResult`, `DeletableEntityType`.
  - `getDeletePreview(id: number)` and `softDelete(id: number, payload: DeleteTransactionRequest)` on `penawaranApi`, `invoiceApi`, `paymentApi`, `receiptApi`.
  - `<TransactionDeleteModal isOpen entityType entityId entityNumber onClose onDeleted />`.

- [ ] **Step 1: Create `frontend/src/types/delete.ts` and add preview/softDelete methods to the 4 API clients**

Match backend JSON field names exactly (no `any`).

- [ ] **Step 2: Build `TransactionDeleteModal.tsx` following Impeccable Operate-mode craft**

Key UX requirements:
- Fetches preview automatically when `isOpen && entityId != null`; shows clean loading skeleton while fetching.
- Header displays document type badge, number, status, and amount (`tabular-nums`).
- **Blocker callout** when `!preview.canDelete`: disables reason/password/submit and shows exact blocker reasons.
- **Impact list**: compact scrollable list of affected Addendums, Invoices (with payment status badges), Payments, Receipts, plus `directDepositRefundAmount` badge if `> 0`, and prominent amber warning callout if `sharedPaymentExternalInvoices.length > 0`.
- **SPH Mode Selector** (`preview.supportsModeSelection`): two radio cards (`DETACH_ONLY` default when invoices exist vs `CASCADE_ALL`, clearly explaining financial impact in plain Indonesian).
- **Mandatory reason textarea** (min 3 chars, live char/error feedback) + **Operator password input** with show/hide toggle (`autoComplete="current-password"`).
- **Inline error handling** *(Review Focus #5)*: catches API error `INVALID_CONFIRMATION_PASSWORD`, displays inline message directly under password field, clears/focuses password, keeps reason intact, never closes modal.
- **Responsive & accessible**: `max-h-[90vh] flex flex-col` with sticky header/footer, Escape closes when idle, submit button disabled while pending (duplicate submission protection).

- [ ] **Step 3: Run TypeScript typecheck & Vite production build**

Run: `cd frontend; npm run build`
Expected: PASS with zero TypeScript or bundle errors.

- [ ] **Step 4: Commit**

```powershell
git add frontend/src/types/delete.ts frontend/src/api/ frontend/src/components/common/TransactionDeleteModal.tsx
git commit -m "feat(ui): add TransactionDeleteModal and delete-preview/soft-delete API clients"
```

---

### Task 9: Wire Operator Delete Actions into All 8 List & Detail Pages + End-to-End Verification

**Files:**
- Modify: `frontend/src/pages/PenawaranListPage.tsx`
- Modify: `frontend/src/pages/PenawaranDetailPage.tsx`
- Modify: `frontend/src/pages/InvoiceListPage.tsx`
- Modify: `frontend/src/pages/InvoiceDetailPage.tsx`
- Modify: `frontend/src/pages/PaymentListPage.tsx`
- Modify: `frontend/src/pages/PaymentDetailPage.tsx`
- Modify: `frontend/src/pages/ReceiptListPage.tsx`
- Modify: `frontend/src/pages/ReceiptDetailPage.tsx`

**Interfaces:**
- Consumes: `TransactionDeleteModal` from Task 8, `useAuth()` (`user?.role === 'OPERATOR'`).
- Produces: Operator-only delete triggers across all 8 pages for every document status, with TanStack Query invalidation for `['penawaran']`, `['invoices']`, `['payments']`, `['receipts']`, `['deposits']`, `['dashboard']`, `['rekap']`, and navigation back to list page when deleted from a detail page.

- [ ] **Step 1: Wire `TransactionDeleteModal` into `PenawaranListPage` and `PenawaranDetailPage`**

Show Delete action strictly when `user?.role === 'OPERATOR'` for **all** statuses (removing the old `status === 'DRAFT'` restriction and replacing `window.confirm` / legacy `deletePenawaran`). On detail page, navigate to `/penawaran` on success.

- [ ] **Step 2: Wire `TransactionDeleteModal` into `InvoiceListPage` and `InvoiceDetailPage`**

Show Delete action strictly when `user?.role === 'OPERATOR'` for **all** statuses (replacing legacy `deleteInvoice`). On detail page, navigate to `/faktur` on success.

- [ ] **Step 3: Wire `TransactionDeleteModal` into `PaymentListPage`, `PaymentDetailPage`, `ReceiptListPage`, and `ReceiptDetailPage`**

Add Operator-only Delete button alongside existing Cancel button (for both active and `CANCELLED` records) so cancelled records can also be removed from lists cleanly. On detail pages, navigate to `/pembayaran` or `/kwitansi` on success.

- [ ] **Step 4: Run full frontend build and backend tests**

Run: `cd frontend; npm run build` and `cd backend; mvn test`
Expected: Both PASS cleanly with zero errors.

- [ ] **Step 5: Verify visually in browser (Operate-mode check)**

Verify on desktop and mobile viewports:
- Login as `ADMIN`: confirm zero delete buttons appear on SPH, Faktur, Pembayaran, and Kwitansi list/detail pages.
- Login as `OPERATOR`: open delete modal on an issued SPH with a PAID Invoice, test wrong password (inline error, stays logged in), test `DETACH_ONLY` vs `CASCADE_ALL`, and verify Dashboard/Rekap update immediately.

- [ ] **Step 6: Commit**

```powershell
git add frontend/src/pages/
git commit -m "feat(ui): wire Operator password-verified soft-delete across SPH, Faktur, Pembayaran, and Kwitansi pages"
```

---

### Task 10: Simplify `PaymentFormPage` UI (Operate-Mode Anti-Slop Refinement, Zero Logic Changes)

**Files:**
- Modify: `frontend/src/pages/PaymentFormPage.tsx`

**Interfaces:**
- Consumes: All existing state, handlers, FIFO auto-allocation, split Kas/Bank + Deposit calculations, `targetInvoiceId` focus logic, validation rules, and confirmation modal inside `PaymentFormPage.tsx` (**do NOT alter any business logic, state transitions, or API payloads**).
- Produces: A calm, high-clarity Operate-mode `PaymentFormPage` following `impeccable` (Operate mode) + `antislop-ui` + `antislop-human` rules.

- [ ] **Step 1: Strip AI-slop visual chrome and duplicate banners in `PaymentFormPage.tsx`**

Apply these exact presentation changes without touching calculation or submit handlers:
1. **Canvas & Surface Restraint:** Replace full-page blue gradient/glassmorphic backdrops and excessive pill radii with a solid neutral canvas (`bg-slate-50 dark:bg-slate-950`), flat solid cards (`bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl`), and consistent `rounded-lg` inputs/buttons.
2. **Header Cleanup:** Remove the decorative `"Finansial & Kas"` pill badge and large glowing icon box; keep a concise title (`"Catat Pembayaran"`) and single-line subtitle.
3. **Remove Duplicate Deposit Banner:** Delete the large right-column amber `"SALDO DEPOSIT CUSTOMER AKTIF"` card. Keep deposit balance shown once cleanly inside the `"Potong Deposit"` toggle control in the left column.
4. **Slim Target-Invoice Bar:** Replace the full-width teal banner for `targetInvoiceId` with a compact single-line inline bar directly above the invoice table (`"Fokus Faktur {number} · Tampilkan semua"`).

- [ ] **Step 2: Simplify table actions, labels, and reading flow (Left → Right → Submit)**

1. **Plain Indonesian Copy:**
   - `"Alokasi ke Faktur Penjualan (Settlement)"` → `"Faktur yang Dibayar"`
   - `"Simpan & Konfirmasi Pembayaran"` → `"Simpan Pembayaran"` (single-line button)
   - Remove noisy helper text (`"Mode Manual aktif: Anda telah mengkustomisasi alokasi faktur."`).
2. **Reduce Competing Buttons:**
   - Replace the giant `"⚡ Lunasi Semua Tagihan"` bordered card button with a subtle inline text action (`"Isi sesuai sisa tagihan"`).
   - Replace the two cramped per-row buttons (`"Bayar Penuh"` + `"Alokasikan Sisa"`) with a single clean `"Lunasi"` button per invoice row (calling `handlePayInvoiceFull(inv)`), while keeping manual input editable.
   - Replace chunky pill buttons (`"Kembalikan ke Auto-Alokasi"`, `"Kosongkan"`) in the table header with quiet text links (`"Auto-bagi"` · `"Kosongkan"`).
3. **Right-Column Summary & Primary CTA:**
   - Format all currency figures with `tabular-nums` right-aligned.
   - Show only relevant summary rows (`Diterima (Kas/Bank)`, `Potong Deposit` only when `depositNum > 0`, `Dialokasikan ke Faktur`, and `Kelebihan → Deposit` only when `excessNum > 0`, or inline red warning when `isOverAllocated`).
   - Place the primary `"Simpan Pembayaran"` button directly at the bottom of the summary card (with `"Batal"` beside it) so the user submits right where they finish verifying the numbers.

- [ ] **Step 3: Run frontend build to verify zero TypeScript or bundle regressions**

Run: `cd frontend; npm run build`
Expected: PASS with zero errors.

- [ ] **Step 4: Visual QA check on desktop & mobile viewports**

Verify `/pembayaran/baru` (both plain and `?invoiceId=...` with a customer who has active deposit balance):
- Deposit balance appears once (no duplicate amber banner).
- Split Kas/Bank + Deposit, FIFO Auto-bagi, single-row `Lunasi`, and `Simpan Pembayaran` confirmation modal all work identically to before.
- No horizontal overflow or cramped wrapping on desktop (1280px+) or mobile (390px).

- [ ] **Step 5: Commit**

```powershell
git add frontend/src/pages/PaymentFormPage.tsx
git commit -m "refactor(ui): simplify PaymentFormPage layout and copy to calm Operate-mode design"
```
