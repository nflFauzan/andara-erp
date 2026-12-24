export type DeletableEntityType = 'KEGIATAN' | 'PENAWARAN' | 'INVOICE' | 'PAYMENT' | 'RECEIPT';

export type DeleteCascadeMode = 'DETACH_ONLY' | 'CASCADE_ALL';

export interface DeleteTransactionRequest {
  password: string;
  reason: string;
  cascadeMode?: DeleteCascadeMode;
}

export interface DeleteImpactItem {
  id: number;
  number: string;
  status: string;
  paymentStatus?: string | null;
  amount: number;
  paidAmount?: number | null;
}

export interface DeleteImpactPreview {
  entityType: DeletableEntityType;
  entityId: number;
  entityNumber: string;
  entityStatus: string;
  entityAmount: number;
  canDelete: boolean;
  blockers: string[];
  warnings: string[];
  supportsModeSelection: boolean;
  defaultMode: DeleteCascadeMode;
  affectedKegiatan?: DeleteImpactItem[];
  affectedPenawaran?: DeleteImpactItem[];
  affectedAddendums: DeleteImpactItem[];
  affectedInvoices: DeleteImpactItem[];
  affectedPayments: DeleteImpactItem[];
  affectedReceipts: DeleteImpactItem[];
  sharedPaymentExternalInvoices: DeleteImpactItem[];
  directDepositRefundAmount: number;
}

export interface DeleteResult {
  deletedEntityType: DeletableEntityType;
  deletedEntityId: number;
  deletedEntityNumber: string;
  cascadeMode: DeleteCascadeMode;
  cascadedCount: {
    kegiatan?: number;
    penawaran?: number;
    addendums: number;
    invoices: number;
    payments: number;
    receipts: number;
  };
  detachedInvoicesCount: number;
}
