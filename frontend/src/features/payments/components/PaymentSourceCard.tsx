import React from 'react';
import { Check, Info } from 'lucide-react';
import type { PaymentMethod } from '../../../types/payment';
import { formatRupiah } from '../paymentCalculations';

interface PaymentSourceCardProps {
  depositBalance: number;
  useDeposit: boolean;
  onToggleDeposit: () => void;
  cashAmount: number;
  depositAmount: number;
  isManualOverride: boolean;
  manualCashInput: string;
  onChangeCashAmount: (val: string) => void;
  onResetAutoCash: () => void;
  excessToDeposit: number;
  paymentDate: string;
  onChangeDate: (val: string) => void;
  paymentMethod: PaymentMethod;
  onChangeMethod: (val: PaymentMethod) => void;
}

export const PaymentSourceCard: React.FC<PaymentSourceCardProps> = ({
  depositBalance,
  useDeposit,
  onToggleDeposit,
  cashAmount,
  depositAmount,
  isManualOverride,
  manualCashInput,
  onChangeCashAmount,
  onResetAutoCash,
  excessToDeposit,
  paymentDate,
  onChangeDate,
  paymentMethod,
  onChangeMethod,
}) => {
  const showCashMethod = !(useDeposit && cashAmount <= 0 && !isManualOverride);

  return (
    <section
      aria-labelledby="heading-payment-source"
      className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-5 space-y-4"
    >
      <h2 id="heading-payment-source" className="text-sm font-semibold text-slate-900 dark:text-white border-b border-slate-200 dark:border-slate-800 pb-3">
        Detail Pembayaran
      </h2>

      {/* Conditional Deposit Toggle (hanya tampil bila customer punya saldo > 0) */}
      {depositBalance > 0 && (
        <div className="p-3.5 rounded-lg border border-amber-200 dark:border-amber-900 bg-amber-50/60 dark:bg-amber-950/30 flex items-center justify-between gap-3">
          <div className="space-y-0.5">
            <div className="text-xs font-semibold text-slate-900 dark:text-white">
              Gunakan Saldo Deposit Customer
            </div>
            <div className="text-xs text-slate-600 dark:text-slate-400 tabular-nums">
              Tersedia {formatRupiah(depositBalance)}
              {useDeposit && depositAmount > 0 && (
                <span className="ml-1.5 font-medium text-amber-800 dark:text-amber-300">
                  (Dipakai: {formatRupiah(depositAmount)})
                </span>
              )}
            </div>
          </div>

          <button
            type="button"
            role="switch"
            aria-checked={useDeposit}
            onClick={onToggleDeposit}
            className={`px-3 py-1.5 rounded-lg text-xs font-semibold border transition-colors flex items-center gap-1.5 ${
              useDeposit
                ? 'bg-amber-600 border-amber-600 text-white'
                : 'bg-white dark:bg-slate-900 border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800'
            }`}
          >
            {useDeposit && <Check className="w-3.5 h-3.5" aria-hidden="true" />}
            {useDeposit ? 'Dipakai' : 'Pakai Deposit'}
          </button>
        </div>
      )}

      {/* Uang Diterima (Kas / Bank) */}
      <div>
        <div className="flex flex-wrap items-center justify-between gap-2 mb-1.5">
          <label
            htmlFor="payment-cash"
            className="text-xs font-medium text-slate-700 dark:text-slate-300"
          >
            Uang Diterima (Kas / Bank) <span className="text-rose-500">*</span>
          </label>
          {isManualOverride ? (
            <button
              type="button"
              onClick={onResetAutoCash}
              className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline"
            >
              Ikuti total faktur
            </button>
          ) : (
            <span className="text-[11px] text-slate-500 dark:text-slate-400">
              Otomatis mengikuti total faktur
            </span>
          )}
        </div>

        <input
          id="payment-cash"
          type="number"
          min="0"
          step="1000"
          placeholder="0"
          value={isManualOverride ? manualCashInput : cashAmount > 0 ? cashAmount.toString() : ''}
          onChange={(e) => onChangeCashAmount(e.target.value)}
          className="w-full px-3.5 py-2.5 text-base font-semibold text-right tabular-nums text-slate-900 dark:text-white bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
        />
        {cashAmount > 0 && (
          <div className="text-xs text-slate-500 dark:text-slate-400 mt-1 text-right tabular-nums">
            {formatRupiah(cashAmount)}
          </div>
        )}

        {excessToDeposit > 0 && (
          <div className="mt-2.5 p-3 rounded-lg bg-blue-50 dark:bg-blue-950/40 border border-blue-200 dark:border-blue-900 flex items-start gap-2 text-xs text-blue-800 dark:text-blue-200">
            <Info className="w-4 h-4 flex-shrink-0 mt-0.5" aria-hidden="true" />
            <span>
              Kelebihan bayar sebesar <strong className="tabular-nums">{formatRupiah(excessToDeposit)}</strong>{' '}
              akan otomatis disimpan sebagai <strong>Deposit Customer</strong>.
            </span>
          </div>
        )}
      </div>

      {/* Tanggal & Metode Pembayaran */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <div>
          <label
            htmlFor="payment-date"
            className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
          >
            Tanggal Pembayaran <span className="text-rose-500">*</span>
          </label>
          <input
            id="payment-date"
            type="date"
            required
            value={paymentDate}
            onChange={(e) => onChangeDate(e.target.value)}
            className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500 tabular-nums"
          />
        </div>

        {showCashMethod && (
          <div>
            <label
              htmlFor="payment-method"
              className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
            >
              Metode Pembayaran <span className="text-rose-500">*</span>
            </label>
            <select
              id="payment-method"
              value={paymentMethod}
              onChange={(e) => onChangeMethod(e.target.value as PaymentMethod)}
              className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
            >
              <option value="BANK_TRANSFER">Transfer Bank</option>
              <option value="CASH">Tunai / Kas</option>
              <option value="GIRO">Cek / Giro</option>
              <option value="OTHER">Lainnya</option>
            </select>
          </div>
        )}
      </div>
    </section>
  );
};
