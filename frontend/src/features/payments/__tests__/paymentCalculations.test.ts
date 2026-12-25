import { describe, it, expect } from 'vitest';
import {
  computePaymentSummary,
  autoDistributeFifo,
  toSen,
  roundCurrency,
  type AllocationDraft,
} from '../paymentCalculations';
import type { Invoice } from '../../../types/invoice';

const makeInvoice = (id: number, number: string, outstanding: number, date = '2026-09-18'): Invoice =>
  ({
    id,
    number,
    customerId: 1,
    customerCode: 'CUST-001',
    customerName: 'PT. Mahakarya Citra Sejati',
    date,
    totalAmount: outstanding,
    paidAmount: 0,
    outstanding,
    status: 'ISSUED',
    paymentStatus: 'UNPAID',
  } as Invoice);

describe('paymentCalculations', () => {
  it('converts to integer sen and rounds currency safely without IEEE 754 drift', () => {
    expect(toSen(0.1 + 0.2)).toBe(30);
    expect(roundCurrency(1000.125)).toBe(1000.13);
  });

  it('auto-syncs cashAmount from selected invoice allocations when manualCashAmount is null', () => {
    const invoices = [makeInvoice(1, 'INV-AND/2026/09/0001', 6_000_000)];
    const allocations: Record<number, AllocationDraft> = {
      1: { amount: 6_000_000, discountAmount: 0, notes: '' },
    };

    const summary = computePaymentSummary({
      invoices,
      allocations,
      useDeposit: false,
      depositBalance: 0,
      manualCashAmount: null,
    });

    expect(summary.totalAllocated).toBe(6_000_000);
    expect(summary.cashAmount).toBe(6_000_000);
    expect(summary.depositAmount).toBe(0);
    expect(summary.totalPayment).toBe(6_000_000);
    expect(summary.excessToDeposit).toBe(0);
    expect(summary.isOverAllocated).toBe(false);
    expect(summary.validationError).toBeNull();
  });

  it('handles write-off discount (potongan/diikhlaskan) cleanly without requiring extra cash', () => {
    const invoices = [makeInvoice(1, 'INV-AND/2026/09/0001', 6_000_000)];
    const allocations: Record<number, AllocationDraft> = {
      1: { amount: 4_999_000, discountAmount: 1_001_000, notes: '' },
    };

    const summary = computePaymentSummary({
      invoices,
      allocations,
      useDeposit: false,
      depositBalance: 0,
      manualCashAmount: null,
    });

    expect(summary.totalAllocated).toBe(4_999_000);
    expect(summary.totalDiscount).toBe(1_001_000);
    expect(summary.totalSettled).toBe(6_000_000);
    expect(summary.cashAmount).toBe(4_999_000);
    expect(summary.hasOverSettledInvoice).toBe(false);
    expect(summary.validationError).toBeNull();
  });

  it('treats excess manual cash as deposit customer without error', () => {
    const invoices = [makeInvoice(1, 'INV-AND/2026/09/0001', 6_000_000)];
    const allocations: Record<number, AllocationDraft> = {
      1: { amount: 6_000_000, discountAmount: 0, notes: '' },
    };

    const summary = computePaymentSummary({
      invoices,
      allocations,
      useDeposit: false,
      depositBalance: 0,
      manualCashAmount: 7_000_000,
    });

    expect(summary.cashAmount).toBe(7_000_000);
    expect(summary.totalPayment).toBe(7_000_000);
    expect(summary.excessToDeposit).toBe(1_000_000);
    expect(summary.isOverAllocated).toBe(false);
    expect(summary.validationError).toBeNull();
  });

  it('flags over-allocation when manual cash is smaller than allocated invoice total', () => {
    const invoices = [makeInvoice(1, 'INV-AND/2026/09/0001', 6_000_000)];
    const allocations: Record<number, AllocationDraft> = {
      1: { amount: 5_999_999, discountAmount: 0, notes: '' },
    };

    const summary = computePaymentSummary({
      invoices,
      allocations,
      useDeposit: false,
      depositBalance: 0,
      manualCashAmount: 4_999_000,
    });

    expect(summary.isOverAllocated).toBe(true);
    expect(summary.validationError).toContain('melebihi');
  });

  it('uses available customer deposit first and computes remaining cash needed', () => {
    const invoices = [makeInvoice(1, 'INV-AND/2026/09/0001', 6_000_000)];
    const allocations: Record<number, AllocationDraft> = {
      1: { amount: 6_000_000, discountAmount: 0, notes: '' },
    };

    const summary = computePaymentSummary({
      invoices,
      allocations,
      useDeposit: true,
      depositBalance: 1_000_000,
      manualCashAmount: null,
    });

    expect(summary.depositAmount).toBe(1_000_000);
    expect(summary.cashAmount).toBe(5_000_000);
    expect(summary.totalPayment).toBe(6_000_000);
    expect(summary.validationError).toBeNull();
  });

  it('distributes lump-sum payment across invoices in FIFO order', () => {
    const invoices = [
      makeInvoice(1, 'INV-1', 2_000_000, '2026-09-01'),
      makeInvoice(2, 'INV-2', 3_000_000, '2026-09-10'),
      makeInvoice(3, 'INV-3', 4_000_000, '2026-09-20'),
    ];

    const result = autoDistributeFifo(invoices, 3_500_000);
    expect(result[1].amount).toBe(2_000_000);
    expect(result[2].amount).toBe(1_500_000);
    expect(result[3].amount).toBe(0);
  });
});
