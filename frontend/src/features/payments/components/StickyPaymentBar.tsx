import React from 'react';
import { AlertTriangle } from 'lucide-react';
import { formatRupiah, type PaymentSummary } from '../paymentCalculations';

interface StickyPaymentBarProps {
  summary: PaymentSummary;
  selectedInvoiceCount: number;
  hasCustomer: boolean;
  onCancel: () => void;
  onSubmitClick: () => void;
  onAutoFixUnderpayment?: () => void;
  isSubmitting: boolean;
}

export const StickyPaymentBar: React.FC<StickyPaymentBarProps> = ({
  summary,
  selectedInvoiceCount,
  hasCustomer,
  onCancel,
  onSubmitClick,
  onAutoFixUnderpayment,
  isSubmitting,
}) => {
  const canSubmit =
    hasCustomer &&
    summary.totalPayment > 0 &&
    !summary.validationError &&
    !isSubmitting;

  return (
    <div className="sticky bottom-0 z-20 bg-white/95 dark:bg-slate-900/95 backdrop-blur-sm border-t border-slate-200 dark:border-slate-800 shadow-[0_-4px_16px_rgba(0,0,0,0.06)] dark:shadow-[0_-4px_16px_rgba(0,0,0,0.35)] -mx-4 px-4 sm:mx-0 sm:px-5 py-3.5 sm:rounded-xl sm:border">
      {summary.validationError && (
        <div
          role="alert"
          className="mb-3 px-3 py-2 rounded-lg bg-rose-50 dark:bg-rose-950/60 border border-rose-200 dark:border-rose-800 flex flex-wrap items-center justify-between gap-2 text-xs text-rose-700 dark:text-rose-300"
        >
          <div className="flex items-center gap-2">
            <AlertTriangle className="w-4 h-4 flex-shrink-0" aria-hidden="true" />
            <span>{summary.validationError}</span>
          </div>
          {summary.isOverAllocated && onAutoFixUnderpayment && (
            <button
              type="button"
              onClick={onAutoFixUnderpayment}
              className="font-semibold underline hover:no-underline whitespace-nowrap"
            >
              Sesuaikan alokasi ke nominal bayar
            </button>
          )}
        </div>
      )}

      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1 text-xs text-slate-600 dark:text-slate-400 tabular-nums">
          <span>
            Faktur: <strong className="text-slate-900 dark:text-white">{selectedInvoiceCount}</strong>
          </span>
          {summary.depositAmount > 0 && (
            <span>
              Deposit:{' '}
              <strong className="text-amber-700 dark:text-amber-400">
                {formatRupiah(summary.depositAmount)}
              </strong>
            </span>
          )}
          {summary.totalDiscount > 0 && (
            <span>
              Potongan:{' '}
              <strong className="text-teal-700 dark:text-teal-400">
                {formatRupiah(summary.totalDiscount)}
              </strong>
            </span>
          )}
          <span className="text-sm">
            Total Bayar:{' '}
            <strong className="text-slate-900 dark:text-white text-base">
              {formatRupiah(summary.totalPayment)}
            </strong>
          </span>
        </div>

        <div className="flex items-center justify-end gap-2.5">
          <button
            type="button"
            onClick={onCancel}
            disabled={isSubmitting}
            className="px-4 py-2 text-sm font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors disabled:opacity-50"
          >
            Batal
          </button>
          <button
            type="button"
            onClick={onSubmitClick}
            disabled={!canSubmit}
            className="px-5 py-2 text-sm font-semibold rounded-lg bg-blue-600 hover:bg-blue-700 text-white shadow-sm transition-colors disabled:opacity-45 disabled:cursor-not-allowed"
          >
            {isSubmitting ? 'Menyimpan...' : 'Simpan Pembayaran'}
          </button>
        </div>
      </div>
    </div>
  );
};
