# Payment Write-Off / Potongan Pelunasan Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Support per-invoice settlement write-off (`discountAmount` / "diikhlaskan") on `Payment` so an invoice (e.g. Rp 7.030.000) is marked `LUNAS` when the client pays a rounded amount (e.g. Rp 7.000.000) while keeping cashflow, deposit ledger, receipts, and payment cancellation/soft-delete reversals 100% accurate.

**Architecture:** Add `discount_amount NUMERIC(15,2) NOT NULL DEFAULT 0` to `payment_allocations` via Flyway `V23`, update `PaymentService.createPayment`, `PaymentService.cancelPayment`, and `TransactionDeleteService` to settle and roll back `amount + discountAmount`, expose `discountAmount` / `totalDiscountAmount` in Payment DTOs, and add a zero-clutter contextual `"Ikhlaskan sisa Rp ..."` 1-click toggle on `PaymentFormPage.tsx`.

**Tech Stack:** Java 17+, Spring Boot 3, Spring Data JPA, PostgreSQL, Flyway, JUnit 5 + MockMvc, React 18, TypeScript, Tailwind CSS.

**Spec:** [2026-12-24-payment-writeoff-design.md](file:///c:/project/andara-erp/docs/superpowers/specs/2026-12-24-payment-writeoff-design.md)

## Global Constraints

- `allocation.amount >= 0`, `allocation.discountAmount >= 0`, `allocation.amount + allocation.discountAmount > 0`, and `allocation.amount + allocation.discountAmount <= invoice.outstanding`.
- `SUM(allocation.amount) <= payment.amount` (write-offs NEVER consume `payment.amount` and NEVER create/consume customer deposit).
- `payment.depositAmount <= SUM(allocation.amount)` (deposit can only cover real allocated amounts).
- Cancellation (`PaymentService.cancelPayment`) and soft-delete (`TransactionDeleteService`) MUST roll back `invoice.paidAmount` by `allocation.amount + allocation.discountAmount`.
- Monetary precision uses `BigDecimal` / `NUMERIC(15,2)` only; schema changes use Flyway `V23__payment_allocation_discount.sql`.
- UI follows `impeccable` (Operate mode) & `antislop-ui`: zero extra table columns, contextual 1-click `"Ikhlaskan sisa"` chip only when relevant, summary row shown only when `totalDiscount > 0`.

## Review Focus

1. **Cancel & Soft-Delete Reversal with `discountAmount > 0`:** Cancelling or soft-deleting a `CONFIRMED` payment that settled Rp 7.000.000 cash + Rp 30.000 write-off MUST roll back `invoice.paidAmount` by the full **Rp 7.030.000** (not just Rp 7.000.000), reverting the invoice from `PAID` back to `UNPAID` with `outstanding = Rp 7.030.000`. *(Pinned in Task 2 & Task 3)*
2. **Write-Off Does Not Inflate Cash or Surplus Deposit:** Paying Rp 7.000.000 cash with `amount = 7.000.000` and `discountAmount = 30.000` MUST record `payment.amount = 7.000.000`, `excess = 0`, and `deposit = 0` (no false surplus or over-allocation error). *(Pinned in Task 2)*
3. **Over-Settlement Guard:** `amount + discountAmount > invoice.outstanding` MUST fail with `400 INVALID_REQUEST` even if `amount <= invoice.outstanding`. *(Pinned in Task 2)*
4. **Pure Write-Off (`amount = 0`, `discountAmount > 0`):** If `paymentAmount == 0` is blocked at payment level (`totalPaymentNum <= 0`), ensure multi-invoice payment where Invoice A gets Rp 5.000.000 cash and Invoice B gets Rp 0 cash + Rp 30.000 write-off works cleanly (`amount = 0, discountAmount = 30.000`). *(Pinned in Task 2)*
5. **UI Auto-Clamping When User Edits Allocation Amount:** In `PaymentFormPage.tsx`, if user toggles `"Ikhlaskan sisa"` and then edits `amount` upward, `discountAmount` must automatically clamp to `Math.max(0, Math.min(discountAmount, inv.outstanding - newAmount))` so the form never gets stuck in an invalid over-settled state. *(Pinned in Task 4)*

---

### Task 1: Flyway `V23` Migration, Entity & DTO Updates

**Files:**
- Create: `backend/src/main/resources/db/migration/V23__payment_allocation_discount.sql`
- Modify: `backend/src/main/java/com/andara/erp/entity/PaymentAllocation.java`
- Modify: `backend/src/main/java/com/andara/erp/entity/Payment.java`
- Modify: `backend/src/main/java/com/andara/erp/dto/payment/AllocationItemRequest.java`
- Modify: `backend/src/main/java/com/andara/erp/dto/payment/PaymentAllocationDTO.java`
- Modify: `backend/src/main/java/com/andara/erp/dto/payment/PaymentDTO.java`

- [ ] **Step 1:** Create `V23__payment_allocation_discount.sql` adding `discount_amount NUMERIC(15,2) NOT NULL DEFAULT 0` + non-negative check constraint on `payment_allocations`.
- [ ] **Step 2:** Add `discountAmount` (`BigDecimal.ZERO`) and `getTotalSettled()` to `PaymentAllocation.java`, and `getTotalDiscountAmount()` to `Payment.java`.
- [ ] **Step 3:** Update `AllocationItemRequest` (`@DecimalMin("0.00")` on `amount`, add `discountAmount` with `@DecimalMin("0.00")`), `PaymentAllocationDTO` (`discountAmount`), and `PaymentDTO` (`totalDiscountAmount`).
- [ ] **Step 4:** Run `cd backend; mvn test -Dtest=HealthControllerTest` to verify V23 migration and Hibernate validation pass.
- [ ] **Step 5:** Commit: `feat(db): add discount_amount to payment_allocations (V23)`

---

### Task 2: `PaymentService` Write-Off Creation & Cancellation Reversal (TDD)

**Files:**
- Modify: `backend/src/main/java/com/andara/erp/service/PaymentService.java`
- Modify Test: `backend/src/test/java/com/andara/erp/controller/PaymentControllerTest.java`

- [ ] **Step 1 (RED):** Add failing tests in `PaymentControllerTest.java`:
  1. `testCreatePaymentWithWriteOffMarksInvoiceLunasAndKeepsCashAccurate` (Invoice Rp 7.030.000, Cash Rp 7.000.000 + `discountAmount` Rp 30.000 -> Invoice `PAID`, `outstanding = 0`, `payment.amount = 7.000.000`, `excess = 0`, `totalDiscountAmount = 30.000`).
  2. `testCreatePaymentWithWriteOffExceedingOutstandingFails` (`amount + discountAmount > outstanding` -> `400`).
  3. `testCreateMultiInvoicePaymentWithPureWriteOffLineSucceeds` (Invoice A `amount = 5.000.000, discount = 0`; Invoice B `amount = 0, discount = 30.000`).
  4. `testCancelPaymentWithWriteOffReversesFullSettledAmount` (cancelling rolls back `invoice.paidAmount` by Rp 7.030.000 -> `UNPAID`, `outstanding = 7.030.000`).
- [ ] **Step 2:** Run `cd backend; mvn test -Dtest=PaymentControllerTest` -> confirm RED.
- [ ] **Step 3:** Update `PaymentService.createPayment`, `cancelPayment`, and `mapToDTO`:
  - Validate `amount >= 0`, `discountAmount >= 0`, `amount + discountAmount > 0`, and `amount + discountAmount <= outstanding`.
  - Add `item.getAmount().add(discountAmount)` to `invoice.paidAmount`.
  - In `cancelPayment`, subtract `allocation.getAmount().add(nonNull(allocation.getDiscountAmount()))` from `invoice.paidAmount`.
  - Populate `discountAmount` and `totalDiscountAmount` in `mapToDTO`.
- [ ] **Step 4:** Run `cd backend; mvn test -Dtest=PaymentControllerTest` -> confirm GREEN.
- [ ] **Step 5:** Commit: `feat(payment): support invoice settlement write-off and full reversal on cancel`

---

### Task 3: `TransactionDeleteService` Reversal Symmetry for Write-Offs (TDD)

**Files:**
- Modify: `backend/src/main/java/com/andara/erp/service/TransactionDeleteService.java`
- Modify Test: `backend/src/test/java/com/andara/erp/service/TransactionDeleteServiceTest.java`

- [ ] **Step 1 (RED):** Add `testSoftDeleteConfirmedPaymentWithWriteOffReversesFullSettledAmount()` in `TransactionDeleteServiceTest.java` (asserting Invoice reverts from `PAID` to `UNPAID` with full `outstanding = 7.030.000` after soft-deleting the payment).
- [ ] **Step 2:** Run `cd backend; mvn test -Dtest=TransactionDeleteServiceTest#testSoftDeleteConfirmedPaymentWithWriteOffReversesFullSettledAmount` -> confirm RED.
- [ ] **Step 3:** Update `TransactionDeleteService` payment allocation rollback (`softDeletePaymentsWithReversal` / `softDeletePayment`) to subtract `allocation.getAmount().add(nonNull(allocation.getDiscountAmount()))` from `invoice.paidAmount`.
- [ ] **Step 4:** Run `cd backend; mvn test` (full backend suite) -> confirm ALL PASS.
- [ ] **Step 5:** Commit: `fix(delete): reverse payment write-off discountAmount on payment soft-delete`

---

### Task 4: Frontend Types, Contextual 1-Click Write-Off on `PaymentFormPage.tsx`, & Display on Detail/List Pages

**Files:**
- Modify: `frontend/src/types/payment.ts`
- Modify: `frontend/src/pages/PaymentFormPage.tsx`
- Modify: `frontend/src/pages/PaymentDetailPage.tsx`
- Modify: `frontend/src/pages/PaymentListPage.tsx`

- [ ] **Step 1:** Add `discountAmount?: number` to `PaymentAllocation` & `AllocationItemInput`, and `totalDiscountAmount?: number` to `Payment` in `frontend/src/types/payment.ts`.
- [ ] **Step 2:** In `PaymentFormPage.tsx` (following `impeccable` Operate mode — zero table clutter):
  - Extend `allocations` state to `{ amount: string; discountAmount: string; notes: string }`.
  - Below each invoice's `"Alokasi Bayar (Rp)"` input, when `allocNum > 0 && allocNum < inv.outstanding`:
    - Show a clean 1-click toggle chip: `"Ikhlaskan sisa Rp {remaining} (Lunas)"`.
    - When checked, set `discountAmount = remaining.toString()` (and show a small editable `"Potongan (Rp)"` input inline if user wants a custom write-off amount).
    - Auto-clamp `discountAmount` whenever `amount` changes so `amount + discountAmount <= inv.outstanding`.
  - Update row status badge (`✓ Lunas` when `allocNum + discountNum >= inv.outstanding`) and show subtle `"Potongan Rp ..."` caption when `discountNum > 0`.
  - In Summary & Confirmation Modal: show `"Potongan / Diikhlaskan"` row ONLY when `totalDiscountNum > 0`.
  - Include `discountAmount` in `allocations` payload when `amount > 0 || discountAmount > 0`.
- [ ] **Step 3:** In `PaymentDetailPage.tsx` and `PaymentListPage.tsx`, display `"Potongan Rp ..."` subtly ONLY when `totalDiscountAmount > 0` / `allocation.discountAmount > 0`.
- [ ] **Step 4:** Run `cd frontend; npm run build` (`tsc && vite build`) and verify PASS with 0 errors.
- [ ] **Step 5:** Commit: `feat(ui): add contextual 1-click settlement write-off in PaymentFormPage and Payment views`
