import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { AlertCircle, ArrowLeft } from 'lucide-react';
import { paymentApi } from '../api/paymentApi';
import { customerApi } from '../api/customerApi';
import { invoiceApi } from '../api/invoiceApi';
import type { Customer } from '../types/customer';
import type { Invoice } from '../types/invoice';
import type { PaymentMethod } from '../types/payment';
import { useAuth } from '../context/AuthContext';
import {
  autoDistributeFifo,
  computePaymentSummary,
  roundCurrency,
  toSen,
  type AllocationDraft,
} from '../features/payments/paymentCalculations';
import { CustomerStepCard } from '../features/payments/components/CustomerStepCard';
import { InvoiceSelectionCard } from '../features/payments/components/InvoiceSelectionCard';
import { PaymentSourceCard } from '../features/payments/components/PaymentSourceCard';
import { OptionalDetailsAccordion } from '../features/payments/components/OptionalDetailsAccordion';
import { StickyPaymentBar } from '../features/payments/components/StickyPaymentBar';
import { PaymentConfirmModal } from '../features/payments/components/PaymentConfirmModal';

export const PaymentFormPage: React.FC = () => {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const targetInvoiceId = searchParams.get('invoiceId') ? Number(searchParams.get('invoiceId')) : null;
  const targetCustomerId = searchParams.get('customerId') ? Number(searchParams.get('customerId')) : null;

  const { user } = useAuth();
  const isOperator = user?.role === 'OPERATOR';

  const [customers, setCustomers] = useState<Customer[]>([]);
  const [selectedCustomerId, setSelectedCustomerId] = useState<number | ''>('');
  const [targetInvoice, setTargetInvoice] = useState<Invoice | null>(null);
  const [targetApplied, setTargetApplied] = useState<boolean>(false);

  const [invoices, setInvoices] = useState<Invoice[]>([]);
  const [loadingInvoices, setLoadingInvoices] = useState(false);
  const [allocations, setAllocations] = useState<Record<number, AllocationDraft>>({});

  const [useDeposit, setUseDeposit] = useState(false);
  const [manualCashInput, setManualCashInput] = useState<string | null>(null);
  const [paymentDate, setPaymentDate] = useState(new Date().toISOString().split('T')[0]);
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('BANK_TRANSFER');

  const [isOptionalOpen, setIsOptionalOpen] = useState(false);
  const [destinationAccount, setDestinationAccount] = useState(
    'Bank Mandiri 142-00-1234567-8 a.n. CV. ANDARA'
  );
  const [reference, setReference] = useState('');
  const [notes, setNotes] = useState('');

  const [showConfirmModal, setShowConfirmModal] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    customerApi
      .getActiveCustomers()
      .then(setCustomers)
      .catch((err) => console.error('Gagal memuat customer:', err));
  }, []);

  useEffect(() => {
    if (targetInvoiceId) {
      invoiceApi
        .getInvoiceById(targetInvoiceId)
        .then((inv) => {
          setTargetInvoice(inv);
          if (inv.customerId) {
            setSelectedCustomerId(inv.customerId);
          }
          setReference(inv.number);
          setNotes(`Pelunasan Faktur ${inv.number}`);
        })
        .catch((err) => console.error('Gagal memuat rincian faktur target:', err));
    } else if (targetCustomerId) {
      setSelectedCustomerId(targetCustomerId);
    }
  }, [targetInvoiceId, targetCustomerId]);

  useEffect(() => {
    if (!selectedCustomerId) {
      setInvoices([]);
      setAllocations({});
      setUseDeposit(false);
      setManualCashInput(null);
      return;
    }

    const cust = customers.find((c) => c.id === Number(selectedCustomerId));
    if (!cust || cust.depositBalance <= 0) {
      setUseDeposit(false);
    }

    let cancelled = false;
    setLoadingInvoices(true);
    invoiceApi
      .getInvoiceList({
        customerId: Number(selectedCustomerId),
        status: 'ISSUED',
        page: 0,
        size: 50,
      })
      .then((res) => {
        if (cancelled) return;
        const unsettled = res.content
          .filter((inv) => inv.paymentStatus !== 'PAID' && inv.outstanding > 0)
          .sort((a, b) => new Date(a.date).getTime() - new Date(b.date).getTime() || a.id - b.id);

        setInvoices(unsettled);

        const initialMap: Record<number, AllocationDraft> = {};
        unsettled.forEach((inv) => {
          initialMap[inv.id] = { amount: 0, discountAmount: 0, notes: '' };
        });

        if (targetInvoiceId && !targetApplied) {
          const found = unsettled.find((inv) => inv.id === targetInvoiceId);
          if (found) {
            initialMap[found.id] = {
              amount: found.outstanding,
              discountAmount: 0,
              notes: `Pelunasan Faktur ${found.number}`,
            };
            setTargetApplied(true);
          }
        }
        setAllocations(initialMap);
      })
      .catch((err) => console.error('Gagal memuat invoice customer:', err))
      .finally(() => {
        if (!cancelled) setLoadingInvoices(false);
      });

    return () => {
      cancelled = true;
    };
  }, [selectedCustomerId, customers]);

  const currentCustomer = useMemo(
    () => customers.find((c) => c.id === Number(selectedCustomerId)),
    [customers, selectedCustomerId]
  );

  const visibleInvoices = useMemo(() => {
    if (targetInvoice) {
      const matched = invoices.filter((inv) => inv.id === targetInvoice.id);
      if (matched.length > 0) return matched;
    }
    return invoices;
  }, [invoices, targetInvoice]);

  const summary = useMemo(() => {
    const manualCashNum =
      manualCashInput !== null ? Math.max(0, parseFloat(manualCashInput) || 0) : null;
    return computePaymentSummary({
      invoices,
      allocations,
      useDeposit,
      depositBalance: currentCustomer?.depositBalance || 0,
      manualCashAmount: manualCashNum,
    });
  }, [invoices, allocations, useDeposit, currentCustomer, manualCashInput]);

  const selectedInvoiceCount = useMemo(
    () =>
      invoices.filter((inv) => {
        const a = allocations[inv.id];
        return a && (a.amount > 0 || a.discountAmount > 0);
      }).length,
    [invoices, allocations]
  );

  const handleSelectCustomer = (customerId: number | '') => {
    setTargetInvoice(null);
    setManualCashInput(null);
    setUseDeposit(false);
    setErrorMessage(null);
    setSelectedCustomerId(customerId);
  };

  const handleToggleInvoice = (invoice: Invoice) => {
    setAllocations((prev) => {
      const cur = prev[invoice.id] || { amount: 0, discountAmount: 0, notes: '' };
      const isChecked = cur.amount > 0 || cur.discountAmount > 0;
      return {
        ...prev,
        [invoice.id]: isChecked
          ? { amount: 0, discountAmount: 0, notes: cur.notes }
          : { amount: invoice.outstanding, discountAmount: 0, notes: cur.notes },
      };
    });
  };

  const handleChangeAmount = (invoice: Invoice, rawValue: string) => {
    const parsed = Math.max(0, parseFloat(rawValue) || 0);
    setAllocations((prev) => {
      const cur = prev[invoice.id] || { amount: 0, discountAmount: 0, notes: '' };
      let nextDisc = cur.discountAmount;
      if (toSen(parsed) >= toSen(invoice.outstanding)) {
        nextDisc = 0;
      } else if (nextDisc > 0) {
        const maxDisc = roundCurrency(Math.max(0, invoice.outstanding - parsed));
        if (toSen(nextDisc) > toSen(maxDisc)) {
          nextDisc = maxDisc;
        }
      }
      return {
        ...prev,
        [invoice.id]: { ...cur, amount: parsed, discountAmount: nextDisc },
      };
    });
  };

  const handleChangeDiscount = (invoice: Invoice, rawValue: string) => {
    const parsed = Math.max(0, parseFloat(rawValue) || 0);
    setAllocations((prev) => {
      const cur = prev[invoice.id] || { amount: 0, discountAmount: 0, notes: '' };
      return {
        ...prev,
        [invoice.id]: { ...cur, discountAmount: parsed },
      };
    });
  };

  const handleSelectAllInvoices = () => {
    setAllocations((prev) => {
      const next = { ...prev };
      visibleInvoices.forEach((inv) => {
        next[inv.id] = {
          amount: inv.outstanding,
          discountAmount: 0,
          notes: prev[inv.id]?.notes || '',
        };
      });
      return next;
    });
  };

  const handleClearAllInvoices = () => {
    setAllocations((prev) => {
      const next = { ...prev };
      invoices.forEach((inv) => {
        next[inv.id] = { amount: 0, discountAmount: 0, notes: prev[inv.id]?.notes || '' };
      });
      return next;
    });
  };

  const handleAutoFixUnderpayment = () => {
    const redistributed = autoDistributeFifo(invoices, summary.totalPayment);
    setAllocations((prev) => {
      const next: Record<number, AllocationDraft> = {};
      invoices.forEach((inv) => {
        next[inv.id] = {
          ...(redistributed[inv.id] || { amount: 0, discountAmount: 0, notes: '' }),
          notes: prev[inv.id]?.notes || '',
        };
      });
      return next;
    });
  };

  const handleOpenConfirm = () => {
    if (!selectedCustomerId) {
      setErrorMessage('Pilih customer terlebih dahulu.');
      return;
    }
    if (summary.totalPayment <= 0) {
      setErrorMessage('Pilih minimal satu faktur atau masukkan nominal pembayaran.');
      return;
    }
    if (summary.validationError) {
      setErrorMessage(summary.validationError);
      return;
    }
    setErrorMessage(null);
    setShowConfirmModal(true);
  };

  const handleFinalSubmit = async () => {
    const allocationItems = Object.entries(allocations)
      .map(([invoiceId, data]) => ({
        invoiceId: Number(invoiceId),
        amount: data.amount || 0,
        discountAmount: data.discountAmount || 0,
        notes: data.notes?.trim() || undefined,
      }))
      .filter((item) => item.amount > 0 || (item.discountAmount || 0) > 0);

    setIsSubmitting(true);
    setErrorMessage(null);

    try {
      const usesCash = summary.cashAmount > 0;
      const created = await paymentApi.createPayment({
        customerId: Number(selectedCustomerId),
        paymentDate,
        amount: summary.totalPayment,
        cashAmount: summary.cashAmount,
        depositAmount: summary.depositAmount,
        paymentMethod: usesCash ? paymentMethod : 'DEPOSIT',
        destinationAccount: usesCash
          ? destinationAccount.trim() || undefined
          : 'Saldo Deposit Customer',
        reference: reference.trim() || undefined,
        notes: notes.trim() || undefined,
        allocations: allocationItems,
      });

      setShowConfirmModal(false);
      navigate(`/pembayaran/${created.id}`);
    } catch (err: any) {
      console.error('Gagal mencatat pembayaran:', err);
      setErrorMessage(err.response?.data?.message || 'Gagal menyimpan transaksi pembayaran');
      setIsSubmitting(false);
      setShowConfirmModal(false);
    }
  };

  if (!isOperator) {
    return (
      <div className="max-w-xl mx-auto bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-8 text-center space-y-4">
        <div className="w-12 h-12 bg-rose-50 dark:bg-rose-950/50 text-rose-600 dark:text-rose-400 rounded-xl mx-auto flex items-center justify-center border border-rose-200 dark:border-rose-900">
          <AlertCircle className="w-6 h-6" />
        </div>
        <h2 className="text-lg font-semibold text-slate-900 dark:text-white">
          Akses Ditolak (403 Forbidden)
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-400">
          Hak akses pencatatan transaksi pembayaran dan alokasi finansial dibatasi hanya untuk role{' '}
          <strong className="text-slate-900 dark:text-white">OPERATOR</strong>.
        </p>
        <button
          type="button"
          onClick={() => navigate('/pembayaran')}
          className="px-4 py-2 bg-white dark:bg-slate-800 hover:bg-slate-50 dark:hover:bg-slate-700 border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 text-sm font-medium rounded-lg transition-colors"
        >
          Kembali ke Daftar Pembayaran
        </button>
      </div>
    );
  }

  return (
    <div className="max-w-3xl mx-auto space-y-5 pb-28">
      {/* Header */}
      <div className="flex items-center gap-3">
        <button
          type="button"
          onClick={() => navigate(-1)}
          aria-label="Kembali"
          className="p-2 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
        >
          <ArrowLeft className="w-4 h-4" />
        </button>
        <div>
          <h1 className="text-xl font-semibold text-slate-900 dark:text-white">
            Catat Pembayaran Baru
          </h1>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Pilih customer, centang faktur yang dibayar, lalu periksa nominal sebelum menyimpan.
          </p>
        </div>
      </div>

      {errorMessage && (
        <div
          role="alert"
          className="p-3.5 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-900 flex items-start gap-2.5 text-sm text-rose-700 dark:text-rose-300"
        >
          <AlertCircle className="w-4 h-4 flex-shrink-0 mt-0.5" aria-hidden="true" />
          <span>{errorMessage}</span>
        </div>
      )}

      {/* Alur Linear 1 Kolom */}
      <CustomerStepCard
        customers={customers}
        selectedCustomerId={selectedCustomerId}
        onSelectCustomer={handleSelectCustomer}
        currentCustomer={currentCustomer}
        targetInvoice={targetInvoice}
        onShowAllInvoices={() => setTargetInvoice(null)}
      />

      <InvoiceSelectionCard
        invoices={visibleInvoices}
        loading={loadingInvoices}
        selectedCustomerId={selectedCustomerId}
        allocations={allocations}
        onToggleInvoice={handleToggleInvoice}
        onChangeAmount={handleChangeAmount}
        onChangeDiscount={handleChangeDiscount}
        onSelectAll={handleSelectAllInvoices}
        onClearAll={handleClearAllInvoices}
      />

      <PaymentSourceCard
        depositBalance={currentCustomer?.depositBalance || 0}
        useDeposit={useDeposit}
        onToggleDeposit={() => setUseDeposit((prev) => !prev)}
        cashAmount={summary.cashAmount}
        depositAmount={summary.depositAmount}
        isManualOverride={manualCashInput !== null}
        manualCashInput={manualCashInput ?? ''}
        onChangeCashAmount={(val) => setManualCashInput(val)}
        onResetAutoCash={() => setManualCashInput(null)}
        excessToDeposit={summary.excessToDeposit}
        paymentDate={paymentDate}
        onChangeDate={setPaymentDate}
        paymentMethod={paymentMethod}
        onChangeMethod={setPaymentMethod}
      />

      <OptionalDetailsAccordion
        isOpen={isOptionalOpen}
        onToggleOpen={() => setIsOptionalOpen((prev) => !prev)}
        showDestinationAccount={summary.cashAmount > 0 || manualCashInput !== null}
        destinationAccount={destinationAccount}
        onChangeDestinationAccount={setDestinationAccount}
        reference={reference}
        onChangeReference={setReference}
        notes={notes}
        onChangeNotes={setNotes}
      />

      <StickyPaymentBar
        summary={summary}
        selectedInvoiceCount={selectedInvoiceCount}
        hasCustomer={Boolean(selectedCustomerId)}
        onCancel={() => navigate(-1)}
        onSubmitClick={handleOpenConfirm}
        onAutoFixUnderpayment={handleAutoFixUnderpayment}
        isSubmitting={isSubmitting}
      />

      <PaymentConfirmModal
        isOpen={showConfirmModal}
        onClose={() => setShowConfirmModal(false)}
        onConfirm={handleFinalSubmit}
        isSubmitting={isSubmitting}
        customerName={currentCustomer ? `${currentCustomer.code} - ${currentCustomer.name}` : '-'}
        paymentDate={paymentDate}
        paymentMethod={paymentMethod}
        destinationAccount={destinationAccount}
        reference={reference}
        summary={summary}
        invoices={invoices}
        allocations={allocations}
      />
    </div>
  );
};
