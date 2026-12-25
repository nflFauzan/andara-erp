import React, { useState } from 'react';
import { Check, FileText, Tag } from 'lucide-react';
import type { Invoice } from '../../../types/invoice';
import { formatRupiah, toSen, type AllocationDraft } from '../paymentCalculations';

interface InvoiceSelectionCardProps {
  invoices: Invoice[];
  loading: boolean;
  selectedCustomerId: number | '';
  allocations: Record<number, AllocationDraft>;
  onToggleInvoice: (invoice: Invoice) => void;
  onChangeAmount: (invoice: Invoice, rawValue: string) => void;
  onChangeDiscount: (invoice: Invoice, rawValue: string) => void;
  onSelectAll: () => void;
  onClearAll: () => void;
}

export const InvoiceSelectionCard: React.FC<InvoiceSelectionCardProps> = ({
  invoices,
  loading,
  selectedCustomerId,
  allocations,
  onToggleInvoice,
  onChangeAmount,
  onChangeDiscount,
  onSelectAll,
  onClearAll,
}) => {
  const [expandedDiscountIds, setExpandedDiscountIds] = useState<Record<number, boolean>>({});

  const selectedCount = invoices.filter((inv) => {
    const a = allocations[inv.id];
    return a && (a.amount > 0 || a.discountAmount > 0);
  }).length;

  const toggleDiscountEditor = (invoice: Invoice) => {
    const isOpen = !!expandedDiscountIds[invoice.id];
    if (isOpen) {
      onChangeDiscount(invoice, '0');
    }
    setExpandedDiscountIds((prev) => ({ ...prev, [invoice.id]: !isOpen }));
  };

  return (
    <section
      aria-labelledby="heading-invoices"
      className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-5 space-y-4"
    >
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 dark:border-slate-800 pb-3">
        <div className="flex items-center gap-2">
          <h2 id="heading-invoices" className="text-sm font-semibold text-slate-900 dark:text-white">
            Faktur yang Dibayar
          </h2>
          {selectedCustomerId && invoices.length > 0 && (
            <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
              ({selectedCount}/{invoices.length} dipilih)
            </span>
          )}
        </div>

        {selectedCustomerId && invoices.length > 0 && (
          <div className="flex items-center gap-3 text-xs">
            <button
              type="button"
              onClick={onSelectAll}
              className="font-medium text-blue-600 dark:text-blue-400 hover:underline"
            >
              Pilih semua
            </button>
            <span className="text-slate-300 dark:text-slate-700" aria-hidden="true">
              ·
            </span>
            <button
              type="button"
              onClick={onClearAll}
              className="font-medium text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white hover:underline"
            >
              Kosongkan
            </button>
          </div>
        )}
      </div>

      {!selectedCustomerId ? (
        <div className="py-8 text-center text-sm text-slate-500 dark:text-slate-400">
          Pilih customer di atas untuk melihat daftar faktur yang belum lunas.
        </div>
      ) : loading ? (
        <div className="py-8 text-center text-sm text-slate-500 dark:text-slate-400">
          Memuat daftar faktur...
        </div>
      ) : invoices.length === 0 ? (
        <div className="py-8 text-center space-y-1.5">
          <FileText className="w-8 h-8 text-slate-300 dark:text-slate-700 mx-auto" aria-hidden="true" />
          <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
            Tidak ada faktur belum lunas
          </p>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Jika tetap mencatat uang masuk, nominal akan disimpan sebagai Deposit Customer.
          </p>
        </div>
      ) : (
        <div className="divide-y divide-slate-200 dark:divide-slate-800 border border-slate-200 dark:border-slate-800 rounded-lg overflow-hidden">
          {invoices.map((inv) => {
            const draft = allocations[inv.id] || { amount: 0, discountAmount: 0, notes: '' };
            const isChecked = draft.amount > 0 || draft.discountAmount > 0;
            const totalRowSettled = draft.amount + draft.discountAmount;
            const isOverRow = toSen(totalRowSettled) > toSen(inv.outstanding);
            const willFullySettle =
              isChecked && !isOverRow && toSen(totalRowSettled) === toSen(inv.outstanding);
            const showDiscount = !!expandedDiscountIds[inv.id] || draft.discountAmount > 0;

            return (
              <div
                key={inv.id}
                className={`p-3.5 sm:p-4 transition-colors ${
                  isChecked
                    ? 'bg-blue-50/40 dark:bg-blue-950/20'
                    : 'bg-white dark:bg-slate-900 hover:bg-slate-50/70 dark:hover:bg-slate-800/40'
                }`}
              >
                <div className="flex flex-col sm:flex-row sm:items-start gap-3">
                  {/* Checkbox + Invoice Info */}
                  <div className="flex items-start gap-3 flex-1 min-w-0">
                    <button
                      type="button"
                      role="checkbox"
                      aria-checked={isChecked}
                      aria-label={`Pilih faktur ${inv.number}`}
                      onClick={() => onToggleInvoice(inv)}
                      className={`mt-0.5 w-5 h-5 rounded flex-shrink-0 flex items-center justify-center border transition-colors ${
                        isChecked
                          ? 'bg-blue-600 border-blue-600 text-white'
                          : 'bg-white dark:bg-slate-900 border-slate-300 dark:border-slate-600 text-transparent hover:border-blue-500'
                      }`}
                    >
                      <Check className="w-3.5 h-3.5" />
                    </button>

                    <div className="min-w-0 flex-1 space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-sm font-semibold text-slate-900 dark:text-white break-all">
                          {inv.number}
                        </span>
                        {isOverRow ? (
                          <span className="px-2 py-0.5 rounded text-[11px] font-medium bg-rose-50 dark:bg-rose-950/60 text-rose-700 dark:text-rose-300 border border-rose-200 dark:border-rose-800">
                            Melebihi tagihan
                          </span>
                        ) : willFullySettle ? (
                          <span className="px-2 py-0.5 rounded text-[11px] font-medium bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300">
                            Akan lunas
                          </span>
                        ) : isChecked ? (
                          <span className="px-2 py-0.5 rounded text-[11px] font-medium bg-amber-50 dark:bg-amber-950/50 text-amber-800 dark:text-amber-300">
                            Bayar sebagian
                          </span>
                        ) : null}
                      </div>

                      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                        <span>Tanggal: {inv.date}</span>
                        <span>·</span>
                        <span>
                          Sisa Tagihan:{' '}
                          <strong className="text-slate-800 dark:text-slate-200">
                            {formatRupiah(inv.outstanding)}
                          </strong>
                        </span>
                      </div>
                    </div>
                  </div>

                  {/* Amount Input (only active when checked or user types) */}
                  <div className="sm:w-56 space-y-1.5 pl-8 sm:pl-0">
                    <div className="flex items-center gap-1.5">
                      <label htmlFor={`alloc-${inv.id}`} className="sr-only">
                        Nominal bayar untuk {inv.number}
                      </label>
                      <input
                        id={`alloc-${inv.id}`}
                        type="number"
                        min="0"
                        step="1000"
                        placeholder="0"
                        value={draft.amount > 0 ? draft.amount : ''}
                        onChange={(e) => onChangeAmount(inv, e.target.value)}
                        className={`w-full px-3 py-1.5 text-sm font-semibold text-right tabular-nums rounded-lg border focus:outline-none focus:ring-2 focus:ring-blue-500/20 ${
                          isOverRow
                            ? 'border-rose-400 bg-rose-50/40 dark:bg-rose-950/30 text-rose-700 dark:text-rose-300'
                            : 'border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-900 dark:text-white focus:border-blue-500'
                        }`}
                      />
                      {(!isChecked || toSen(totalRowSettled) < toSen(inv.outstanding)) && (
                        <button
                          type="button"
                          onClick={() => onChangeAmount(inv, inv.outstanding.toString())}
                          className="px-2.5 py-1.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap"
                        >
                          Penuh
                        </button>
                      )}
                    </div>

                    {isChecked && (
                      <div className="flex justify-end">
                        <button
                          type="button"
                          onClick={() => toggleDiscountEditor(inv)}
                          className="inline-flex items-center gap-1 text-[11px] font-medium text-slate-500 dark:text-slate-400 hover:text-teal-700 dark:hover:text-teal-400"
                        >
                          <Tag className="w-3 h-3" aria-hidden="true" />
                          {showDiscount ? 'Hapus potongan' : '+ Tambah potongan'}
                        </button>
                      </div>
                    )}

                    {showDiscount && (
                      <div className="pt-1 space-y-1">
                        <label
                          htmlFor={`disc-${inv.id}`}
                          className="block text-[11px] font-medium text-teal-700 dark:text-teal-400"
                        >
                          Potongan / Diikhlaskan (Rp)
                        </label>
                        <input
                          id={`disc-${inv.id}`}
                          type="number"
                          min="0"
                          step="1000"
                          placeholder="0"
                          value={draft.discountAmount > 0 ? draft.discountAmount : ''}
                          onChange={(e) => onChangeDiscount(inv, e.target.value)}
                          className="w-full px-3 py-1.5 text-xs font-medium text-right tabular-nums rounded-lg border border-teal-300 dark:border-teal-800 bg-teal-50/40 dark:bg-teal-950/20 text-slate-900 dark:text-white focus:outline-none focus:ring-2 focus:ring-teal-500/20"
                        />
                      </div>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
};
