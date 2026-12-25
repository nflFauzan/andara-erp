import React from 'react';
import { Wallet } from 'lucide-react';
import type { Customer } from '../../../types/customer';
import type { Invoice } from '../../../types/invoice';
import { formatRupiah } from '../paymentCalculations';

interface CustomerStepCardProps {
  customers: Customer[];
  selectedCustomerId: number | '';
  onSelectCustomer: (customerId: number | '') => void;
  currentCustomer?: Customer;
  targetInvoice: Invoice | null;
  onShowAllInvoices: () => void;
}

export const CustomerStepCard: React.FC<CustomerStepCardProps> = ({
  customers,
  selectedCustomerId,
  onSelectCustomer,
  currentCustomer,
  targetInvoice,
  onShowAllInvoices,
}) => {
  return (
    <section
      aria-labelledby="heading-customer"
      className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-5 space-y-4"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="heading-customer" className="text-sm font-semibold text-slate-900 dark:text-white">
          Customer
        </h2>
        {currentCustomer && currentCustomer.depositBalance > 0 && (
          <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium bg-amber-50 dark:bg-amber-950/50 text-amber-800 dark:text-amber-300 border border-amber-200 dark:border-amber-800 tabular-nums">
            <Wallet className="w-3.5 h-3.5" aria-hidden="true" />
            Saldo Deposit: {formatRupiah(currentCustomer.depositBalance)}
          </span>
        )}
      </div>

      <div>
        <label
          htmlFor="payment-customer"
          className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
        >
          Pilih Customer yang Membayar <span className="text-rose-500">*</span>
        </label>
        <select
          id="payment-customer"
          required
          value={selectedCustomerId}
          onChange={(e) => onSelectCustomer(e.target.value ? Number(e.target.value) : '')}
          className="w-full px-3 py-2.5 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
        >
          <option value="">-- Pilih Customer --</option>
          {customers.map((c) => (
            <option key={c.id} value={c.id}>
              {c.code} - {c.name}
              {c.depositBalance > 0 ? ` (Deposit: ${formatRupiah(c.depositBalance)})` : ''}
            </option>
          ))}
        </select>
      </div>

      {targetInvoice && (
        <div className="px-3.5 py-2.5 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 rounded-lg flex flex-wrap items-center justify-between gap-2 text-xs">
          <span className="text-slate-600 dark:text-slate-300">
            Fokus pada faktur{' '}
            <span className="font-mono font-semibold text-slate-900 dark:text-white">
              {targetInvoice.number}
            </span>
          </span>
          <button
            type="button"
            onClick={onShowAllInvoices}
            className="font-medium text-blue-600 dark:text-blue-400 hover:underline"
          >
            Tampilkan semua faktur
          </button>
        </div>
      )}
    </section>
  );
};
