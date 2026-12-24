import React, { useEffect, useId, useRef, useState } from 'react';
import axios from 'axios';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertCircle,
  AlertTriangle,
  Eye,
  EyeOff,
  Loader2,
  RefreshCw,
  ShieldAlert,
  Trash2,
  Wallet,
  X,
} from 'lucide-react';
import { kegiatanApi } from '@/api/kegiatanApi';
import { penawaranApi } from '@/api/penawaranApi';
import { invoiceApi } from '@/api/invoiceApi';
import { paymentApi } from '@/api/paymentApi';
import { receiptApi } from '@/api/receiptApi';
import { StatusBadge } from '@/components/common/StatusBadge';
import { cn, formatRupiah } from '@/lib/utils';
import { ApiResponse } from '@/types/api';
import {
  DeletableEntityType,
  DeleteCascadeMode,
  DeleteImpactItem,
  DeleteImpactPreview,
  DeleteResult,
  DeleteTransactionRequest,
} from '@/types/delete';

export interface TransactionDeleteModalProps {
  isOpen: boolean;
  entityType: DeletableEntityType;
  entityId: number | null;
  entityNumber?: string;
  onClose: () => void;
  onDeleted: (result: DeleteResult) => void;
}

const ENTITY_TITLES: Record<DeletableEntityType, string> = {
  KEGIATAN: 'Hapus Kegiatan',
  PENAWARAN: 'Hapus SPH',
  INVOICE: 'Hapus Faktur',
  PAYMENT: 'Hapus Pembayaran',
  RECEIPT: 'Hapus Kwitansi',
};

const INVALIDATE_AFTER_DELETE_KEYS = [
  ['kegiatan'],
  ['kegiatan-documents'],
  ['penawaran'],
  ['invoices'],
  ['payments'],
  ['receipts'],
  ['deposits'],
  ['dashboard'],
  ['rekap'],
] as const;

const MIN_REASON_LENGTH = 3;
const MAX_REASON_LENGTH = 500;

function fetchDeletePreview(
  entityType: DeletableEntityType,
  entityId: number
): Promise<DeleteImpactPreview> {
  switch (entityType) {
    case 'KEGIATAN':
      return kegiatanApi.getDeletePreview(entityId);
    case 'PENAWARAN':
      return penawaranApi.getDeletePreview(entityId);
    case 'INVOICE':
      return invoiceApi.getDeletePreview(entityId);
    case 'PAYMENT':
      return paymentApi.getDeletePreview(entityId);
    case 'RECEIPT':
      return receiptApi.getDeletePreview(entityId);
  }
}

function executeSoftDelete(
  entityType: DeletableEntityType,
  entityId: number,
  payload: DeleteTransactionRequest
): Promise<DeleteResult> {
  switch (entityType) {
    case 'KEGIATAN':
      return kegiatanApi.softDelete(entityId, payload);
    case 'PENAWARAN':
      return penawaranApi.softDelete(entityId, payload);
    case 'INVOICE':
      return invoiceApi.softDelete(entityId, payload);
    case 'PAYMENT':
      return paymentApi.softDelete(entityId, payload);
    case 'RECEIPT':
      return receiptApi.softDelete(entityId, payload);
  }
}

function extractApiError(error: unknown): {
  status?: number;
  code?: string;
  message: string;
} {
  if (axios.isAxiosError<ApiResponse<unknown>>(error)) {
    const status = error.response?.status;
    const data = error.response?.data;
    const fieldMessage = data?.errors?.[0]?.message;
    return {
      status,
      code: data?.code,
      message:
        data?.message ||
        fieldMessage ||
        'Terjadi kesalahan saat memproses permintaan. Silakan coba lagi.',
    };
  }
  if (error instanceof Error && error.message) {
    return { message: error.message };
  }
  return {
    message: 'Terjadi kesalahan yang tidak diketahui. Silakan coba lagi.',
  };
}

interface ImpactListSectionProps {
  title: string;
  items: DeleteImpactItem[];
  usePaymentStatus?: boolean;
  muted?: boolean;
}

