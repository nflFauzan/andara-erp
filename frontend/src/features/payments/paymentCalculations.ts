import type { Invoice } from '../../types/invoice';

export interface AllocationDraft {
  amount: number;
  discountAmount: number;
  notes: string;
}

export interface PaymentSummary {
  totalAllocated: number;
  totalDiscount: number;
  totalSettled: number;
  cashAmount: number;
  depositAmount: number;
  totalPayment: number;
  excessToDeposit: number;
  isOverAllocated: boolean;
  hasOverSettledInvoice: boolean;
  validationError: string | null;
}

export function toSen(val: number): number {
  return Math.round(val * 100);
}

export function roundCurrency(val: number): number {
  return Math.round(val * 100) / 100;
}

export function formatRupiah(val: number): string {
  return new Intl.NumberFormat('id-ID', {
    style: 'currency',
    currency: 'IDR',
    minimumFractionDigits: 0,
    maximumFractionDigits: 0,
  }).format(val);
}

export function computePaymentSummary(params: {
  invoices: Invoice[];
  allocations: Record<number, AllocationDraft>;
  useDeposit: boolean;
  depositBalance: number;
  manualCashAmount: number | null;
}): PaymentSummary {
  const { invoices, allocations, useDeposit, depositBalance, manualCashAmount } = params;

  let totalAllocated = 0;
  let totalDiscount = 0;
  let hasOverSettledInvoice = false;
  let overSettledError: string | null = null;

  for (const inv of invoices) {
    const draft = allocations[inv.id];
    if (!draft) continue;

    const amt = Math.max(0, draft.amount || 0);
    const disc = Math.max(0, draft.discountAmount || 0);

    totalAllocated = roundCurrency(totalAllocated + amt);
    totalDiscount = roundCurrency(totalDiscount + disc);

    if (toSen(amt + disc) > toSen(inv.outstanding)) {
      hasOverSettledInvoice = true;
      if (!overSettledError) {
        overSettledError = `Pembayaran + potongan untuk Faktur ${inv.number} (${formatRupiah(
          roundCurrency(amt + disc)
        )}) melebihi sisa tagihan (${formatRupiah(inv.outstanding)}).`;
      }
    }
  }

  const totalSettled = roundCurrency(totalAllocated + totalDiscount);
  const safeDepositBalance = Math.max(0, depositBalance || 0);

  let depositAmount = 0;
  if (useDeposit && safeDepositBalance > 0) {
    if (totalAllocated > 0) {
      depositAmount = roundCurrency(Math.min(safeDepositBalance, totalAllocated));
    } else if (manualCashAmount === null) {
      depositAmount = 0;
    }
  }

  const cashNeeded = roundCurrency(Math.max(0, totalAllocated - depositAmount));
  const cashAmount =
    manualCashAmount !== null ? roundCurrency(Math.max(0, manualCashAmount)) : cashNeeded;

  const totalPayment = roundCurrency(cashAmount + depositAmount);
  const excessToDeposit = roundCurrency(Math.max(0, totalPayment - totalAllocated));
  const isOverAllocated = toSen(totalAllocated) > toSen(totalPayment);

  let validationError: string | null = null;
  if (overSettledError) {
    validationError = overSettledError;
  } else if (useDeposit && toSen(depositAmount) > toSen(safeDepositBalance)) {
    validationError = `Potongan deposit (${formatRupiah(depositAmount)}) melebihi saldo tersedia (${formatRupiah(
      safeDepositBalance
    )}).`;
  } else if (isOverAllocated) {
    validationError = `Total faktur yang dibayar (${formatRupiah(
      totalAllocated
    )}) melebihi total pembayaran (${formatRupiah(totalPayment)}).`;
  }

  return {
    totalAllocated,
    totalDiscount,
    totalSettled,
    cashAmount,
    depositAmount,
    totalPayment,
    excessToDeposit,
    isOverAllocated,
    hasOverSettledInvoice,
    validationError,
  };
}

export function autoDistributeFifo(
  invoices: Invoice[],
  totalAvailable: number
): Record<number, AllocationDraft> {
  let remaining = roundCurrency(Math.max(0, totalAvailable));
  const result: Record<number, AllocationDraft> = {};

  for (const inv of invoices) {
    const fill = roundCurrency(Math.min(inv.outstanding, remaining));
    result[inv.id] = {
      amount: fill,
      discountAmount: 0,
      notes: '',
    };
    remaining = roundCurrency(Math.max(0, remaining - fill));
  }

  return result;
}
