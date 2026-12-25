import React from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';

interface OptionalDetailsAccordionProps {
  isOpen: boolean;
  onToggleOpen: () => void;
  showDestinationAccount: boolean;
  destinationAccount: string;
  onChangeDestinationAccount: (val: string) => void;
  reference: string;
  onChangeReference: (val: string) => void;
  notes: string;
  onChangeNotes: (val: string) => void;
}

export const OptionalDetailsAccordion: React.FC<OptionalDetailsAccordionProps> = ({
  isOpen,
  onToggleOpen,
  showDestinationAccount,
  destinationAccount,
  onChangeDestinationAccount,
  reference,
  onChangeReference,
  notes,
  onChangeNotes,
}) => {
  return (
    <section className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl overflow-hidden">
      <button
        type="button"
        aria-expanded={isOpen}
        onClick={onToggleOpen}
        className="w-full px-5 py-3.5 flex items-center justify-between text-left hover:bg-slate-50 dark:hover:bg-slate-800/50 transition-colors"
      >
        <div>
          <span className="text-sm font-semibold text-slate-900 dark:text-white block">
            Detail Tambahan (Opsional)
          </span>
          <span className="text-xs text-slate-500 dark:text-slate-400">
            Rekening tujuan, nomor referensi transfer, dan catatan
          </span>
        </div>
        {isOpen ? (
          <ChevronUp className="w-4 h-4 text-slate-500" aria-hidden="true" />
        ) : (
          <ChevronDown className="w-4 h-4 text-slate-500" aria-hidden="true" />
        )}
      </button>

      {isOpen && (
        <div className="px-5 pb-5 pt-2 border-t border-slate-200 dark:border-slate-800 space-y-4">
          {showDestinationAccount && (
            <div>
              <label
                htmlFor="payment-destination"
                className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
              >
                Rekening Tujuan / Kas Masuk
              </label>
              <input
                id="payment-destination"
                type="text"
                value={destinationAccount}
                onChange={(e) => onChangeDestinationAccount(e.target.value)}
                placeholder="Contoh: Bank Mandiri 142-00-1234567-8"
                className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
              />
            </div>
          )}

          <div>
            <label
              htmlFor="payment-reference"
              className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
            >
              No. Referensi / Bukti Transfer
            </label>
            <input
              id="payment-reference"
              type="text"
              value={reference}
              onChange={(e) => onChangeReference(e.target.value)}
              placeholder="Contoh: TRF-20261225-001"
              className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
            />
          </div>

          <div>
            <label
              htmlFor="payment-notes"
              className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
            >
              Catatan
            </label>
            <textarea
              id="payment-notes"
              rows={2}
              value={notes}
              onChange={(e) => onChangeNotes(e.target.value)}
              placeholder="Catatan tambahan jika diperlukan..."
              className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500 resize-none"
            />
          </div>
        </div>
      )}
    </section>
  );
};