const ImpactListSection: React.FC<ImpactListSectionProps> = ({
  title,
  items,
  usePaymentStatus = false,
  muted = false,
}) => {
  if (items.length === 0) return null;

  return (
    <div className="space-y-1.5">
      <div className="flex items-center justify-between">
        <p className="text-xs font-semibold text-slate-700 dark:text-slate-300">
          {title}
        </p>
        <span className="text-xs font-medium text-slate-500 dark:text-slate-400 tabular-nums">
          {items.length} dokumen
        </span>
      </div>
      <ul className="divide-y divide-slate-200 dark:divide-slate-700/80 rounded-lg border border-slate-200 dark:border-slate-700/80 bg-white dark:bg-slate-900">
        {items.map((item) => {
          const badgeStatus =
            usePaymentStatus && item.paymentStatus
              ? item.paymentStatus
              : item.status;
          return (
            <li
              key={item.id}
              className={cn(
                'flex items-center justify-between gap-2 px-3 py-2 text-xs',
                muted && 'opacity-75'
              )}
            >
              <div className="flex items-center gap-2 min-w-0">
                <span className="font-mono font-semibold text-slate-800 dark:text-slate-100 truncate">
                  {item.number}
                </span>
                {badgeStatus && <StatusBadge status={badgeStatus} size="sm" />}
              </div>
              <span className="font-semibold text-slate-900 dark:text-slate-100 tabular-nums shrink-0">
                {formatRupiah(item.amount)}
              </span>
            </li>
          );
        })}
      </ul>
    </div>
  );
};

