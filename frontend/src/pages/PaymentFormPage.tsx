import React, { useState, useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft,
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  X,
  Check,
  Info
} from 'lucide-react';
import { paymentApi } from '../api/paymentApi';
import { customerApi } from '../api/customerApi';
import { invoiceApi } from '../api/invoiceApi';
import { Customer } from '../types/customer';
import { Invoice } from '../types/invoice';
import { PaymentMethod } from '../types/payment';
import { useAuth } from '../context/AuthContext';

export const PaymentFormPage: React.FC = () => {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const targetInvoiceId = searchParams.get('invoiceId') ? Number(searchParams.get('invoiceId')) : null;
  const targetCustomerId = searchParams.get('customerId') ? Number(searchParams.get('customerId')) : null;
  const [targetInvoice, setTargetInvoice] = useState<Invoice | null>(null);
  const [targetApplied, setTargetApplied] = useState<boolean>(false);

  const { user } = useAuth();
  const isOperator = user?.role === 'OPERATOR';

  const [customers, setCustomers] = useState<Customer[]>([]);
  const [selectedCustomerId, setSelectedCustomerId] = useState<number | ''>('');

  // Sumber Dana: Keduanya bisa dipilih sekaligus (Kombinasi Kas/Bank + Potong Deposit)!
  const [useExternal, setUseExternal] = useState<boolean>(true);
  const [useDeposit, setUseDeposit] = useState<boolean>(false);

  const [paymentDate, setPaymentDate] = useState(new Date().toISOString().split('T')[0]);

  // Nominal Inputs
  const [cashAmount, setCashAmount] = useState<string>('');
  const [depositAmount, setDepositAmount] = useState<string>('');
  const [totalAmountInput, setTotalAmountInput] = useState<string>('');

  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('BANK_TRANSFER');
  const [destinationAccount, setDestinationAccount] = useState('Bank Mandiri 142-00-1234567-8 a.n. CV. ANDARA');
  const [reference, setReference] = useState('');
  const [notes, setNotes] = useState('');

  // Billable Invoices for Selected Customer
  const [invoices, setInvoices] = useState<Invoice[]>([]);
  const [loadingInvoices, setLoadingInvoices] = useState(false);
  const [allocations, setAllocations] = useState<
    Record<number, { amount: string; discountAmount: string; showDiscount: boolean; notes: string }>
  >({});

  // Auto-allocation mode (True by default, auto-distributes FIFO when amount changes)
  const [autoAllocMode, setAutoAllocMode] = useState<boolean>(true);

  // Confirmation Modal state
  const [showConfirmModal, setShowConfirmModal] = useState<boolean>(false);

  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    loadCustomers();
  }, []);

  useEffect(() => {
    if (targetInvoiceId) {
      invoiceApi.getInvoiceById(targetInvoiceId)
        .then((inv) => {
          setTargetInvoice(inv);
          if (inv.customerId) {
            setSelectedCustomerId(inv.customerId);
          }
          if (inv.outstanding > 0) {
            setCashAmount(inv.outstanding.toString());
            setTotalAmountInput(inv.outstanding.toString());
          }
          setReference(inv.number);
          setNotes(`Pelunasan Faktur ${inv.number}`);
        })
        .catch((err) => {
          console.error('Gagal memuat rincian faktur target:', err);
        });
    } else if (targetCustomerId) {
      setSelectedCustomerId(targetCustomerId);
    }
  }, [targetInvoiceId, targetCustomerId]);

  useEffect(() => {
    if (selectedCustomerId) {
      loadCustomerInvoices(Number(selectedCustomerId));
      const cust = customers.find((c) => c.id === Number(selectedCustomerId));
      if (!cust || cust.depositBalance <= 0) {
        setUseDeposit(false);
        setDepositAmount('');
        setUseExternal(true);
      }
    } else {
      setInvoices([]);
      setAllocations({});
      setUseDeposit(false);
      setDepositAmount('');
      setUseExternal(true);
      setCashAmount('');
      setTotalAmountInput('');
    }
  }, [selectedCustomerId, customers]);

  const loadCustomers = async () => {
    try {
      const data = await customerApi.getActiveCustomers();
      setCustomers(data);
    } catch (err) {
      console.error('Gagal memuat customer:', err);
    }
  };

  const loadCustomerInvoices = async (customerId: number) => {
    setLoadingInvoices(true);
    try {
      const res = await invoiceApi.getInvoiceList({
        customerId,
        status: 'ISSUED',
        page: 0,
        size: 50,
      });

      // Filter only unpaid or partial invoices and sort by date ascending (oldest first - FIFO)
      const unSettled = res.content
        .filter((inv) => inv.paymentStatus !== 'PAID' && inv.outstanding > 0)
        .sort((a, b) => new Date(a.date).getTime() - new Date(b.date).getTime() || a.id - b.id);

      setInvoices(unSettled);

      const initialMap: Record<number, { amount: string; discountAmount: string; showDiscount: boolean; notes: string }> = {};
      unSettled.forEach((inv) => {
        initialMap[inv.id] = { amount: '', discountAmount: '', showDiscount: false, notes: '' };
      });

      if (targetInvoiceId && !targetApplied) {
        const found = unSettled.find((inv) => inv.id === targetInvoiceId);
        if (found) {
          initialMap[targetInvoiceId] = {
            amount: found.outstanding.toString(),
            discountAmount: '',
            showDiscount: false,
            notes: `Pelunasan Faktur ${found.number}`,
          };
          setAutoAllocMode(false);
          setTargetApplied(true);
        } else {
          setAutoAllocMode(true);
        }
      } else if (!targetApplied) {
        setAutoAllocMode(true);
      }

      setAllocations(initialMap);
    } catch (err) {
      console.error('Gagal memuat invoice customer:', err);
    } finally {
      setLoadingInvoices(false);
    }
  };

  // Integer-sen helpers to avoid IEEE 754 float drift on currency comparisons
  const toSen = (val: number) => Math.round(val * 100);
  const roundCurrency = (val: number) => Math.round(val * 100) / 100;

  // Calculations
  const currentCustomer = customers.find((c) => c.id === Number(selectedCustomerId));
  const cashNum = useExternal ? (parseFloat(cashAmount) || 0) : 0;
  const depositNum = useDeposit ? (parseFloat(depositAmount) || 0) : 0;
  const totalPaymentNum = roundCurrency(cashNum + depositNum);

  const totalAllocatedNum = roundCurrency(
    Object.values(allocations).reduce((acc, curr) => {
      return acc + (parseFloat(curr.amount) || 0);
    }, 0)
  );
  const totalDiscountNum = roundCurrency(
    Object.values(allocations).reduce((acc, curr) => {
      return acc + (parseFloat(curr.discountAmount) || 0);
    }, 0)
  );
  const totalSettledNum = roundCurrency(totalAllocatedNum + totalDiscountNum);
  const excessNum = roundCurrency(Math.max(0, totalPaymentNum - totalAllocatedNum));
  const isOverAllocated = toSen(totalAllocatedNum) > toSen(totalPaymentNum);
  const hasOverSettledInvoice = invoices.some((inv) => {
    const a = allocations[inv.id];
    if (!a) return false;
    const allocVal = parseFloat(a.amount) || 0;
    const discVal = parseFloat(a.discountAmount) || 0;
    return toSen(allocVal + discVal) > toSen(inv.outstanding);
  });

  // Toggle External Kas/Bank
  const handleToggleExternal = () => {
    if (useExternal && !useDeposit) {
      // Cannot disable both
      return;
    }
    const nextVal = !useExternal;
    setUseExternal(nextVal);
    if (!nextVal) {
      setCashAmount('');
      setTotalAmountInput(depositNum > 0 ? depositNum.toString() : '');
    } else {
      const curTotal = parseFloat(totalAmountInput) || 0;
      if (curTotal > depositNum) {
        setCashAmount((curTotal - depositNum).toString());
      }
    }
  };

  // Toggle Saldo Deposit
  const handleToggleDeposit = () => {
    if (!currentCustomer || currentCustomer.depositBalance <= 0) return;
    if (useDeposit && !useExternal) {
      // Cannot disable both
      return;
    }
    const nextVal = !useDeposit;
    setUseDeposit(nextVal);

    if (!nextVal) {
      setDepositAmount('');
      setTotalAmountInput(cashNum > 0 ? cashNum.toString() : '');
    } else {
      // Auto-suggest usable deposit
      const maxDep = currentCustomer.depositBalance;
      const totalNeeded = totalAllocatedNum > 0 ? totalAllocatedNum : invoices.reduce((s, i) => s + i.outstanding, 0);
      const depToUse = Math.min(maxDep, totalNeeded > 0 ? totalNeeded : maxDep);
      setDepositAmount(depToUse.toString());

      if (useExternal) {
        if (totalNeeded > depToUse) {
          setCashAmount((totalNeeded - depToUse).toString());
          setTotalAmountInput(totalNeeded.toString());
        } else {
          setTotalAmountInput((cashNum + depToUse).toString());
        }
      } else {
        setTotalAmountInput(depToUse.toString());
      }
    }
  };

  // Direct handlers for inputs
  const handleCashAmountChange = (val: string) => {
    setCashAmount(val);
    const newCash = parseFloat(val) || 0;
    const newTotal = newCash + depositNum;
    setTotalAmountInput(newTotal > 0 ? newTotal.toString() : '');
  };

  const handleDepositAmountChange = (val: string) => {
    setDepositAmount(val);
    const newDep = parseFloat(val) || 0;
    const newTotal = cashNum + newDep;
    setTotalAmountInput(newTotal > 0 ? newTotal.toString() : '');
  };

  const handleTotalAmountChange = (val: string) => {
    setTotalAmountInput(val);
    const newTotal = parseFloat(val) || 0;

    if (useExternal && useDeposit) {
      const maxDep = currentCustomer?.depositBalance || 0;
      const curDep = parseFloat(depositAmount) || 0;
      const depToUse = Math.min(curDep > 0 ? curDep : maxDep, newTotal, maxDep);
      const cashToUse = Math.max(0, newTotal - depToUse);
      setDepositAmount(depToUse > 0 ? depToUse.toString() : '');
      setCashAmount(cashToUse > 0 ? cashToUse.toString() : '');
    } else if (useExternal) {
      setCashAmount(val);
    } else if (useDeposit) {
      const maxDep = currentCustomer?.depositBalance || 0;
      const depToUse = Math.min(newTotal, maxDep);
      setDepositAmount(depToUse > 0 ? depToUse.toString() : '');
    }
  };

  // Quick Action: Match Total Nominal With All Unpaid Invoices
  const handleMatchWithAllUnpaid = () => {
    const totalUnpaid = invoices.reduce((sum, inv) => sum + inv.outstanding, 0);
    setTotalAmountInput(totalUnpaid.toString());

    if (useExternal && useDeposit) {
      const maxDep = currentCustomer?.depositBalance || 0;
      const depToUse = Math.min(maxDep, totalUnpaid);
      const cashToUse = Math.max(0, totalUnpaid - depToUse);
      setDepositAmount(depToUse > 0 ? depToUse.toString() : '');
      setCashAmount(cashToUse > 0 ? cashToUse.toString() : '');
    } else if (useDeposit) {
      const maxDep = currentCustomer?.depositBalance || 0;
      const depToUse = Math.min(maxDep, totalUnpaid);
      setDepositAmount(depToUse.toString());
    } else {
      setCashAmount(totalUnpaid.toString());
    }
    setAutoAllocMode(true);
  };

  // Quick Action: Maximize Deposit
  const handleUseMaxDeposit = () => {
    if (!currentCustomer || currentCustomer.depositBalance <= 0) return;
    const maxDep = currentCustomer.depositBalance;
    const totalNeeded = totalAllocatedNum > 0 ? totalAllocatedNum : invoices.reduce((sum, inv) => sum + inv.outstanding, 0);
    const depToUse = Math.min(maxDep, totalNeeded > 0 ? totalNeeded : maxDep);
    setDepositAmount(depToUse.toString());

    if (useExternal) {
      if (totalNeeded > depToUse) {
        const cashToUse = Math.max(0, totalNeeded - depToUse);
        setCashAmount(cashToUse > 0 ? cashToUse.toString() : '');
        setTotalAmountInput(totalNeeded.toString());
      } else {
        const curCash = parseFloat(cashAmount) || 0;
        setTotalAmountInput((curCash + depToUse).toString());
      }
    } else {
      setTotalAmountInput(depToUse.toString());
    }
  };

  // Auto-allocate whenever totalPaymentNum changes and autoAllocMode is active
  useEffect(() => {
    if (!autoAllocMode || invoices.length === 0) return;

    let remaining = totalPaymentNum;
    const newAlloc: Record<number, { amount: string; discountAmount: string; showDiscount: boolean; notes: string }> = {};

    for (const inv of invoices) {
      const fill = roundCurrency(Math.min(inv.outstanding, remaining));
      newAlloc[inv.id] = {
        amount: fill > 0 ? fill.toString() : '',
        discountAmount: '',
        showDiscount: false,
        notes: allocations[inv.id]?.notes || '',
      };
      remaining = roundCurrency(Math.max(0, remaining - fill));
    }

    setAllocations(newAlloc);
  }, [totalPaymentNum, invoices, autoAllocMode]);

  // When user edits allocation manually, disable auto-fill mode and clamp any existing write-off
  const handleAllocationChange = (invoiceId: number, val: string) => {
    setAutoAllocMode(false);
    const inv = invoices.find((i) => i.id === invoiceId);
    const newAlloc = Math.max(0, parseFloat(val) || 0);

    setAllocations((prev) => {
      const cur = prev[invoiceId] || { amount: '', discountAmount: '', showDiscount: false, notes: '' };
      const curDisc = parseFloat(cur.discountAmount) || 0;
      let nextDiscStr = cur.discountAmount || '';
      let nextShowDisc = cur.showDiscount;

      if (inv && toSen(newAlloc) >= toSen(inv.outstanding)) {
        nextDiscStr = '';
        nextShowDisc = false;
      } else if (!val && curDisc === 0) {
        nextDiscStr = '';
        nextShowDisc = false;
      } else if (curDisc > 0 && inv) {
        if (!val) {
          nextDiscStr = '';
          nextShowDisc = false;
        } else {
          const maxDisc = roundCurrency(Math.max(0, inv.outstanding - newAlloc));
          const clamped = toSen(curDisc) > toSen(maxDisc) ? maxDisc : curDisc;
          nextDiscStr = toSen(clamped) > 0 ? clamped.toString() : '';
          nextShowDisc = toSen(clamped) > 0;
        }
      }
      return {
        ...prev,
        [invoiceId]: {
          ...cur,
          amount: val,
          discountAmount: nextDiscStr,
          showDiscount: nextShowDisc,
        },
      };
    });
  };

  // Toggle 1-click write-off ("Ikhlaskan sisa") for an invoice
  const handleToggleWriteOffRemainder = (invoice: Invoice) => {
    setAutoAllocMode(false);
    setAllocations((prev) => {
      const cur = prev[invoice.id] || { amount: '', discountAmount: '', showDiscount: false, notes: '' };
      const allocVal = Math.max(0, parseFloat(cur.amount) || 0);
      const curDisc = parseFloat(cur.discountAmount) || 0;
      if (cur.showDiscount || toSen(curDisc) > 0) {
        return {
          ...prev,
          [invoice.id]: { ...cur, discountAmount: '', showDiscount: false },
        };
      }
      const rem = roundCurrency(Math.max(0, invoice.outstanding - allocVal));
      return {
        ...prev,
        [invoice.id]: {
          ...cur,
          discountAmount: toSen(rem) > 0 ? rem.toString() : '',
          showDiscount: toSen(rem) > 0,
        },
      };
    });
  };

  const handleOpenEmptyDiscountEditor = (invoiceId: number) => {
    setAutoAllocMode(false);
    setAllocations((prev) => {
      const cur = prev[invoiceId] || { amount: '', discountAmount: '', showDiscount: false, notes: '' };
      return {
        ...prev,
        [invoiceId]: {
          ...cur,
          showDiscount: true,
        },
      };
    });
  };

  const handleDiscountChange = (invoiceId: number, val: string) => {
    setAutoAllocMode(false);
    setAllocations((prev) => {
      const cur = prev[invoiceId] || { amount: '', discountAmount: '', showDiscount: false, notes: '' };
      return {
        ...prev,
        [invoiceId]: {
          ...cur,
          discountAmount: val,
          showDiscount: true,
        },
      };
    });
  };

  const handleNotesChange = (invoiceId: number, val: string) => {
    setAllocations((prev) => ({
      ...prev,
      [invoiceId]: {
        ...(prev[invoiceId] || { amount: '', discountAmount: '', showDiscount: false, notes: '' }),
        notes: val,
      },
    }));
  };

  // Reset & trigger automatic FIFO allocation
  const handleResetToAuto = () => {
    setAutoAllocMode(true);
    let remaining = totalPaymentNum;
    const newAlloc: Record<number, { amount: string; discountAmount: string; showDiscount: boolean; notes: string }> = {};

    for (const inv of invoices) {
      const fill = roundCurrency(Math.min(inv.outstanding, remaining));
      newAlloc[inv.id] = {
        amount: fill > 0 ? fill.toString() : '',
        discountAmount: '',
        showDiscount: false,
        notes: allocations[inv.id]?.notes || '',
      };
      remaining = roundCurrency(Math.max(0, remaining - fill));
    }

    setAllocations(newAlloc);
  };

  // Clear all allocations (e.g. if user wants full amount to go to Deposit Customer)
  const handleClearAllocations = () => {
    setAutoAllocMode(false);
    const cleared: Record<number, { amount: string; discountAmount: string; showDiscount: boolean; notes: string }> = {};
    invoices.forEach((inv) => {
      cleared[inv.id] = { amount: '', discountAmount: '', showDiscount: false, notes: allocations[inv.id]?.notes || '' };
    });
    setAllocations(cleared);
  };

  // Shortcut: Fill nominal and allocate 100% to this specific invoice
  const handlePayInvoiceFull = (invoice: Invoice) => {
    setAutoAllocMode(false);
    const needed = invoice.outstanding;
    setTotalAmountInput(needed.toString());

    if (useExternal && useDeposit) {
      const maxDep = currentCustomer?.depositBalance || 0;
      const depToUse = Math.min(maxDep, needed);
      const cashToUse = Math.max(0, needed - depToUse);
      setDepositAmount(depToUse > 0 ? depToUse.toString() : '');
      setCashAmount(cashToUse > 0 ? cashToUse.toString() : '');
    } else if (useDeposit) {
      const maxDep = currentCustomer?.depositBalance || 0;
      const depToUse = Math.min(maxDep, needed);
      setDepositAmount(depToUse.toString());
    } else {
      setCashAmount(needed.toString());
    }

    const newMap: Record<number, { amount: string; discountAmount: string; showDiscount: boolean; notes: string }> = {};
    invoices.forEach((inv) => {
      newMap[inv.id] = {
        amount: inv.id === invoice.id ? invoice.outstanding.toString() : '',
        discountAmount: '',
        showDiscount: false,
        notes: allocations[inv.id]?.notes || '',
      };
    });
    setAllocations(newMap);
  };

  const formatCurrency = (val: number) => {
    return new Intl.NumberFormat('id-ID', {
      style: 'currency',
      currency: 'IDR',
      minimumFractionDigits: 0,
      maximumFractionDigits: 0,
    }).format(val);
  };

  // Validation before opening confirmation modal
  const handleOpenConfirmModal = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedCustomerId) {
      setErrorMessage('Pilih customer terlebih dahulu');
      return;
    }
    if (!useExternal && !useDeposit) {
      setErrorMessage('Pilih setidaknya satu sumber dana pembayaran (Kas/Bank atau Saldo Deposit)');
      return;
    }
    if (totalPaymentNum <= 0) {
      setErrorMessage('Total nominal pembayaran harus lebih dari 0');
      return;
    }
    if (isOverAllocated) {
      setErrorMessage('Total alokasi melebihi total nominal pembayaran yang dimasukkan!');
      return;
    }

    if (useDeposit) {
      const depositBalance = currentCustomer?.depositBalance || 0;
      if (toSen(depositNum) > toSen(depositBalance)) {
        setErrorMessage(
          `Nominal potongan deposit (Rp ${depositNum.toLocaleString('id-ID')}) melebihi saldo deposit tersedia (Rp ${depositBalance.toLocaleString('id-ID')})`
        );
        return;
      }
      if (toSen(depositNum) > toSen(totalAllocatedNum)) {
        setErrorMessage(
          `Nominal potongan saldo deposit (Rp ${depositNum.toLocaleString('id-ID')}) tidak boleh melebihi total faktur yang dialokasikan (Rp ${totalAllocatedNum.toLocaleString('id-ID')})`
        );
        return;
      }
    }

    // Validate that no item exceeds outstanding (including write-off discountAmount)
    for (const [invId, data] of Object.entries(allocations)) {
      const val = parseFloat(data.amount) || 0;
      const discVal = parseFloat(data.discountAmount) || 0;
      if (toSen(val) < 0 || toSen(discVal) < 0) {
        setErrorMessage('Nominal alokasi dan potongan pelunasan tidak boleh negatif');
        return;
      }
      const inv = invoices.find((i) => i.id === Number(invId));
      if (inv && toSen(val + discVal) > toSen(inv.outstanding)) {
        setErrorMessage(
          `Total alokasi + potongan untuk Faktur ${inv.number} (Rp ${roundCurrency(val + discVal).toLocaleString('id-ID')}) melebihi sisa tagihan (Rp ${inv.outstanding.toLocaleString('id-ID')})`
        );
        return;
      }
    }

    setErrorMessage(null);
    setShowConfirmModal(true);
  };

  // Final Submit
  const handleFinalSubmit = async () => {
    const allocationItems = Object.entries(allocations)
      .map(([invoiceId, data]) => ({
        invoiceId: Number(invoiceId),
        amount: parseFloat(data.amount) || 0,
        discountAmount: parseFloat(data.discountAmount) || 0,
        notes: data.notes?.trim() || undefined,
      }))
      .filter((item) => item.amount > 0 || (item.discountAmount || 0) > 0);

    setIsSubmitting(true);
    setErrorMessage(null);

    try {
      const created = await paymentApi.createPayment({
        customerId: Number(selectedCustomerId),
        paymentDate,
        amount: totalPaymentNum,
        cashAmount: useExternal ? (parseFloat(cashAmount) || 0) : 0,
        depositAmount: useDeposit ? (parseFloat(depositAmount) || 0) : 0,
        paymentMethod: useExternal ? paymentMethod : 'DEPOSIT',
        destinationAccount: useExternal ? destinationAccount.trim() || undefined : 'Saldo Deposit Customer',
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
        <h2 className="text-lg font-semibold text-slate-900 dark:text-white">Akses Ditolak (403 Forbidden)</h2>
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
    <form onSubmit={handleOpenConfirmModal} noValidate className="max-w-5xl mx-auto space-y-6 pb-12">
      {/* Clean Page Header */}
      <div className="flex items-start gap-3">
        <button
          type="button"
          onClick={() => navigate('/pembayaran')}
          aria-label="Kembali ke daftar pembayaran"
          title="Kembali"
          className="mt-0.5 w-9 h-9 rounded-lg bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-white transition-colors flex items-center justify-center shrink-0"
        >
          <ArrowLeft className="w-4 h-4" />
        </button>
        <div className="min-w-0">
          <h1 className="text-xl font-semibold tracking-tight text-slate-900 dark:text-white">
            Catat Pembayaran
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Catat penerimaan pembayaran dari customer dan tentukan faktur yang dibayar.
          </p>
        </div>
      </div>

      {errorMessage && (
        <div
          role="alert"
          className="p-3.5 bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 rounded-xl flex items-start gap-2.5 text-rose-800 dark:text-rose-300 text-sm"
        >
          <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-rose-600 dark:text-rose-400" />
          <div className="flex-1 font-medium">{errorMessage}</div>
        </div>
      )}

      {/* Main Two-Column Layout */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-start">
        {/* Left Column: Payment Details */}
        <div className="lg:col-span-1">
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-5 space-y-4">
            <h2 className="text-sm font-semibold text-slate-900 dark:text-white border-b border-slate-200 dark:border-slate-800 pb-3">
              Detail Pembayaran
            </h2>

            {/* Customer Select */}
            <div>
              <label
                htmlFor="payment-customer"
                className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
              >
                Customer <span className="text-rose-500">*</span>
              </label>
              <select
                id="payment-customer"
                required
                value={selectedCustomerId}
                onChange={(e) => setSelectedCustomerId(e.target.value ? Number(e.target.value) : '')}
                className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
              >
                <option value="">-- Pilih Customer --</option>
                {customers.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.code} - {c.name} {c.depositBalance > 0 ? `(Deposit: Rp ${c.depositBalance.toLocaleString('id-ID')})` : ''}
                  </option>
                ))}
              </select>
            </div>

            {/* Sumber Dana */}
            <div className="space-y-1.5">
              <span className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                Sumber Dana <span className="text-rose-500">*</span>
              </span>

              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  onClick={handleToggleExternal}
                  aria-pressed={useExternal}
                  className={`p-2.5 rounded-lg border text-left transition-colors flex flex-col gap-1 ${
                    useExternal
                      ? 'bg-blue-50/70 dark:bg-blue-950/40 border-blue-500 text-slate-900 dark:text-white'
                      : 'bg-white dark:bg-slate-900 border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-400 hover:bg-slate-50 dark:hover:bg-slate-800'
                  }`}
                >
                  <div className="flex items-center justify-between gap-1">
                    <span className="text-xs font-semibold">Kas / Bank</span>
                    <span
                      className={`w-4 h-4 rounded flex items-center justify-center transition-colors ${
                        useExternal
                          ? 'bg-blue-600 text-white'
                          : 'border border-slate-300 dark:border-slate-600 text-transparent'
                      }`}
                    >
                      <Check className="w-3 h-3" />
                    </span>
                  </div>
                  <span className="text-[11px] text-slate-500 dark:text-slate-400 leading-tight">
                    Transfer / Tunai
                  </span>
                </button>

                <button
                  type="button"
                  disabled={!currentCustomer || currentCustomer.depositBalance <= 0}
                  onClick={handleToggleDeposit}
                  aria-pressed={useDeposit}
                  className={`p-2.5 rounded-lg border text-left transition-colors flex flex-col gap-1 ${
                    useDeposit
                      ? 'bg-amber-50/80 dark:bg-amber-950/40 border-amber-500 text-slate-900 dark:text-white'
                      : currentCustomer && currentCustomer.depositBalance > 0
                      ? 'bg-white dark:bg-slate-900 border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800'
                      : 'bg-slate-50 dark:bg-slate-900/50 border-slate-200 dark:border-slate-800 text-slate-400 dark:text-slate-600 cursor-not-allowed'
                  }`}
                >
                  <div className="flex items-center justify-between gap-1">
                    <span className="text-xs font-semibold">Potong Deposit</span>
                    <span
                      className={`w-4 h-4 rounded flex items-center justify-center transition-colors ${
                        useDeposit
                          ? 'bg-amber-600 text-white'
                          : 'border border-slate-300 dark:border-slate-600 text-transparent'
                      }`}
                    >
                      <Check className="w-3 h-3" />
                    </span>
                  </div>
                  <span className="text-[11px] text-slate-500 dark:text-slate-400 leading-tight tabular-nums">
                    {currentCustomer && currentCustomer.depositBalance > 0
                      ? formatCurrency(currentCustomer.depositBalance)
                      : 'Saldo Rp 0'}
                  </span>
                </button>
              </div>
            </div>

            {/* Payment Date */}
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
                onChange={(e) => setPaymentDate(e.target.value)}
                className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500 tabular-nums"
              />
            </div>

            {/* Nominal Pembayaran & Split Breakdown */}
            <div className="p-3.5 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 rounded-xl space-y-3">
              <div>
                <label
                  htmlFor="payment-total"
                  className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
                >
                  Total Nominal Pembayaran (Rp) <span className="text-rose-500">*</span>
                </label>
                <input
                  id="payment-total"
                  type="number"
                  required
                  min="0.01"
                  step="any"
                  placeholder="0"
                  value={totalAmountInput || (totalPaymentNum > 0 ? totalPaymentNum.toString() : '')}
                  onChange={(e) => handleTotalAmountChange(e.target.value)}
                  className="w-full px-3 py-2 text-base font-semibold text-right tabular-nums text-slate-900 dark:text-white bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
                />
                {totalPaymentNum > 0 && (
                  <div className="text-xs text-slate-600 dark:text-slate-400 mt-1 text-right tabular-nums">
                    {formatCurrency(totalPaymentNum)}
                  </div>
                )}
                {invoices.length > 0 && (
                  <div className="mt-1.5">
                    <button
                      type="button"
                      onClick={handleMatchWithAllUnpaid}
                      className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline text-left tabular-nums"
                    >
                      Isi sesuai total sisa tagihan ({formatCurrency(invoices.reduce((s, i) => s + i.outstanding, 0))})
                    </button>
                  </div>
                )}
              </div>

              {/* Split Kas/Bank + Deposit */}
              {useExternal && useDeposit && (
                <div className="pt-3 border-t border-slate-200 dark:border-slate-800 space-y-2.5">
                  <div>
                    <div className="flex items-center justify-between gap-2 mb-1">
                      <label
                        htmlFor="payment-deposit-portion"
                        className="text-xs font-medium text-slate-700 dark:text-slate-300"
                      >
                        Potong Deposit (Rp)
                      </label>
                      <button
                        type="button"
                        onClick={handleUseMaxDeposit}
                        className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline tabular-nums"
                      >
                        Pakai maks ({formatCurrency(currentCustomer?.depositBalance || 0)})
                      </button>
                    </div>
                    <input
                      id="payment-deposit-portion"
                      type="number"
                      min="0"
                      max={currentCustomer?.depositBalance || 0}
                      step="any"
                      placeholder="0"
                      value={depositAmount}
                      onChange={(e) => handleDepositAmountChange(e.target.value)}
                      className="w-full px-3 py-1.5 text-sm font-medium text-right tabular-nums text-slate-900 dark:text-white bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
                    />
                  </div>

                  <div>
                    <div className="flex items-center justify-between gap-2 mb-1">
                      <label
                        htmlFor="payment-cash-portion"
                        className="text-xs font-medium text-slate-700 dark:text-slate-300"
                      >
                        Diterima Kas / Bank (Rp)
                      </label>
                      <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                        {cashNum > 0 ? formatCurrency(cashNum) : 'Rp 0'}
                      </span>
                    </div>
                    <input
                      id="payment-cash-portion"
                      type="number"
                      min="0"
                      step="any"
                      placeholder="0"
                      value={cashAmount}
                      onChange={(e) => handleCashAmountChange(e.target.value)}
                      className="w-full px-3 py-1.5 text-sm font-medium text-right tabular-nums text-slate-900 dark:text-white bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
                    />
                  </div>
                </div>
              )}

              {/* Deposit-only quick link */}
              {!useExternal && useDeposit && currentCustomer && currentCustomer.depositBalance > 0 && (
                <div className="pt-2 border-t border-slate-200 dark:border-slate-800 space-y-1">
                  <button
                    type="button"
                    onClick={handleUseMaxDeposit}
                    className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline tabular-nums"
                  >
                    Gunakan maksimal ({formatCurrency(currentCustomer.depositBalance)})
                  </button>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">
                    Maksimal pemakaian mengikuti saldo deposit customer.
                  </p>
                </div>
              )}
            </div>

            {/* Detail Penerimaan Kas/Bank */}
            {useExternal && (
              <div className="space-y-4 pt-2 border-t border-slate-200 dark:border-slate-800">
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
                    onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
                    className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
                  >
                    <option value="BANK_TRANSFER">Transfer Bank</option>
                    <option value="CASH">Tunai (Cash)</option>
                    <option value="GIRO">Giro / Cek</option>
                    <option value="OTHER">Lainnya</option>
                  </select>
                </div>

                <div>
                  <label
                    htmlFor="payment-account"
                    className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
                  >
                    Rekening Tujuan / Kas Masuk
                  </label>
                  <input
                    id="payment-account"
                    type="text"
                    placeholder="Contoh: Bank Mandiri 142-00-1234567-8 a.n. CV. ANDARA"
                    value={destinationAccount}
                    onChange={(e) => setDestinationAccount(e.target.value)}
                    className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
                  />
                </div>
              </div>
            )}

            {/* Referensi Transaksi */}
            <div>
              <label
                htmlFor="payment-reference"
                className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5"
              >
                {useExternal ? 'No. Referensi / Bukti Transfer' : 'Referensi Pemotongan Deposit'}
              </label>
              <input
                id="payment-reference"
                type="text"
                placeholder={useExternal ? 'Contoh: TRF-MDR-99210' : 'Contoh: DEP-INV-001'}
                value={reference}
                onChange={(e) => setReference(e.target.value)}
                className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500 font-mono"
              />
            </div>

            {/* Catatan Pembayaran */}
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
                placeholder="Catatan tambahan (opsional)..."
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                className="w-full px-3 py-2 text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500 resize-none"
              />
            </div>
          </div>
        </div>

        {/* Right Column: Invoice Allocation & Summary */}
        <div className="lg:col-span-2">
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-5 space-y-4">
            {/* Section Header */}
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 dark:border-slate-800 pb-3">
              <div className="flex items-center gap-2">
                <h2 className="text-sm font-semibold text-slate-900 dark:text-white">
                  Faktur yang Dibayar
                </h2>
                {selectedCustomerId && invoices.length > 0 && (
                  <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                    ({invoices.length})
                  </span>
                )}
              </div>

              {selectedCustomerId && invoices.length > 0 && (
                <div className="flex items-center gap-2 text-xs">
                  <button
                    type="button"
                    onClick={handleResetToAuto}
                    className={`font-medium transition-colors ${
                      autoAllocMode
                        ? 'text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
                        : 'text-blue-600 dark:text-blue-400 hover:underline'
                    }`}
                  >
                    Auto-bagi
                  </button>
                  <span className="text-slate-300 dark:text-slate-700" aria-hidden="true">
                    ·
                  </span>
                  <button
                    type="button"
                    onClick={handleClearAllocations}
                    className="font-medium text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white hover:underline transition-colors"
                  >
                    Kosongkan
                  </button>
                </div>
              )}
            </div>

            {/* Slim Target-Invoice Inline Bar */}
            {targetInvoice && (
              <div className="px-3.5 py-2 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 rounded-lg flex flex-wrap items-center justify-between gap-2 text-xs">
                <span className="text-slate-600 dark:text-slate-300">
                  Fokus Faktur{' '}
                  <span className="font-mono font-semibold text-slate-900 dark:text-white">
                    {targetInvoice.number}
                  </span>
                </span>
                <button
                  type="button"
                  onClick={() => {
                    setTargetInvoice(null);
                    handleResetToAuto();
                  }}
                  className="font-medium text-blue-600 dark:text-blue-400 hover:underline"
                >
                  Tampilkan semua
                </button>
              </div>
            )}

            {!selectedCustomerId ? (
              <div className="py-12 text-center text-sm text-slate-500 dark:text-slate-400">
                Pilih customer di panel kiri untuk memuat daftar faktur yang belum lunas.
              </div>
            ) : loadingInvoices ? (
              <div className="py-12 text-center text-sm text-slate-500 dark:text-slate-400">
                <div className="w-5 h-5 border-2 border-blue-600 border-t-transparent rounded-full animate-spin mx-auto mb-2" />
                Memuat daftar faktur...
              </div>
            ) : invoices.length === 0 ? (
              <div className="py-8 px-4 text-center bg-slate-50 dark:bg-slate-950 rounded-xl border border-slate-200 dark:border-slate-800 space-y-1.5">
                <CheckCircle2 className="w-6 h-6 text-emerald-600 dark:text-emerald-400 mx-auto" />
                <div className="text-sm font-semibold text-slate-900 dark:text-white">
                  Seluruh faktur customer sudah lunas
                </div>
                <p className="text-xs text-slate-500 dark:text-slate-400 max-w-md mx-auto">
                  Pembayaran sebesar{' '}
                  <span className="font-semibold text-slate-800 dark:text-slate-200 tabular-nums">
                    {formatCurrency(totalPaymentNum)}
                  </span>{' '}
                  akan dicatat sebagai Deposit Customer.
                </p>
              </div>
            ) : (
              <div>
                {/* Mobile View (< 640px) */}
                <div className="block sm:hidden space-y-3">
                  {invoices.map((inv) => {
                    const allocData = allocations[inv.id] || { amount: '', discountAmount: '', showDiscount: false, notes: '' };
                    const allocNum = parseFloat(allocData.amount) || 0;
                    const discNum = parseFloat(allocData.discountAmount) || 0;
                    const settledNum = roundCurrency(allocNum + discNum);
                    const remainingGap = roundCurrency(Math.max(0, inv.outstanding - allocNum));
                    const exceeds = toSen(settledNum) > toSen(inv.outstanding);
                    const isFullyCovered = toSen(settledNum) === toSen(inv.outstanding) && toSen(settledNum) > 0;
                    const isPartiallyCovered = toSen(settledNum) > 0 && toSen(settledNum) < toSen(inv.outstanding);
                    const showDiscountEditor = allocData.showDiscount || toSen(discNum) > 0;
                    const canOfferWriteOff =
                      !exceeds &&
                      !showDiscountEditor &&
                      toSen(remainingGap) > 0 &&
                      toSen(allocNum) > 0 &&
                      toSen(allocNum) < toSen(inv.outstanding);
                    const canOfferQuietWriteOff =
                      !exceeds &&
                      !showDiscountEditor &&
                      toSen(remainingGap) > 0 &&
                      toSen(allocNum) === 0 &&
                      toSen(totalAllocatedNum) > 0;

                    return (
                      <div
                        key={inv.id}
                        className={`p-3.5 rounded-xl border space-y-3 ${
                          exceeds
                            ? 'bg-rose-50/50 dark:bg-rose-950/20 border-rose-300 dark:border-rose-900'
                            : isFullyCovered
                            ? 'bg-emerald-50/40 dark:bg-emerald-950/20 border-emerald-200 dark:border-emerald-900'
                            : 'bg-white dark:bg-slate-900 border-slate-200 dark:border-slate-800'
                        }`}
                      >
                        <div className="flex items-start justify-between gap-2">
                          <div className="min-w-0">
                            <div className="font-mono font-semibold text-slate-900 dark:text-white text-sm truncate">
                              {inv.number}
                            </div>
                            <div className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                              {inv.date} · Total {formatCurrency(inv.totalAmount)}
                            </div>
                          </div>
                          <div className="shrink-0 text-right">
                            {exceeds ? (
                              <span className="inline-flex items-center gap-1 text-[11px] font-medium text-rose-700 dark:text-rose-400 bg-rose-50 dark:bg-rose-950/60 px-2 py-0.5 rounded-md border border-rose-200 dark:border-rose-900">
                                Lebih
                              </span>
                            ) : isFullyCovered ? (
                              <span className="inline-flex items-center gap-1 text-[11px] font-medium text-emerald-700 dark:text-emerald-400 bg-emerald-50 dark:bg-emerald-950/60 px-2 py-0.5 rounded-md border border-emerald-200 dark:border-emerald-900">
                                Lunas
                              </span>
                            ) : isPartiallyCovered ? (
                              <span className="inline-flex items-center text-[11px] font-medium text-amber-700 dark:text-amber-400 bg-amber-50 dark:bg-amber-950/60 px-2 py-0.5 rounded-md border border-amber-200 dark:border-amber-900">
                                Sebagian
                              </span>
                            ) : null}
                            {discNum > 0 && (
                              <div className="text-[10px] font-medium text-teal-700 dark:text-teal-400 tabular-nums mt-0.5">
                                Potongan {formatCurrency(discNum)}
                              </div>
                            )}
                          </div>
                        </div>

                        <div className="flex items-center justify-between gap-2 py-2 px-3 rounded-lg bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                          <div>
                            <div className="text-[11px] text-slate-500 dark:text-slate-400">Sisa Tagihan</div>
                            <div className="text-sm font-semibold text-slate-900 dark:text-white tabular-nums">
                              {formatCurrency(inv.outstanding)}
                            </div>
                          </div>
                          <button
                            type="button"
                            onClick={() => handlePayInvoiceFull(inv)}
                            className="px-3 py-1.5 text-xs font-medium rounded-lg bg-white dark:bg-slate-900 hover:bg-slate-100 dark:hover:bg-slate-800 border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 transition-colors whitespace-nowrap"
                          >
                            Lunasi
                          </button>
                        </div>

                        <div className="space-y-2">
                          <div>
                            <label
                              htmlFor={`mobile-alloc-${inv.id}`}
                              className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1"
                            >
                              Alokasi Bayar (Rp)
                            </label>
                            <input
                              id={`mobile-alloc-${inv.id}`}
                              type="number"
                              min="0"
                              max={inv.outstanding}
                              step="any"
                              placeholder="0"
                              value={allocData.amount}
                              onChange={(e) => handleAllocationChange(inv.id, e.target.value)}
                              className={`w-full px-3 py-2 text-right tabular-nums font-semibold text-sm rounded-lg focus:outline-none focus:ring-2 transition-colors ${
                                exceeds
                                  ? 'border border-rose-500 text-rose-700 dark:text-rose-300 bg-rose-50 dark:bg-rose-950/30 focus:ring-rose-500/20'
                                  : isFullyCovered
                                  ? 'border border-emerald-400 dark:border-emerald-800 bg-emerald-50/40 dark:bg-emerald-950/20 text-emerald-800 dark:text-emerald-300 focus:ring-emerald-500/20'
                                  : 'border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-900 dark:text-white focus:ring-blue-500/20 focus:border-blue-500'
                              }`}
                            />

                            {canOfferWriteOff && (
                              <button
                                type="button"
                                onClick={() => handleToggleWriteOffRemainder(inv)}
                                className="mt-1.5 w-full px-2.5 py-1.5 rounded-lg border border-dashed border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 hover:border-emerald-500 hover:bg-emerald-50/50 dark:hover:bg-emerald-950/30 text-xs font-medium text-slate-700 dark:text-slate-300 flex items-center justify-between gap-2 transition-colors tabular-nums"
                              >
                                <span>Ikhlaskan sisa {formatCurrency(remainingGap)}</span>
                                <span className="text-[11px] font-semibold text-emerald-700 dark:text-emerald-400">
                                  Jadikan Lunas
                                </span>
                              </button>
                            )}

                            {canOfferQuietWriteOff && (
                              <div className="mt-1 flex justify-end">
                                <button
                                  type="button"
                                  onClick={() => handleOpenEmptyDiscountEditor(inv.id)}
                                  className="text-[11px] font-medium text-slate-500 dark:text-slate-400 hover:text-teal-700 dark:hover:text-teal-400 hover:underline underline-offset-2 transition-colors"
                                >
                                  + Tambah potongan
                                </button>
                              </div>
                            )}

                            {showDiscountEditor && (
                              <div
                                className={`mt-1.5 p-2 rounded-lg border space-y-1 ${
                                  exceeds
                                    ? 'bg-rose-50/70 dark:bg-rose-950/30 border-rose-300 dark:border-rose-800'
                                    : 'bg-teal-50/70 dark:bg-teal-950/30 border-teal-200 dark:border-teal-900'
                                }`}
                              >
                                <div className="flex items-center justify-between gap-2">
                                  <label
                                    htmlFor={`mobile-disc-${inv.id}`}
                                    className={`text-[11px] font-medium ${
                                      exceeds ? 'text-rose-800 dark:text-rose-300' : 'text-teal-800 dark:text-teal-300'
                                    }`}
                                  >
                                    Potongan / Diikhlaskan (Rp)
                                  </label>
                                  <button
                                    type="button"
                                    onClick={() => handleToggleWriteOffRemainder(inv)}
                                    aria-label={`Batalkan potongan untuk ${inv.number}`}
                                    className="text-[11px] font-medium text-slate-500 hover:text-rose-600 dark:text-slate-400 dark:hover:text-rose-400 transition-colors"
                                  >
                                    Batal
                                  </button>
                                </div>
                                <input
                                  id={`mobile-disc-${inv.id}`}
                                  type="number"
                                  min="0"
                                  max={remainingGap}
                                  step="any"
                                  aria-invalid={exceeds}
                                  value={allocData.discountAmount}
                                  onChange={(e) => handleDiscountChange(inv.id, e.target.value)}
                                  className={`w-full px-2.5 py-1 text-right tabular-nums font-semibold text-xs rounded-md border bg-white dark:bg-slate-900 focus:outline-none focus:ring-2 ${
                                    exceeds
                                      ? 'border-rose-500 text-rose-700 dark:text-rose-300 focus:ring-rose-500/20'
                                      : 'border-teal-300 dark:border-teal-800 text-teal-900 dark:text-teal-200 focus:ring-teal-500/20'
                                  }`}
                                />
                                {exceeds && (
                                  <p className="text-[10.5px] font-medium text-rose-700 dark:text-rose-400 tabular-nums">
                                    Melebihi sisa tagihan (maks {formatCurrency(remainingGap)})
                                  </p>
                                )}
                              </div>
                            )}
                          </div>
                          <input
                            type="text"
                            aria-label={`Catatan untuk faktur ${inv.number}`}
                            placeholder="Catatan faktur (opsional)"
                            value={allocData.notes}
                            onChange={(e) => handleNotesChange(inv.id, e.target.value)}
                            className="w-full px-3 py-1.5 text-xs bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-800 dark:text-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500 placeholder:text-slate-400"
                          />
                        </div>
                      </div>
                    );
                  })}
                </div>

                {/* Tablet & Desktop Table View (>= 640px) */}
                <div className="hidden sm:block overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800">
                  <table className="w-full text-left text-sm">
                    <thead className="bg-slate-50 dark:bg-slate-950 border-b border-slate-200 dark:border-slate-800 text-xs font-medium text-slate-600 dark:text-slate-400">
                      <tr>
                        <th className="px-3 py-2.5">No. Faktur</th>
                        <th className="px-3 py-2.5">Tanggal</th>
                        <th className="px-3 py-2.5 text-right">Sisa Tagihan</th>
                        <th className="px-3 py-2.5 text-center">Status</th>
                        <th className="px-3 py-2.5 text-right w-56">Alokasi Bayar (Rp)</th>
                        <th className="px-3 py-2.5 w-36">Catatan</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
                      {invoices.map((inv) => {
                        const allocData = allocations[inv.id] || { amount: '', discountAmount: '', showDiscount: false, notes: '' };
                        const allocNum = parseFloat(allocData.amount) || 0;
                        const discNum = parseFloat(allocData.discountAmount) || 0;
                        const settledNum = roundCurrency(allocNum + discNum);
                        const remainingGap = roundCurrency(Math.max(0, inv.outstanding - allocNum));
                        const exceeds = toSen(settledNum) > toSen(inv.outstanding);
                        const isFullyCovered = toSen(settledNum) === toSen(inv.outstanding) && toSen(settledNum) > 0;
                        const isPartiallyCovered = toSen(settledNum) > 0 && toSen(settledNum) < toSen(inv.outstanding);
                        const showDiscountEditor = allocData.showDiscount || toSen(discNum) > 0;
                        const canOfferWriteOff =
                          !exceeds &&
                          !showDiscountEditor &&
                          toSen(remainingGap) > 0 &&
                          toSen(allocNum) > 0 &&
                          toSen(allocNum) < toSen(inv.outstanding);
                        const canOfferQuietWriteOff =
                          !exceeds &&
                          !showDiscountEditor &&
                          toSen(remainingGap) > 0 &&
                          toSen(allocNum) === 0 &&
                          toSen(totalAllocatedNum) > 0;

                        return (
                          <tr key={inv.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                            <td className="px-3 py-3 align-top">
                              <div className="font-mono font-semibold text-slate-900 dark:text-white text-xs">
                                {inv.number}
                              </div>
                              <div className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums mt-0.5">
                                Total {formatCurrency(inv.totalAmount)}
                              </div>
                            </td>
                            <td className="px-3 py-3 align-top text-xs text-slate-600 dark:text-slate-400 tabular-nums whitespace-nowrap">
                              {inv.date}
                            </td>
                            <td className="px-3 py-3 align-top text-right font-semibold text-slate-900 dark:text-white text-xs tabular-nums whitespace-nowrap">
                              {formatCurrency(inv.outstanding)}
                            </td>
                            <td className="px-3 py-3 align-top text-center">
                              {exceeds ? (
                                <span className="inline-flex items-center gap-1 text-[11px] font-medium text-rose-700 dark:text-rose-400 bg-rose-50 dark:bg-rose-950/60 px-2 py-0.5 rounded-md border border-rose-200 dark:border-rose-900">
                                  Lebih
                                </span>
                              ) : isFullyCovered ? (
                                <span className="inline-flex items-center gap-1 text-[11px] font-medium text-emerald-700 dark:text-emerald-400 bg-emerald-50 dark:bg-emerald-950/60 px-2 py-0.5 rounded-md border border-emerald-200 dark:border-emerald-900">
                                  Lunas
                                </span>
                              ) : isPartiallyCovered ? (
                                <span className="inline-flex items-center text-[11px] font-medium text-amber-700 dark:text-amber-400 bg-amber-50 dark:bg-amber-950/60 px-2 py-0.5 rounded-md border border-amber-200 dark:border-amber-900">
                                  Sebagian
                                </span>
                              ) : (
                                <span className="text-xs text-slate-400">-</span>
                              )}
                              {discNum > 0 && (
                                <div className="text-[10px] font-medium text-teal-700 dark:text-teal-400 tabular-nums mt-1 whitespace-nowrap">
                                  Potongan {formatCurrency(discNum)}
                                </div>
                              )}
                            </td>
                            <td className="px-3 py-3 align-top">
                              <div className="space-y-1.5">
                                <div className="flex items-center justify-end gap-1.5">
                                  <input
                                    type="number"
                                    min="0"
                                    max={inv.outstanding}
                                    step="any"
                                    placeholder="0"
                                    aria-label={`Alokasi bayar untuk ${inv.number}`}
                                    value={allocData.amount}
                                    onChange={(e) => handleAllocationChange(inv.id, e.target.value)}
                                    className={`w-full min-w-[110px] px-2.5 py-1.5 text-right tabular-nums font-semibold text-xs rounded-lg focus:outline-none focus:ring-2 transition-colors ${
                                      exceeds
                                        ? 'border border-rose-500 text-rose-700 dark:text-rose-300 bg-rose-50 dark:bg-rose-950/30 focus:ring-rose-500/20'
                                        : isFullyCovered
                                        ? 'border border-emerald-400 dark:border-emerald-800 bg-emerald-50/40 dark:bg-emerald-950/20 text-emerald-800 dark:text-emerald-300 focus:ring-emerald-500/20'
                                        : 'border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-900 dark:text-white focus:ring-blue-500/20 focus:border-blue-500'
                                    }`}
                                  />
                                  <button
                                    type="button"
                                    onClick={() => handlePayInvoiceFull(inv)}
                                    className="px-2.5 py-1.5 text-xs font-medium text-slate-700 dark:text-slate-200 bg-white dark:bg-slate-900 hover:bg-slate-100 dark:hover:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-lg transition-colors whitespace-nowrap shrink-0"
                                    title="Isi nominal sesuai sisa tagihan faktur ini"
                                  >
                                    Lunasi
                                  </button>
                                </div>

                                {canOfferWriteOff && (
                                  <div className="flex justify-end">
                                    <button
                                      type="button"
                                      onClick={() => handleToggleWriteOffRemainder(inv)}
                                      className="px-2 py-1 rounded-md border border-dashed border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 hover:border-emerald-500 hover:bg-emerald-50/60 dark:hover:bg-emerald-950/30 text-[11px] font-medium text-slate-600 dark:text-slate-300 hover:text-emerald-800 dark:hover:text-emerald-300 transition-colors tabular-nums text-right"
                                      title="Lunasi selisih sisa tagihan ini sebagai potongan / bonus yang diikhlaskan"
                                    >
                                      Ikhlaskan sisa {formatCurrency(remainingGap)}
                                    </button>
                                  </div>
                                )}

                                {canOfferQuietWriteOff && (
                                  <div className="flex justify-end">
                                    <button
                                      type="button"
                                      onClick={() => handleOpenEmptyDiscountEditor(inv.id)}
                                      className="text-[11px] font-medium text-slate-500 dark:text-slate-400 hover:text-teal-700 dark:hover:text-teal-400 hover:underline underline-offset-2 transition-colors"
                                    >
                                      + Tambah potongan
                                    </button>
                                  </div>
                                )}

                                {showDiscountEditor && (
                                  <div
                                    className={`p-1.5 rounded-lg border space-y-1 ${
                                      exceeds
                                        ? 'bg-rose-50/70 dark:bg-rose-950/30 border-rose-300 dark:border-rose-800'
                                        : 'bg-teal-50/70 dark:bg-teal-950/30 border-teal-200 dark:border-teal-900'
                                    }`}
                                  >
                                    <div className="flex items-center justify-between gap-1 text-[10.5px]">
                                      <label
                                        htmlFor={`desktop-disc-${inv.id}`}
                                        className={`font-medium ${
                                          exceeds ? 'text-rose-800 dark:text-rose-300' : 'text-teal-800 dark:text-teal-300'
                                        }`}
                                      >
                                        Diikhlaskan (Rp)
                                      </label>
                                      <button
                                        type="button"
                                        onClick={() => handleToggleWriteOffRemainder(inv)}
                                        aria-label={`Batalkan potongan untuk ${inv.number}`}
                                        className="font-medium text-slate-500 hover:text-rose-600 dark:text-slate-400 dark:hover:text-rose-400 transition-colors"
                                      >
                                        Batal
                                      </button>
                                    </div>
                                    <input
                                      id={`desktop-disc-${inv.id}`}
                                      type="number"
                                      min="0"
                                      max={remainingGap}
                                      step="any"
                                      aria-invalid={exceeds}
                                      aria-label={`Potongan pelunasan untuk ${inv.number}`}
                                      value={allocData.discountAmount}
                                      onChange={(e) => handleDiscountChange(inv.id, e.target.value)}
                                      className={`w-full px-2 py-1 text-right tabular-nums font-semibold text-xs rounded-md border bg-white dark:bg-slate-900 focus:outline-none focus:ring-2 ${
                                        exceeds
                                          ? 'border-rose-500 text-rose-700 dark:text-rose-300 focus:ring-rose-500/20'
                                          : 'border-teal-300 dark:border-teal-800 text-teal-900 dark:text-teal-200 focus:ring-teal-500/20'
                                      }`}
                                    />
                                    {exceeds && (
                                      <p className="text-[10px] font-medium text-rose-700 dark:text-rose-400 tabular-nums text-right">
                                        Maks {formatCurrency(remainingGap)}
                                      </p>
                                    )}
                                  </div>
                                )}
                              </div>
                            </td>
                            <td className="px-3 py-3 align-top">
                              <input
                                type="text"
                                aria-label={`Catatan untuk faktur ${inv.number}`}
                                placeholder="Catatan..."
                                value={allocData.notes}
                                onChange={(e) => handleNotesChange(inv.id, e.target.value)}
                                className="w-full px-2.5 py-1.5 text-xs bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-slate-800 dark:text-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500 placeholder:text-slate-400"
                              />
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              </div>
            )}

            {/* Right-Column Summary & Primary CTA */}
            <div className="p-4 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 rounded-xl space-y-2.5">
              {useExternal && (
                <div className="flex items-center justify-between gap-4 text-sm">
                  <span className="text-slate-600 dark:text-slate-400">Diterima (Kas/Bank)</span>
                  <span className="font-semibold text-slate-900 dark:text-white tabular-nums text-right">
                    {formatCurrency(cashNum)}
                  </span>
                </div>
              )}

              {depositNum > 0 && (
                <div className="flex items-center justify-between gap-4 text-sm">
                  <span className="text-slate-600 dark:text-slate-400">Potong Deposit</span>
                  <span className="font-semibold text-slate-900 dark:text-white tabular-nums text-right">
                    {formatCurrency(depositNum)}
                  </span>
                </div>
              )}

              <div className="flex items-center justify-between gap-4 text-sm pt-2 border-t border-slate-200 dark:border-slate-800">
                <span className="font-medium text-slate-700 dark:text-slate-300">Dialokasikan ke Faktur</span>
                <span
                  className={`font-semibold tabular-nums text-right ${
                    isOverAllocated
                      ? 'text-rose-600 dark:text-rose-400'
                      : 'text-emerald-700 dark:text-emerald-400'
                  }`}
                >
                  {formatCurrency(totalAllocatedNum)}
                </span>
              </div>

              {totalDiscountNum > 0 && (
                <>
                  <div className="flex items-center justify-between gap-4 text-sm">
                    <span className="text-teal-700 dark:text-teal-400 font-medium">Potongan / Diikhlaskan</span>
                    <span className="font-semibold text-teal-700 dark:text-teal-400 tabular-nums text-right">
                      {formatCurrency(totalDiscountNum)}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-4 text-xs text-slate-500 dark:text-slate-400">
                    <span>Total Tagihan Terselesaikan</span>
                    <span className="font-semibold text-slate-800 dark:text-slate-200 tabular-nums text-right">
                      {formatCurrency(totalSettledNum)}
                    </span>
                  </div>
                </>
              )}

              {excessNum > 0 && !isOverAllocated && (
                <div className="flex items-center justify-between gap-4 text-sm">
                  <span className="text-amber-700 dark:text-amber-400 font-medium">Kelebihan → Deposit</span>
                  <span className="font-semibold text-amber-700 dark:text-amber-400 tabular-nums text-right">
                    {formatCurrency(excessNum)}
                  </span>
                </div>
              )}

              {/* Inline Warnings */}
              {isOverAllocated && (
                <div className="p-3 bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 rounded-lg text-rose-800 dark:text-rose-300 text-xs flex items-start gap-2">
                  <AlertTriangle className="w-4 h-4 shrink-0 text-rose-600 dark:text-rose-400 mt-0.5" />
                  <span className="tabular-nums">
                    Total alokasi faktur ({formatCurrency(totalAllocatedNum)}) melebihi total pembayaran ({formatCurrency(totalPaymentNum)}).
                  </span>
                </div>
              )}

              {useDeposit && depositNum > (currentCustomer?.depositBalance || 0) && (
                <div className="p-3 bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 rounded-lg text-rose-800 dark:text-rose-300 text-xs flex items-start gap-2">
                  <AlertTriangle className="w-4 h-4 shrink-0 text-rose-600 dark:text-rose-400 mt-0.5" />
                  <span className="tabular-nums">
                    Potong deposit ({formatCurrency(depositNum)}) melebihi saldo tersedia ({formatCurrency(currentCustomer?.depositBalance || 0)}).
                  </span>
                </div>
              )}

              {useDeposit && depositNum > totalAllocatedNum && totalAllocatedNum > 0 && (
                <div className="p-3 bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 rounded-lg text-rose-800 dark:text-rose-300 text-xs flex items-start gap-2">
                  <AlertTriangle className="w-4 h-4 shrink-0 text-rose-600 dark:text-rose-400 mt-0.5" />
                  <span className="tabular-nums">
                    Potong deposit ({formatCurrency(depositNum)}) tidak boleh melebihi total faktur yang dialokasikan ({formatCurrency(totalAllocatedNum)}).
                  </span>
                </div>
              )}

              {hasOverSettledInvoice && (
                <div className="p-3 bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 rounded-lg text-rose-800 dark:text-rose-300 text-xs flex items-start gap-2">
                  <AlertTriangle className="w-4 h-4 shrink-0 text-rose-600 dark:text-rose-400 mt-0.5" />
                  <span>
                    Ada faktur dengan total alokasi + potongan melebihi sisa tagihannya. Sesuaikan nominal terlebih dahulu.
                  </span>
                </div>
              )}

              {/* Primary Action Row */}
              <div className="pt-3 mt-1 border-t border-slate-200 dark:border-slate-800 flex flex-col-reverse sm:flex-row sm:items-center sm:justify-end gap-2.5">
                <button
                  type="button"
                  onClick={() => navigate('/pembayaran')}
                  className="w-full sm:w-auto px-4 py-2 text-sm font-medium text-slate-700 dark:text-slate-300 bg-white dark:bg-slate-900 hover:bg-slate-100 dark:hover:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-lg transition-colors text-center"
                >
                  Batal
                </button>
                <button
                  type="submit"
                  disabled={isSubmitting || isOverAllocated || hasOverSettledInvoice || !selectedCustomerId || totalPaymentNum <= 0}
                  className="w-full sm:w-auto px-5 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-medium rounded-lg transition-colors disabled:opacity-50 disabled:cursor-not-allowed whitespace-nowrap text-center"
                >
                  Simpan Pembayaran
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Confirmation Modal */}
      {showConfirmModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/60 flex items-center justify-center p-3 sm:p-4">
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="confirm-payment-title"
            className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl max-w-lg w-full shadow-lg overflow-hidden max-h-[90vh] flex flex-col"
          >
            {/* Modal Header */}
            <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between shrink-0">
              <div>
                <h3 id="confirm-payment-title" className="text-base font-semibold text-slate-900 dark:text-white">
                  Konfirmasi Pembayaran
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                  Periksa kembali rincian pembayaran sebelum disimpan.
                </p>
              </div>
              <button
                type="button"
                onClick={() => setShowConfirmModal(false)}
                aria-label="Tutup dialog"
                className="p-1.5 text-slate-400 hover:text-slate-700 dark:hover:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-lg transition-colors shrink-0"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {/* Modal Body */}
            <div className="p-5 space-y-4 flex-1 overflow-y-auto">
              {/* Meta Grid */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs bg-slate-50 dark:bg-slate-950 p-3.5 rounded-xl border border-slate-200 dark:border-slate-800">
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">Customer</span>
                  <span className="font-semibold text-slate-900 dark:text-white">
                    {currentCustomer?.code} - {currentCustomer?.name}
                  </span>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">Tanggal Bayar</span>
                  <span className="font-semibold text-slate-900 dark:text-white tabular-nums">{paymentDate}</span>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">Sumber Dana</span>
                  <span className="font-semibold text-slate-900 dark:text-white">
                    {useExternal && useDeposit
                      ? 'Kombinasi (Kas/Bank + Deposit)'
                      : useDeposit
                      ? 'Saldo Deposit Customer'
                      : paymentMethod === 'BANK_TRANSFER'
                      ? 'Transfer Bank'
                      : paymentMethod === 'CASH'
                      ? 'Tunai'
                      : paymentMethod === 'GIRO'
                      ? 'Giro'
                      : paymentMethod}
                  </span>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">No. Referensi</span>
                  <span className="font-semibold text-slate-900 dark:text-white font-mono">
                    {reference || (useDeposit && !useExternal ? 'Potong Saldo Deposit' : '-')}
                  </span>
                </div>
              </div>

              {/* Allocation Breakdown */}
              <div className="space-y-2">
                <div className="text-xs font-medium text-slate-700 dark:text-slate-300 flex items-center justify-between">
                  <span>Rincian Faktur</span>
                  <span className="text-slate-500 dark:text-slate-400 tabular-nums">
                    {
                      Object.values(allocations).filter(
                        (a) => (parseFloat(a.amount) || 0) + (parseFloat(a.discountAmount) || 0) > 0
                      ).length
                    }{' '}
                    faktur
                  </span>
                </div>

                <div className="border border-slate-200 dark:border-slate-800 rounded-xl overflow-hidden divide-y divide-slate-200 dark:divide-slate-800">
                  {Object.entries(allocations).filter(
                    ([, d]) => (parseFloat(d.amount) || 0) + (parseFloat(d.discountAmount) || 0) > 0
                  ).length === 0 ? (
                    <div className="p-4 text-center text-xs text-slate-600 dark:text-slate-400 bg-slate-50 dark:bg-slate-950">
                      <Info className="w-4 h-4 mx-auto mb-1 text-slate-400" />
                      Tidak ada alokasi ke faktur. Seluruh pembayaran akan dicatat sebagai{' '}
                      <strong className="text-slate-900 dark:text-white">Deposit Customer</strong>.
                    </div>
                  ) : (
                    invoices
                      .filter(
                        (inv) =>
                          (parseFloat(allocations[inv.id]?.amount) || 0) +
                            (parseFloat(allocations[inv.id]?.discountAmount) || 0) >
                          0
                      )
                      .map((inv) => {
                        const allocAmount = parseFloat(allocations[inv.id]?.amount) || 0;
                        const discAmount = parseFloat(allocations[inv.id]?.discountAmount) || 0;
                        const settledAmount = allocAmount + discAmount;
                        const isLunas = settledAmount >= inv.outstanding;

                        return (
                          <div key={inv.id} className="p-3 flex items-center justify-between gap-3 text-xs">
                            <div>
                              <div className="font-mono font-semibold text-slate-900 dark:text-white">{inv.number}</div>
                              <div className="text-slate-500 dark:text-slate-400 tabular-nums">
                                Sisa tagihan: {formatCurrency(inv.outstanding)}
                              </div>
                            </div>
                            <div className="text-right">
                              <div className="font-semibold text-slate-900 dark:text-white tabular-nums">
                                {formatCurrency(allocAmount)}
                              </div>
                              {discAmount > 0 && (
                                <div className="text-[11px] font-medium text-teal-700 dark:text-teal-400 tabular-nums">
                                  + Potongan {formatCurrency(discAmount)}
                                </div>
                              )}
                              <div className="text-[11px]">
                                {isLunas ? (
                                  <span className="text-emerald-700 dark:text-emerald-400 font-medium">Lunas</span>
                                ) : (
                                  <span className="text-amber-700 dark:text-amber-400 tabular-nums">
                                    Sisa {formatCurrency(inv.outstanding - settledAmount)}
                                  </span>
                                )}
                              </div>
                            </div>
                          </div>
                        );
                      })
                  )}
                </div>
              </div>

              {/* Financial Summary */}
              <div className="p-3.5 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 rounded-xl space-y-2 text-xs">
                {useExternal && (
                  <div className="flex items-center justify-between gap-4">
                    <span className="text-slate-600 dark:text-slate-400">Diterima (Kas/Bank)</span>
                    <span className="font-semibold text-slate-900 dark:text-white tabular-nums text-right">
                      {formatCurrency(cashNum)}
                    </span>
                  </div>
                )}
                {useDeposit && (
                  <div className="flex items-center justify-between gap-4">
                    <span className="text-slate-600 dark:text-slate-400">Potong Deposit</span>
                    <span className="font-semibold text-slate-900 dark:text-white tabular-nums text-right">
                      {formatCurrency(depositNum)}
                    </span>
                  </div>
                )}
                <div className="border-t border-slate-200 dark:border-slate-800 pt-2 flex items-center justify-between gap-4 font-semibold">
                  <span className="text-slate-700 dark:text-slate-300">Total Pembayaran</span>
                  <span className="text-slate-900 dark:text-white text-sm tabular-nums text-right">
                    {formatCurrency(totalPaymentNum)}
                  </span>
                </div>
                <div className="flex items-center justify-between gap-4">
                  <span className="text-slate-600 dark:text-slate-400">Dialokasikan ke Faktur</span>
                  <span className="font-semibold text-emerald-700 dark:text-emerald-400 tabular-nums text-right">
                    {formatCurrency(totalAllocatedNum)}
                  </span>
                </div>
                {totalDiscountNum > 0 && (
                  <>
                    <div className="flex items-center justify-between gap-4">
                      <span className="text-teal-700 dark:text-teal-400 font-medium">Potongan / Diikhlaskan</span>
                      <span className="font-semibold text-teal-700 dark:text-teal-400 tabular-nums text-right">
                        {formatCurrency(totalDiscountNum)}
                      </span>
                    </div>
                    <div className="flex items-center justify-between gap-4 text-slate-500 dark:text-slate-400">
                      <span>Total Tagihan Terselesaikan</span>
                      <span className="font-semibold text-slate-800 dark:text-slate-200 tabular-nums text-right">
                        {formatCurrency(totalSettledNum)}
                      </span>
                    </div>
                  </>
                )}
                {excessNum > 0 && (
                  <div className="flex items-center justify-between gap-4">
                    <span className="text-amber-700 dark:text-amber-400 font-medium">Kelebihan → Deposit</span>
                    <span className="font-semibold text-amber-700 dark:text-amber-400 tabular-nums text-right">
                      {formatCurrency(excessNum)}
                    </span>
                  </div>
                )}
                {useDeposit && (
                  <div className="border-t border-slate-200 dark:border-slate-800 pt-2 flex items-center justify-between gap-4 text-slate-600 dark:text-slate-400">
                    <span>Sisa Saldo Deposit Nanti</span>
                    <span className="font-semibold text-slate-900 dark:text-white tabular-nums text-right">
                      {formatCurrency(Math.max(0, (currentCustomer?.depositBalance || 0) - depositNum))}
                    </span>
                  </div>
                )}
              </div>
            </div>

            {/* Modal Actions */}
            <div className="px-5 py-3.5 border-t border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 flex flex-col-reverse sm:flex-row items-stretch sm:items-center justify-end gap-2.5 shrink-0">
              <button
                type="button"
                onClick={() => setShowConfirmModal(false)}
                disabled={isSubmitting}
                className="w-full sm:w-auto px-4 py-2 text-sm font-medium text-slate-700 dark:text-slate-300 bg-white dark:bg-slate-900 hover:bg-slate-100 dark:hover:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-lg transition-colors text-center"
              >
                Periksa Kembali
              </button>
              <button
                type="button"
                onClick={handleFinalSubmit}
                disabled={isSubmitting}
                className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white text-sm font-medium rounded-lg transition-colors disabled:opacity-50 text-center"
              >
                {isSubmitting ? (
                  <>
                    <div className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                    <span>Menyimpan...</span>
                  </>
                ) : (
                  <>
                    <Check className="w-4 h-4" />
                    <span>Ya, Simpan Pembayaran</span>
                  </>
                )}
              </button>
            </div>
          </div>
        </div>
      )}
    </form>
  );
};
