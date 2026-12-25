# Payment Write-Off / Potongan Pelunasan ("Diikhlaskan") — Design Specification

**Date:** 2026-12-24  
**Status:** Draft for Review  
**Scope:** Payment-level invoice settlement write-off (`PaymentAllocation.discountAmount`) across Backend (`V23`, `Payment`, `PaymentService`, `TransactionDeleteService`, `RekapService`) and Frontend (`PaymentFormPage`, `PaymentDetailPage`, `PaymentListPage`, `TransactionDeleteModal`).

---

## 1. Intent & Why

In CV. ANDARA's real-world projects, clients frequently negotiate a small rounding or bonus at settlement time—for example, an Invoice is issued for **Rp 7.030.000**, and the client transfers a round **Rp 7.000.000** with the remaining **Rp 30.000** forgiven (*diikhlaskan* / bonus).

Recording Rp 7.000.000 without write-off support leaves an annoying **Rp 30.000** unpaid receivable forever; inflating the payment to Rp 7.030.000 falsifies bank/cashflow records and Receipts.

This feature adds a clean **Settlement Write-Off (`discount_amount`)** per invoice allocation on `Payment`:
- **Cash/Bank & Deposit received** (`Payment.amount`) remains strictly **Rp 7.000.000** (matching bank statements & `Receipt`).
- **Invoice settlement** (`Invoice.paidAmount`) increases by **`amount + discountAmount`** (**Rp 7.030.000**), marking the Invoice **LUNAS** with **Rp 0** outstanding.
- **Zero clutter in UI:** On `PaymentFormPage`, the write-off option appears contextually as a 1-click **"Ikhlaskan sisa Rp ..."** toggle whenever a user enters a partial payment on an invoice—keeping normal payments completely uncluttered.

---

## 2. Non-Negotiable Financial Invariants

1. `allocation.amount >= 0`, `allocation.discountAmount >= 0`, and `allocation.amount + allocation.discountAmount > 0`.
2. **Invoice cap:** `allocation.amount + allocation.discountAmount <= invoice.outstanding` (cannot over-settle an invoice).
3. **Real money cap:** `SUM(allocation.amount) <= payment.amount` (write-offs NEVER consume `payment.amount` and NEVER create/consume customer `deposit`).
4. **Deposit cap:** `payment.depositAmount <= SUM(allocation.amount)` (customer deposit can only pay real allocated amounts, never write-offs).
5. **Reversal symmetry:** Both `PaymentService.cancelPayment` and `TransactionDeleteService` (payment soft-delete / cascade) MUST roll back `invoice.paidAmount` by **`allocation.amount + allocation.discountAmount`**.
6. **Receipts (`Kwitansi`):** `Receipt.amount` continues to reflect `payment.amount` (actual money received, e.g., Rp 7.000.000).
7. **Precision:** `BigDecimal` / `NUMERIC(15,2)` exclusively.

---

## 3. Database & Domain Changes (`V23__payment_allocation_discount.sql`)

- `ALTER TABLE payment_allocations ADD COLUMN IF NOT EXISTS discount_amount NUMERIC(15,2) NOT NULL DEFAULT 0;`
- `ALTER TABLE payment_allocations ADD CONSTRAINT chk_payment_alloc_discount_nonneg CHECK (discount_amount >= 0);`
- `PaymentAllocation.java`: add `discountAmount` (`BigDecimal.ZERO` default) + helper `getTotalSettled()` (`amount + discountAmount`).
- `Payment.java`: add helper `getTotalDiscountAmount()` summing `allocations.stream().map(PaymentAllocation::getDiscountAmount)`.
- `AllocationItemRequest.java`:
  - Relax `@DecimalMin` on `amount` to `0.00` (with `@NotNull`) and add `@DecimalMin("0.00") BigDecimal discountAmount = BigDecimal.ZERO`.
  - Backend `PaymentService.createPayment` validates `amount + discountAmount > 0` for every allocation item.
- `PaymentDTO.java`: add `BigDecimal totalDiscountAmount`.
- `PaymentAllocationDTO.java`: add `BigDecimal discountAmount`.

---

## 4. Reporting & Rekap Impact

- **Dashboard / Rekap Payments:** `sumAmountConfirmed*` continues summing `payment.amount` (actual cash/deposit inflow, Rp 7.000.000).
- **Dashboard / Rekap Piutang:** `invoice.paidAmount` includes `discountAmount`, so `outstanding` is accurately Rp 0 (`LUNAS`).
- **`RekapPaymentDTO` / `PaymentDTO`:** Expose `totalDiscountAmount` so operators can see how much was written off alongside cash received.

---

## 5. Frontend UX Design (`impeccable` Operate Mode — Zero Clutter)

1. **`PaymentFormPage.tsx` (Contextual 1-Click Write-Off):**
   - Keep the invoice allocation table clean: do NOT add a permanent extra column.
   - Inside each invoice row's `"Alokasi Bayar"` cell:
     - When the user enters an amount `0 < amount < invoice.outstanding` (e.g. `7.000.000` on `7.030.000`), automatically show a compact, single-line checkbox/chip directly underneath:
       - `[ ] Ikhlaskan sisa Rp 30.000 (Lunas)`
     - Checking it sets `discountAmount = invoice.outstanding - amount` (editable via a small inline number input if they want a custom write-off amount instead of the full remainder), and immediately updates the row status badge to **`✓ Lunas`** with a subtle `"Potongan Rp 30.000"` tag.
     - Also provide a subtle `"Potongan"` link when `amount === 0` or `amount === ''` only if needed, keeping default rows clean.
   - In the **Summary** block & **Confirmation Modal**:
     - Show `"Potongan / Diikhlaskan"` row **only when `totalDiscountNum > 0`**.
     - Submit payload sends `{ invoiceId, amount, discountAmount, notes }` per allocation.
2. **`PaymentDetailPage.tsx` & `PaymentListPage.tsx`:**
   - Show `"Potongan: Rp ..."` badge/row **only when `totalDiscountAmount > 0`** (or per allocation row when `discountAmount > 0`).