export const TransactionDeleteModal: React.FC<TransactionDeleteModalProps> = ({
  isOpen,
  entityType,
  entityId,
  entityNumber,
  onClose,
  onDeleted,
}) => {
  const queryClient = useQueryClient();
  const titleId = useId();
  const reasonId = useId();
  const passwordId = useId();
  const passwordErrorId = useId();
  const formId = useId();

  const passwordInputRef = useRef<HTMLInputElement | null>(null);
  const dialogRef = useRef<HTMLDivElement | null>(null);

  const [cascadeMode, setCascadeMode] = useState<DeleteCascadeMode>('DETACH_ONLY');
  const [reason, setReason] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const {
    data: preview,
    isLoading: isPreviewLoading,
    isError: isPreviewError,
    error: previewError,
    refetch: refetchPreview,
  } = useQuery({
    queryKey: ['transactionDeletePreview', entityType, entityId],
    queryFn: () => fetchDeletePreview(entityType, entityId as number),
    enabled: isOpen && entityId !== null,
    staleTime: 0,
    gcTime: 0,
    retry: false,
  });

  const deleteMutation = useMutation({
    mutationFn: (payload: DeleteTransactionRequest) =>
      executeSoftDelete(entityType, entityId as number, payload),
    onSuccess: (result) => {
      INVALIDATE_AFTER_DELETE_KEYS.forEach((queryKey) => {
        void queryClient.invalidateQueries({ queryKey });
      });
      onDeleted(result);
    },
    onError: (err) => {
      const parsed = extractApiError(err);
      if (parsed.code === 'INVALID_CONFIRMATION_PASSWORD') {
        setPassword('');
        setPasswordError(
          parsed.message || 'Kata sandi Operator tidak sesuai. Silakan coba lagi.'
        );
        setSubmitError(null);
        requestAnimationFrame(() => {
          passwordInputRef.current?.focus();
        });
        return;
      }
      setPasswordError(null);
      setSubmitError(parsed.message);
    },
  });

  const isSubmitting = deleteMutation.isPending;

  // Reset form state and move focus into dialog whenever modal opens or target entity changes
  useEffect(() => {
    if (isOpen) {
      setReason('');
      setPassword('');
      setShowPassword(false);
      setPasswordError(null);
      setSubmitError(null);
      setCascadeMode('DETACH_ONLY');
      requestAnimationFrame(() => {
        dialogRef.current?.focus();
      });
    }
  }, [isOpen, entityType, entityId]);

  // Sync default cascadeMode once preview loads
  useEffect(() => {
    if (preview?.defaultMode) {
      setCascadeMode(preview.defaultMode);
    }
  }, [preview?.defaultMode, preview?.entityId]);

  // Body scroll lock & Escape key handling
  useEffect(() => {
    if (!isOpen) return;

    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !isSubmitting) {
        event.preventDefault();
        onClose();
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => {
      document.body.style.overflow = previousOverflow;
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [isOpen, isSubmitting, onClose]);

  if (!isOpen || entityId === null) {
    return null;
  }

  const trimmedReason = reason.trim();
  const isReasonValid =
    trimmedReason.length >= MIN_REASON_LENGTH &&
    trimmedReason.length <= MAX_REASON_LENGTH;
  const isPasswordFilled = password.length > 0;
  const canSubmit =
    Boolean(preview?.canDelete) &&
    !isPreviewLoading &&
    !isPreviewError &&
    isReasonValid &&
    isPasswordFilled &&
    !isSubmitting;

  const isBlocked = Boolean(preview && !preview.canDelete);
  const displayNumber = preview?.entityNumber || entityNumber || `#${entityId}`;

  const affectedKegiatan = preview?.affectedKegiatan ?? [];
  const affectedPenawaran = preview?.affectedPenawaran ?? [];

  const hasAffectedItems = Boolean(
    preview &&
      (affectedKegiatan.length > 0 ||
        affectedPenawaran.length > 0 ||
        preview.affectedAddendums.length > 0 ||
        preview.affectedInvoices.length > 0 ||
        preview.affectedPayments.length > 0 ||
        preview.affectedReceipts.length > 0 ||
        preview.directDepositRefundAmount > 0)
  );

  const hasWarnings = Boolean(
    preview &&
      (preview.warnings.length > 0 ||
        preview.sharedPaymentExternalInvoices.length > 0)
  );

  const isDetachModeSelected =
    Boolean(preview?.supportsModeSelection) && cascadeMode === 'DETACH_ONLY';

  const handleSubmit = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!canSubmit || !preview) return;

    setPasswordError(null);
    setSubmitError(null);

    const payload: DeleteTransactionRequest = {
      password,
      reason: trimmedReason,
      cascadeMode: preview.supportsModeSelection
        ? cascadeMode
        : preview.defaultMode,
    };

    deleteMutation.mutate(payload);
  };

  const handleBackdropClick = (event: React.MouseEvent<HTMLDivElement>) => {
    if (event.target === event.currentTarget && !isSubmitting) {
      onClose();
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/60"
      onClick={handleBackdropClick}
    >
      <div
        ref={dialogRef}
        tabIndex={-1}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        className="bg-white dark:bg-slate-900 w-full max-w-xl rounded-xl border border-slate-200 dark:border-slate-800 shadow-xl flex flex-col max-h-[90vh] overflow-hidden focus:outline-none"
      >
        {/* Sticky Header */}
        <div className="bg-white dark:bg-slate-900 border-b border-slate-200 dark:border-slate-800 px-5 py-4 flex items-start justify-between gap-3 shrink-0">
          <div className="flex items-start gap-3 min-w-0">
            <div className="w-9 h-9 rounded-lg bg-red-50 dark:bg-red-950/60 border border-red-200 dark:border-red-900 flex items-center justify-center text-red-600 dark:text-red-400 shrink-0 mt-0.5">
              <Trash2 className="w-4 h-4" />
            </div>
            <div className="min-w-0 space-y-1">
              <h2
                id={titleId}
                className="text-base font-bold text-slate-900 dark:text-slate-100 leading-tight"
              >
                {ENTITY_TITLES[entityType]}
              </h2>
              <div className="flex flex-wrap items-center gap-2 text-xs">
                <span className="font-mono font-semibold text-slate-700 dark:text-slate-300">
                  {displayNumber}
                </span>
                {preview?.entityStatus && (
                  <StatusBadge status={preview.entityStatus} size="sm" />
                )}
                {preview && (
                  <span className="font-semibold text-slate-900 dark:text-slate-100 tabular-nums">
                    {formatRupiah(preview.entityAmount)}
                  </span>
                )}
              </div>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            aria-label="Tutup modal"
            className="p-2 -mr-1 -mt-1 rounded-lg text-slate-500 hover:text-slate-800 hover:bg-slate-100 dark:text-slate-400 dark:hover:text-slate-100 dark:hover:bg-slate-800 focus:outline-none focus:ring-2 focus:ring-slate-400 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Scrollable Body */}
        <form
          id={formId}
          onSubmit={handleSubmit}
          className="flex-1 overflow-y-auto px-5 py-4 space-y-4"
        >
          {/* Loading Skeleton */}
          {isPreviewLoading && (
            <div className="space-y-3" aria-busy="true" aria-label="Memuat ringkasan dampak penghapusan">
              <div className="h-4 w-44 rounded bg-slate-200 dark:bg-slate-800 animate-pulse" />
              <div className="rounded-lg border border-slate-200 dark:border-slate-800 p-3.5 space-y-2.5">
                <div className="h-3.5 w-32 rounded bg-slate-200 dark:bg-slate-800 animate-pulse" />
                <div className="h-9 w-full rounded-lg bg-slate-200 dark:bg-slate-800 animate-pulse" />
                <div className="h-9 w-full rounded-lg bg-slate-200 dark:bg-slate-800 animate-pulse" />
              </div>
              <div className="h-20 w-full rounded-lg bg-slate-200 dark:bg-slate-800 animate-pulse" />
              <div className="h-10 w-full rounded-lg bg-slate-200 dark:bg-slate-800 animate-pulse" />
            </div>
          )}

          {/* Preview Fetch Error */}
          {!isPreviewLoading && isPreviewError && (
            <div
              role="alert"
              className="rounded-lg border border-red-200 dark:border-red-900 bg-red-50 dark:bg-red-950/50 p-4 space-y-3"
            >
              <div className="flex items-start gap-2.5">
                <AlertCircle className="w-4 h-4 text-red-600 dark:text-red-400 shrink-0 mt-0.5" />
                <div className="space-y-1 text-xs">
                  <p className="font-semibold text-red-800 dark:text-red-200">
                    Gagal memuat pratinjau dampak penghapusan
                  </p>
                  <p className="text-red-700 dark:text-red-300">
                    {extractApiError(previewError).message}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => void refetchPreview()}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold bg-white dark:bg-slate-900 text-red-700 dark:text-red-300 border border-red-300 dark:border-red-800 hover:bg-red-100 dark:hover:bg-red-950 focus:outline-none focus:ring-2 focus:ring-red-500 transition-colors"
              >
                <RefreshCw className="w-3.5 h-3.5" />
                Coba Lagi
              </button>
            </div>
          )}

          {/* Loaded Preview Content */}
          {!isPreviewLoading && !isPreviewError && preview && (
            <>
              {/* Blocker Callout */}
              {isBlocked && (
                <div
                  role="alert"
                  className="rounded-lg border border-red-300 dark:border-red-800 bg-red-50 dark:bg-red-950/50 p-3.5 space-y-2"
                >
                  <div className="flex items-center gap-2 text-red-800 dark:text-red-200">
                    <ShieldAlert className="w-4 h-4 shrink-0" />
                    <h3 className="text-xs font-bold uppercase tracking-wide">
                      Transaksi tidak dapat dihapus
                    </h3>
                  </div>
                  <ul className="list-disc pl-5 space-y-1 text-xs text-red-800 dark:text-red-200">
                    {preview.blockers.length > 0 ? (
                      preview.blockers.map((blocker, idx) => (
                        <li key={idx}>{blocker}</li>
                      ))
                    ) : (
                      <li>Transaksi ini memiliki ketergantungan yang menghalangi penghapusan.</li>
                    )}
                  </ul>
                </div>
              )}

              {/* Cascade Mode Selector (SPH / Kegiatan) */}
              {preview.supportsModeSelection && (
                <fieldset
                  disabled={isBlocked || isSubmitting}
                  className="space-y-2"
                >
                  <legend className="text-xs font-semibold text-slate-800 dark:text-slate-200">
                    {entityType === 'KEGIATAN'
                      ? 'Mode penghapusan Kegiatan'
                      : 'Mode penghapusan SPH'}
                  </legend>
                  <div className="grid grid-cols-1 gap-2.5">
                    <label
                      className={cn(
                        'flex items-start gap-3 rounded-lg border p-3.5 transition-colors cursor-pointer',
                        cascadeMode === 'DETACH_ONLY'
                          ? 'border-slate-900 dark:border-slate-100 bg-slate-50 dark:bg-slate-800/70'
                          : 'border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 hover:border-slate-300 dark:hover:border-slate-600',
                        (isBlocked || isSubmitting) && 'opacity-60 cursor-not-allowed'
                      )}
                    >
                      <input
                        type="radio"
                        name="deleteCascadeMode"
                        value="DETACH_ONLY"
                        checked={cascadeMode === 'DETACH_ONLY'}
                        onChange={() => setCascadeMode('DETACH_ONLY')}
                        className="mt-0.5 h-4 w-4 accent-slate-900 dark:accent-slate-100 shrink-0"
                      />
                      <div className="space-y-0.5 text-xs">
                        <p className="font-semibold text-slate-900 dark:text-slate-100">
                          {entityType === 'KEGIATAN'
                            ? 'Hapus Kegiatan saja'
                            : 'Hapus SPH saja'}
                        </p>
                        <p className="text-slate-600 dark:text-slate-400">
                          {entityType === 'KEGIATAN'
                            ? 'SPH & Faktur terkait tetap aman, hanya tautan ke Kegiatan dilepas.'
                            : 'Faktur & pembayaran tetap aman di laporan keuangan, hanya tautan ke SPH dilepas.'}
                        </p>
                      </div>
                    </label>

                    <label
                      className={cn(
                        'flex items-start gap-3 rounded-lg border p-3.5 transition-colors cursor-pointer',
                        cascadeMode === 'CASCADE_ALL'
                          ? 'border-red-600 dark:border-red-500 bg-red-50/70 dark:bg-red-950/40'
                          : 'border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 hover:border-slate-300 dark:hover:border-slate-600',
                        (isBlocked || isSubmitting) && 'opacity-60 cursor-not-allowed'
                      )}
                    >
                      <input
                        type="radio"
                        name="deleteCascadeMode"
                        value="CASCADE_ALL"
                        checked={cascadeMode === 'CASCADE_ALL'}
                        onChange={() => setCascadeMode('CASCADE_ALL')}
                        className="mt-0.5 h-4 w-4 accent-red-600 shrink-0"
                      />
                      <div className="space-y-0.5 text-xs">
                        <p className="font-semibold text-slate-900 dark:text-slate-100">
                          {entityType === 'KEGIATAN'
                            ? 'Hapus Kegiatan beserta SPH & Faktur terkait'
                            : 'Hapus SPH beserta Faktur & Pembayaran terkait'}
                        </p>
                        <p className="text-slate-600 dark:text-slate-400">
                          {entityType === 'KEGIATAN'
                            ? 'Seluruh SPH, Faktur, Pembayaran, & Kwitansi yang terhubung ikut dihapus.'
                            : 'Seluruh rangkaian dokumen & mutasi pembayarannya ikut dihapus dari laporan keuangan.'}
                        </p>
                      </div>
                    </label>
                  </div>
                </fieldset>
              )}

              {/* Impact Summary */}
              {hasAffectedItems ? (
                <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-800/50 p-3.5 space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <h3 className="text-xs font-bold uppercase tracking-wide text-slate-700 dark:text-slate-300">
                      Ringkasan Dampak
                    </h3>
                    {preview.supportsModeSelection && (
                      <span
                        className={cn(
                          'text-[11px] font-semibold px-2 py-0.5 rounded border',
                          isDetachModeSelected
                            ? 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 border-slate-300 dark:border-slate-700'
                            : 'bg-red-50 dark:bg-red-950/60 text-red-700 dark:text-red-300 border-red-200 dark:border-red-900'
                        )}
                      >
                        {isDetachModeSelected
                          ? entityType === 'KEGIATAN'
                            ? 'SPH & Faktur dilepas (tidak dihapus)'
                            : 'Faktur dilepas (tidak dihapus)'
                          : 'Dokumen terkait ikut dihapus'}
                      </span>
                    )}
                  </div>

                  <ImpactListSection
                    title="Kegiatan Terkait (Otomatis Dihapus)"
                    items={affectedKegiatan}
                  />
                  <ImpactListSection
                    title={
                      isDetachModeSelected
                        ? 'SPH Terkait (Tautan Dilepas)'
                        : 'SPH Terdampak'
                    }
                    items={affectedPenawaran}
                    muted={isDetachModeSelected}
                  />
                  <ImpactListSection
                    title="Adendum Terkait"
                    items={preview.affectedAddendums}
                  />
                  <ImpactListSection
                    title={
                      isDetachModeSelected
                        ? 'Faktur Terkait (Tautan Dilepas)'
                        : 'Faktur Terdampak'
                    }
                    items={preview.affectedInvoices}
                    usePaymentStatus
                    muted={isDetachModeSelected}
                  />
                  <ImpactListSection
                    title={
                      isDetachModeSelected
                        ? 'Pembayaran Terkait (Tetap Aman)'
                        : 'Pembayaran Terdampak'
                    }
                    items={preview.affectedPayments}
                    muted={isDetachModeSelected}
                  />
                  <ImpactListSection
                    title={
                      isDetachModeSelected
                        ? 'Kwitansi Terkait (Tetap Aman)'
                        : 'Kwitansi Terdampak'
                    }
                    items={preview.affectedReceipts}
                    muted={isDetachModeSelected}
                  />

                  {preview.directDepositRefundAmount > 0 && !isDetachModeSelected && (
                    <div className="flex items-center gap-2.5 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2.5 text-xs text-slate-800 dark:text-slate-200">
                      <Wallet className="w-4 h-4 text-emerald-600 dark:text-emerald-400 shrink-0" />
                      <p>
                        Saldo deposit{' '}
                        <span className="font-bold tabular-nums text-slate-900 dark:text-white">
                          {formatRupiah(preview.directDepositRefundAmount)}
                        </span>{' '}
                        akan dikembalikan ke customer.
                      </p>
                    </div>
                  )}
                </div>
              ) : (
                !isBlocked && (
                  <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-800/50 px-3.5 py-2.5 text-xs text-slate-600 dark:text-slate-300">
                    Tidak ada dokumen turunan lain yang terdampak penghapusan ini.
                  </div>
                )
              )}

              {/* Amber Warning Callout */}
              {hasWarnings && (
                <div
                  role="note"
                  className="rounded-lg border border-amber-300 dark:border-amber-800 bg-amber-50 dark:bg-amber-950/40 p-3.5 space-y-2.5"
                >
                  <div className="flex items-center gap-2 text-amber-900 dark:text-amber-200">
                    <AlertTriangle className="w-4 h-4 shrink-0" />
                    <h3 className="text-xs font-bold uppercase tracking-wide">
                      Peringatan Dampak
                    </h3>
                  </div>

                  {preview.warnings.length > 0 && (
                    <ul className="list-disc pl-5 space-y-1 text-xs text-amber-900 dark:text-amber-200">
                      {preview.warnings.map((warning, idx) => (
                        <li key={idx}>{warning}</li>
                      ))}
                    </ul>
                  )}

                  {preview.sharedPaymentExternalInvoices.length > 0 && (
                    <div className="space-y-1.5 pt-1">
                      <p className="text-xs font-semibold text-amber-900 dark:text-amber-200">
                        Pembayaran yang terdampak juga dialokasikan ke faktur lain. Status pembayaran faktur berikut akan berubah:
                      </p>
                      <ul className="divide-y divide-amber-200 dark:divide-amber-900/70 rounded-lg border border-amber-200 dark:border-amber-900 bg-white dark:bg-slate-900">
                        {preview.sharedPaymentExternalInvoices.map((inv) => (
                          <li
                            key={inv.id}
                            className="flex items-center justify-between gap-2 px-3 py-2 text-xs"
                          >
                            <div className="flex items-center gap-2 min-w-0">
                              <span className="font-mono font-semibold text-slate-800 dark:text-slate-100 truncate">
                                {inv.number}
                              </span>
                              <StatusBadge
                                status={inv.paymentStatus || inv.status}
                                size="sm"
                              />
                            </div>
                            <span className="font-semibold text-slate-900 dark:text-slate-100 tabular-nums shrink-0">
                              {formatRupiah(inv.amount)}
                            </span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}
                </div>
              )}

              {/* General Submit Error Banner (409 Conflict, 500, etc.) */}
              {submitError && (
                <div
                  role="alert"
                  className="rounded-lg border border-red-300 dark:border-red-800 bg-red-50 dark:bg-red-950/50 px-3.5 py-2.5 flex items-start gap-2.5 text-xs text-red-800 dark:text-red-200"
                >
                  <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-red-600 dark:text-red-400" />
                  <span>{submitError}</span>
                </div>
              )}

              {/* Mandatory Reason Field */}
              <div className="space-y-1.5">
                <div className="flex items-center justify-between gap-2">
                  <label
                    htmlFor={reasonId}
                    className="block text-xs font-semibold text-slate-800 dark:text-slate-200"
                  >
                    Alasan penghapusan <span className="text-red-600 dark:text-red-400">*</span>
                  </label>
                  <span
                    className={cn(
                      'text-[11px] tabular-nums',
                      trimmedReason.length > 0 && trimmedReason.length < MIN_REASON_LENGTH
                        ? 'text-red-600 dark:text-red-400 font-medium'
                        : 'text-slate-500 dark:text-slate-400'
                    )}
                  >
                    {trimmedReason.length}/{MAX_REASON_LENGTH}
                  </span>
                </div>
                <textarea
                  id={reasonId}
                  rows={3}
                  maxLength={MAX_REASON_LENGTH}
                  value={reason}
                  onChange={(e) => {
                    setReason(e.target.value);
                    if (submitError) setSubmitError(null);
                  }}
                  disabled={isBlocked || isSubmitting}
                  placeholder="Contoh: Salah input nominal / proyek dibatalkan klien"
                  className={cn(
                    'w-full rounded-lg border px-3 py-2 text-sm text-slate-900 dark:text-slate-100 bg-white dark:bg-slate-950 placeholder:text-slate-400 dark:placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors resize-none',
                    trimmedReason.length > 0 && trimmedReason.length < MIN_REASON_LENGTH
                      ? 'border-red-400 dark:border-red-700 focus:ring-red-500/30 focus:border-red-600'
                      : 'border-slate-300 dark:border-slate-700 focus:ring-slate-400/30 focus:border-slate-500',
                    (isBlocked || isSubmitting) &&
                      'bg-slate-100 dark:bg-slate-800/60 text-slate-500 cursor-not-allowed'
                  )}
                />
                {!isBlocked &&
                  trimmedReason.length > 0 &&
                  trimmedReason.length < MIN_REASON_LENGTH && (
                    <p className="text-xs text-red-600 dark:text-red-400">
                      Alasan penghapusan minimal {MIN_REASON_LENGTH} karakter (kurang{' '}
                      {MIN_REASON_LENGTH - trimmedReason.length} karakter).
                    </p>
                  )}
              </div>

              {/* Operator Password Field */}
              <div className="space-y-1.5">
                <label
                  htmlFor={passwordId}
                  className="block text-xs font-semibold text-slate-800 dark:text-slate-200"
                >
                  Kata sandi Operator <span className="text-red-600 dark:text-red-400">*</span>
                </label>
                <div className="relative">
                  <input
                    ref={passwordInputRef}
                    id={passwordId}
                    type={showPassword ? 'text' : 'password'}
                    autoComplete="current-password"
                    value={password}
                    onChange={(e) => {
                      setPassword(e.target.value);
                      if (passwordError) setPasswordError(null);
                      if (submitError) setSubmitError(null);
                    }}
                    disabled={isBlocked || isSubmitting}
                    aria-invalid={passwordError ? 'true' : undefined}
                    aria-describedby={passwordError ? passwordErrorId : undefined}
                    placeholder="Masukkan kata sandi akun Anda untuk konfirmasi"
                    className={cn(
                      'w-full rounded-lg border pl-3 pr-10 py-2 text-sm text-slate-900 dark:text-slate-100 bg-white dark:bg-slate-950 placeholder:text-slate-400 dark:placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors',
                      passwordError
                        ? 'border-red-500 dark:border-red-600 focus:ring-red-500/30 focus:border-red-600'
                        : 'border-slate-300 dark:border-slate-700 focus:ring-slate-400/30 focus:border-slate-500',
                      (isBlocked || isSubmitting) &&
                        'bg-slate-100 dark:bg-slate-800/60 text-slate-500 cursor-not-allowed'
                    )}
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword((prev) => !prev)}
                    disabled={isBlocked || isSubmitting}
                    aria-label={
                      showPassword
                        ? 'Sembunyikan kata sandi'
                        : 'Tampilkan kata sandi'
                    }
                    className="absolute inset-y-0 right-0 px-3 flex items-center text-slate-500 hover:text-slate-700 dark:text-slate-400 dark:hover:text-slate-200 focus:outline-none focus:text-slate-900 dark:focus:text-white disabled:opacity-50 disabled:cursor-not-allowed"
                  >
                    {showPassword ? (
                      <EyeOff className="w-4 h-4" />
                    ) : (
                      <Eye className="w-4 h-4" />
                    )}
                  </button>
                </div>
                {passwordError && (
                  <p
                    id={passwordErrorId}
                    role="alert"
                    className="text-xs font-medium text-red-600 dark:text-red-400 flex items-center gap-1.5"
                  >
                    <AlertCircle className="w-3.5 h-3.5 shrink-0" />
                    <span>{passwordError}</span>
                  </p>
                )}
              </div>
            </>
          )}
        </form>

        {/* Sticky Footer */}
        <div className="bg-white dark:bg-slate-900 border-t border-slate-200 dark:border-slate-800 px-5 py-3.5 flex items-center justify-end gap-2.5 shrink-0">
          {isBlocked ? (
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 rounded-lg text-sm font-semibold bg-slate-900 hover:bg-slate-800 dark:bg-slate-100 dark:hover:bg-white text-white dark:text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-500 transition-colors"
            >
              Tutup
            </button>
          ) : (
            <>
              <button
                type="button"
                onClick={onClose}
                disabled={isSubmitting}
                className="px-4 py-2 rounded-lg text-sm font-semibold border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 focus:outline-none focus:ring-2 focus:ring-slate-400 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
              >
                Batal
              </button>
              <button
                type="submit"
                form={formId}
                disabled={!canSubmit}
                className="inline-flex items-center justify-center gap-2 px-4 py-2 rounded-lg text-sm font-semibold bg-red-600 hover:bg-red-700 text-white focus:outline-none focus:ring-2 focus:ring-red-500 focus:ring-offset-1 dark:focus:ring-offset-slate-900 disabled:bg-red-600/50 dark:disabled:bg-red-900/50 disabled:text-white/80 disabled:cursor-not-allowed transition-colors min-w-[116px]"
              >
                {isSubmitting ? (
                  <>
                    <Loader2 className="w-4 h-4 animate-spin" />
                    <span>Menghapus...</span>
                  </>
                ) : (
                  <span>Hapus Data</span>
                )}
              </button>
            </>
          )}
        </div>
      </div>
    </div>
  );
};

export default TransactionDeleteModal;
