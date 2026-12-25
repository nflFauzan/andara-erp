import React from 'react';
import { CheckCircle2, X } from 'lucide-react';
import type { Invoice } from '../../../types/invoice';
import type { PaymentMethod } from '../../../types/payment';
import { formatRupiah, type AllocationDraft, type PaymentSummary } from '../paymentCalculations';

const METHOD_LABELS: Record<PaymentMethod, string> = {
  BANK_TRANSFER: 'Transfer Bank',
  CASH: 'Tunai / Kas',
  GIRO: 'Cek / Giro',
  DEPOSIT: 'Potong Deposit',
  OTHER: 'Lainnya',
};

interface PaymentConfirmModalProps {
  isOpen: boolean;
  onClose: () => void;
  onConfirm: () => void;
  isSubmitting: boolean;
  customerName: string;
  paymentDate: string;
  paymentMethod: PaymentMethod;
  destinationAccount: string;
  reference: string;
  summary: PaymentSummary;
  invoices: Invoice[];
  allocations: Record<number, AllocationDraft>;
}

export const PaymentConfirmModal: React.FC<PaymentConfirmModalProps> = ({
  isOpen,
  onClose,
  onConfirm,
  isSubmitting,
  customerName,
  paymentDate,
  paymentMethod,
  destinationAccount,
  reference,
  summary,
  invoices,
  allocations,
}) => {
  if (!isOpen) return null;

  const selectedInvoices = invoices.filter((inv) => {
    const a = allocations[inv.id];
    return a && (a.amount > 0 || a.discountAmount > 0);
  });

  const effectiveMethodLabel =
    summary.cashAmount > 0 ? METHOD_LABELS[paymentMethod] : 'Potong Saldo Deposit';

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-payment-title"
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/60 backdrop-blur-xs"
    >
      <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl max-w-lg w-full shadow-xl overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <CheckCircle2 className="w-5 h-5 text-blue-600 dark:text-blue-400" aria-hidden="true" />
            <h3 id="confirm-payment-title" className="text-base font-semibold text-slate-900 dark:text-white">
              Konfirmasi Simpan Pembayaran
            </h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            aria-label="Tutup modal konfirmasi"
            className="p-1 rounded-lg text-slate-400 hover:text-slate-700 dark:hover:text-slate-200"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 space-y-4 text-sm max-h-[70vh] overflow-y-auto">
          <div className="grid grid-cols-2 gap-3 bg-slate-50 dark:bg-slate-950 p-3.5 rounded-xl border border-slate-200 dark:border-slate-800 text-xs">
            <div>
              <span className="text-slate-500 dark:text-slate-400 block">Customer</span>
              <span className="font-semibold text-slate-900 dark:text-white">{customerName}</span>
            </div>
            <div>
              <span className="text-slate-500 dark:text-slate-400 block">Tanggal</span>
              <span className="font-semibold text-slate-900 dark:text-white tabular-nums">{paymentDate}</span>
            </div>
            <div>
              <span className="text-slate-500 dark:text-slate-400 block">Metode</span>
              <span className="font-semibold text-slate-900 dark:text-white">{effectiveMethodLabel}</span>
            </div>
            {reference && (
              <div>
                <span className="text-slate-500 dark:text-slate-400 block">Referensi</span>
                <span className="font-semibold text-slate-900 dark:text-white">{reference}</span>
              </div>
            )}
            {summary.cashAmount > 0 && destinationAccount && (
              <div className="col-span-2">
                <span className="text-slate-500 dark:text-slate-400 block">Rekening Tujuan</span>
                <span className="font-semibold text-slate-900 dark:text-white">{destinationAccount}</span>
              </div>
            )}
          </div>

          {selectedInvoices.length > 0 && (
            <div className="space-y-2">
              <div className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                Rincian Faktur ({selectedInvoices.length})
              </div>
              <div className="divide-y divide-slate-200 dark:divide-slate-800 border border-slate-200 dark:border-slate-800 rounded-xl overflow-hidden">
                {selectedInvoices.map((inv) => {
                  const a = allocations[inv.id];
                  return (
                    <div key={inv.id} className="px-3.5 py-2.5 flex items-center justify-between gap-2 text-xs">
                      <span className="font-mono font-semibold text-slate-900 dark:text-white">
                        {inv.number}
                      </span>
                      <div className="text-right tabular-nums">
                        <div className="font-semibold text-slate-900 dark:text-white">
                          {formatRupiah(a.amount)}
                        </div>
                        {a.discountAmount > 0 && (
                          <div className="text-teal-700 dark:text-teal-400">
                            Potongan: {formatRupiah(a.discountAmount)}
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          <div className="border-t border-slate-200 dark:border-slate-800 pt-3 space-y-1.5 text-xs tabular-nums">
            {summary.cashAmount > 0 && (
              <div className="flex justify-between text-slate-600 dark:text-slate-400">
                <span>Uang Diterima (Kas/Bank)</span>
                <span className="font-semibold text-slate-900 dark:text-white">
                  {formatRupiah(summary.cashAmount)}
                </span>
              </div>
            )}
            {summary.depositAmount > 0 && (
              <div className="flex justify-between text-amber-700 dark:text-amber-400">
                <span>Potong Saldo Deposit</span>
                <span className="font-semibold">{formatRupiah(summary.depositAmount)}</span>
              </div>
            )}
            {summary.totalDiscount > 0 && (
              <div className="flex justify-between text-teal-700 dark:text-teal-400">
                <span>Total Potongan / Diikhlaskan</span>
                <span className="font-semibold">{formatRupiah(summary.totalDiscount)}</span>
              </div>
            )}
            {summary.excessToDeposit > 0 && (
              <div className="flex justify-between text-blue-700 dark:text-blue-400">
                <span>Kelebihan Masuk ke Deposit</span>
                <span className="font-semibold">{formatRupiah(summary.excessToDeposit)}</span>
              </div>
            )}
            <div className="flex justify-between text-sm font-bold text-slate-900 dark:text-white pt-1.5 border-t border-slate-200 dark:border-slate-800">
              <span>Total Pembayaran</span>
              <span>{formatRupiah(summary.totalPayment)}</span>
            </div>
          </div>
        </div>

        <div className="px-5 py-3.5 bg-slate-50 dark:bg-slate-950 border-t border-slate-200 dark:border-slate-800 flex justify-end gap-2.5">
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            className="px-4 py-2 text-sm font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-white dark:hover:bg-slate-800 transition-colors disabled:opacity-50"
          >
            Periksa Kembali
          </button>
          <button
            type="button"
            onClick={onConfirm}
            disabled={isSubmitting}
            className="px-5 py-2 text-sm font-semibold rounded-lg bg-blue-600 hover:bg-blue-700 text-white transition-colors disabled:opacity-50"
          >
            {isSubmitting ? 'Menyimpan...' : 'Ya, Simpan Pembayaran'}
          </button>
        </div>
      </div>
    </div>
  );
};
