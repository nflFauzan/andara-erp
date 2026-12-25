package com.andara.erp.service;

import com.andara.erp.common.exception.AppException;
import com.andara.erp.common.exception.ErrorCode;
import com.andara.erp.dto.delete.DeleteCascadeMode;
import com.andara.erp.dto.delete.DeleteImpactItemDTO;
import com.andara.erp.dto.delete.DeleteImpactPreviewDTO;
import com.andara.erp.dto.delete.DeleteResultDTO;
import com.andara.erp.dto.delete.DeleteTransactionRequest;
import com.andara.erp.entity.*;
import com.andara.erp.repository.*;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class TransactionDeleteService {

    private static final String AUTO_CREATED_KEGIATAN_DESC_PREFIX = "Didaftarkan otomatis melalui SPH ";

    private final OperatorPasswordVerifier operatorPasswordVerifier;
    private final DepositService depositService;
    private final AuditLogService auditLogService;
    private final ReceiptRepository receiptRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceDetailRepository invoiceDetailRepository;
    private final PenawaranRepository penawaranRepository;
    private final KegiatanRepository kegiatanRepository;
    private final CustomerRepository customerRepository;
    private final DepositTransactionRepository depositTransactionRepository;
    private final EntityManager entityManager;

    public TransactionDeleteService(
            OperatorPasswordVerifier operatorPasswordVerifier,
            DepositService depositService,
            AuditLogService auditLogService,
            ReceiptRepository receiptRepository,
            PaymentRepository paymentRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            InvoiceRepository invoiceRepository,
            InvoiceDetailRepository invoiceDetailRepository,
            PenawaranRepository penawaranRepository,
            KegiatanRepository kegiatanRepository,
            CustomerRepository customerRepository,
            DepositTransactionRepository depositTransactionRepository,
            EntityManager entityManager
    ) {
        this.operatorPasswordVerifier = operatorPasswordVerifier;
        this.depositService = depositService;
        this.auditLogService = auditLogService;
        this.receiptRepository = receiptRepository;
        this.paymentRepository = paymentRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceDetailRepository = invoiceDetailRepository;
        this.penawaranRepository = penawaranRepository;
        this.kegiatanRepository = kegiatanRepository;
        this.customerRepository = customerRepository;
        this.depositTransactionRepository = depositTransactionRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public DeleteImpactPreviewDTO previewDeleteReceipt(Long receiptId) {
        Receipt receipt = receiptRepository.findByIdAndDeletedAtIsNull(receiptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Kwitansi tidak ditemukan"));

        DeleteImpactPreviewDTO preview = new DeleteImpactPreviewDTO();
        preview.setEntityType("RECEIPT");
        preview.setEntityId(receipt.getId());
        preview.setEntityNumber(receipt.getNumber());
        preview.setEntityStatus(receipt.getStatus() != null ? receipt.getStatus().name() : null);
        preview.setEntityAmount(receipt.getAmount());
        preview.setCanDelete(true);
        preview.setSupportsModeSelection(false);
        preview.setDefaultMode(DeleteCascadeMode.CASCADE_ALL);
        return preview;
    }

    @Transactional
    public DeleteResultDTO softDeleteReceipt(Long receiptId, DeleteTransactionRequest request, String username) {
        String reason = verifyOperatorAndReason(request, username);

        Receipt receipt = receiptRepository.findByIdAndDeletedAtIsNull(receiptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Kwitansi tidak ditemukan"));

        ReceiptStatus prevStatus = receipt.getStatus();
        OffsetDateTime now = OffsetDateTime.now();

        receipt.setStatus(ReceiptStatus.CANCELLED);
        receipt.setDeletedAt(now);
        receipt.setDeletedBy(username);
        receipt.setDeleteReason(reason);
        receiptRepository.save(receipt);

        auditLogService.log(
                "SOFT_DELETE_RECEIPT",
                "RECEIPT",
                receipt.getId(),
                "Status: " + prevStatus,
                "Kwitansi " + receipt.getNumber() + " dihapus oleh " + username + ". Alasan: " + reason
        );

        return new DeleteResultDTO(
                "RECEIPT",
                receipt.getId(),
                receipt.getNumber(),
                DeleteCascadeMode.CASCADE_ALL,
                new DeleteResultDTO.CascadedCountDTO(0, 0, 0, 0),
                0
        );
    }

    @Transactional(readOnly = true)
    public DeleteImpactPreviewDTO previewDeletePayment(Long paymentId) {
        Payment payment = paymentRepository.findByIdAndDeletedAtIsNull(paymentId)
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND, "Pembayaran tidak ditemukan"));

        DeleteImpactPreviewDTO preview = new DeleteImpactPreviewDTO();
        preview.setEntityType("PAYMENT");
        preview.setEntityId(payment.getId());
        preview.setEntityNumber(payment.getNumber());
        preview.setEntityStatus(payment.getStatus() != null ? payment.getStatus().name() : null);
        preview.setEntityAmount(payment.getAmount());
        preview.setCanDelete(true);
        preview.setSupportsModeSelection(false);
        preview.setDefaultMode(DeleteCascadeMode.CASCADE_ALL);

        if (payment.getStatus() == PaymentStatus.CONFIRMED) {
            List<PaymentAllocation> allocations = paymentAllocationRepository.findByPaymentId(payment.getId());
            Map<Long, Invoice> affectedInvoiceMap = new LinkedHashMap<>();
            for (PaymentAllocation allocation : allocations) {
                Invoice inv = allocation.getInvoice();
                if (inv != null && !inv.isDeleted()) {
                    affectedInvoiceMap.putIfAbsent(inv.getId(), inv);
                }
            }

            List<DeleteImpactItemDTO> affectedInvoices = new ArrayList<>();
            for (Invoice inv : affectedInvoiceMap.values()) {
                affectedInvoices.add(toInvoiceImpactItem(inv));
            }
            preview.setAffectedInvoices(affectedInvoices);

            if (!affectedInvoices.isEmpty()) {
                preview.getWarnings().add(
                        "Status pembayaran pada " + affectedInvoices.size()
                                + " faktur terkait akan dikembalikan menjadi SEBAGIAN DIBAYAR atau BELUM BAYAR."
                );
            }

            BigDecimal excess = nonNull(payment.getExcessAmount());
            if (excess.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal currentDeposit = depositService.getDepositBalance(payment.getCustomer().getId());
                BigDecimal depositAmount = nonNull(payment.getDepositAmount());
                if (currentDeposit.add(depositAmount).compareTo(excess) < 0) {
                    preview.setCanDelete(false);
                    preview.getBlockers().add(
                            "Tidak dapat menghapus pembayaran: Kelebihan deposit Rp " + excess
                                    + " telah digunakan pada transaksi lain."
                    );
                }
            }
        }

        receiptRepository.findByPaymentIdAndDeletedAtIsNull(payment.getId())
                .ifPresent(receipt -> preview.getAffectedReceipts().add(toReceiptImpactItem(receipt)));

        return preview;
    }

    @Transactional
    public DeleteResultDTO softDeletePayment(Long paymentId, DeleteTransactionRequest request, String username) {
        String reason = verifyOperatorAndReason(request, username);

        Payment payment = paymentRepository.findByIdAndDeletedAtIsNull(paymentId)
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND, "Pembayaran tidak ditemukan"));

        Customer customer = customerRepository.findByIdForUpdate(payment.getCustomer().getId())
                .orElseThrow(() -> new AppException(ErrorCode.CUSTOMER_NOT_FOUND, "Customer tidak ditemukan"));

        // Refresh Payment under the customer pessimistic lock to prevent stale-cache double-reversal races
        entityManager.refresh(payment);
        if (payment.isDeleted()) {
            throw new AppException(ErrorCode.PAYMENT_NOT_FOUND, "Pembayaran tidak ditemukan");
        }

        PaymentStatus prevStatus = payment.getStatus();
        OffsetDateTime now = OffsetDateTime.now();

        validatePaymentsDepositReversalFeasibility(customer.getId(), List.of(payment), BigDecimal.ZERO);

        int receiptsDeleted = softDeletePaymentsWithReversal(
                customer,
                List.of(payment),
                Collections.emptySet(),
                null,
                reason,
                username,
                now
        );

        auditLogService.log(
                "SOFT_DELETE_PAYMENT",
                "PAYMENT",
                payment.getId(),
                "Status: " + prevStatus + ", Amount: Rp" + payment.getAmount(),
                "Pembayaran " + payment.getNumber() + " dihapus oleh " + username + ". Alasan: " + reason
        );

        return new DeleteResultDTO(
                "PAYMENT",
                payment.getId(),
                payment.getNumber(),
                DeleteCascadeMode.CASCADE_ALL,
                new DeleteResultDTO.CascadedCountDTO(0, 0, 0, receiptsDeleted),
                0
        );
    }

    @Transactional(readOnly = true)
    public DeleteImpactPreviewDTO previewDeleteInvoice(Long invoiceId) {
        Invoice invoice = invoiceRepository.findByIdAndDeletedAtIsNull(invoiceId)
                .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND, "Faktur tidak ditemukan"));

        InvoiceCascadeScope scope = analyzeInvoiceCascadeScope(List.of(invoice));

        DeleteImpactPreviewDTO preview = new DeleteImpactPreviewDTO();
        preview.setEntityType("INVOICE");
        preview.setEntityId(invoice.getId());
        preview.setEntityNumber(invoice.getNumber());
        preview.setEntityStatus(invoice.getStatus() != null ? invoice.getStatus().name() : null);
        preview.setEntityAmount(invoice.getTotalAmount());
        preview.setCanDelete(scope.blockers.isEmpty());
        preview.setBlockers(new ArrayList<>(scope.blockers));
        preview.setSupportsModeSelection(false);
        preview.setDefaultMode(DeleteCascadeMode.CASCADE_ALL);

        for (Invoice companion : scope.companionRetentionInvoices) {
            preview.getAffectedInvoices().add(toInvoiceImpactItem(companion));
        }
        for (Payment payment : scope.affectedPayments) {
            preview.getAffectedPayments().add(toPaymentImpactItem(payment));
        }
        for (Receipt receipt : scope.affectedReceipts) {
            preview.getAffectedReceipts().add(toReceiptImpactItem(receipt));
        }
        for (Invoice externalInv : scope.sharedPaymentExternalInvoices) {
            preview.getSharedPaymentExternalInvoices().add(toInvoiceImpactItem(externalInv));
        }
        preview.setDirectDepositRefundAmount(scope.totalDirectDepositRefundAmount);

        if (!scope.companionRetentionInvoices.isEmpty()) {
            preview.getWarnings().add(
                    "Faktur retensi pendamping (" + scope.companionRetentionInvoices.size()
                            + " faktur) akan ikut terhapus bersama faktur pelunasan ini."
            );
        }
        if (!scope.affectedPayments.isEmpty()) {
            preview.getWarnings().add(
                    "Terdapat " + scope.affectedPayments.size()
                            + " pembayaran aktif yang akan ikut terhapus dan dibatalkan."
            );
        }
        if (!scope.sharedPaymentExternalInvoices.isEmpty()) {
            preview.getWarnings().add(
                    "Pembayaran lintas faktur: status pembayaran pada " + scope.sharedPaymentExternalInvoices.size()
                            + " faktur lain akan ikut berubah."
            );
        }
        if (scope.totalDirectDepositRefundAmount.compareTo(BigDecimal.ZERO) > 0) {
            preview.getWarnings().add(
                    "Pemakaian deposit langsung Rp " + scope.totalDirectDepositRefundAmount
                            + " akan dikembalikan ke saldo deposit customer."
            );
        }

        return preview;
    }

    @Transactional
    public DeleteResultDTO softDeleteInvoice(Long invoiceId, DeleteTransactionRequest request, String username) {
        String reason = verifyOperatorAndReason(request, username);

        if (request != null && request.getCascadeMode() == DeleteCascadeMode.DETACH_ONLY) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Mode DETACH_ONLY tidak didukung untuk penghapusan faktur"
            );
        }

        Invoice invoice = invoiceRepository.findByIdAndDeletedAtIsNull(invoiceId)
                .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND, "Faktur tidak ditemukan"));

        // Pre-discover involved customers and acquire pessimistic locks in deterministic ID order
        List<Invoice> initialCompanions = invoiceRepository.findActiveByParentSettlementInvoiceId(invoice.getId());
        List<Invoice> initialInvoices = new ArrayList<>();
        initialInvoices.add(invoice);
        initialInvoices.addAll(initialCompanions);
        List<Long> initialInvoiceIds = initialInvoices.stream().map(Invoice::getId).toList();
        List<Payment> initialPayments = initialInvoiceIds.isEmpty()
                ? Collections.emptyList()
                : paymentRepository.findActivePaymentsByInvoiceIdIn(initialInvoiceIds);

        Map<Long, Customer> lockedCustomers = lockCustomersForInvoicesAndPayments(initialInvoices, initialPayments);

        // Refresh target invoice under customer pessimistic lock to prevent concurrent double-delete races
        entityManager.refresh(invoice);
        if (invoice.isDeleted()) {
            throw new AppException(ErrorCode.INVOICE_NOT_FOUND, "Faktur tidak ditemukan");
        }

        InvoiceStatus prevStatus = invoice.getStatus();
        OffsetDateTime now = OffsetDateTime.now();

        InvoiceCascadeExecutionResult cascadeResult = executeInvoiceCascadeSoftDelete(
                List.of(invoice),
                lockedCustomers,
                "Faktur " + invoice.getNumber(),
                false,
                reason,
                username,
                now
        );

        auditLogService.log(
                "SOFT_DELETE_INVOICE",
                "INVOICE",
                invoice.getId(),
                "Status: " + prevStatus + ", Total: Rp" + invoice.getTotalAmount(),
                "Faktur " + invoice.getNumber() + " dihapus oleh " + username + ". Alasan: " + reason
        );

        return new DeleteResultDTO(
                "INVOICE",
                invoice.getId(),
                invoice.getNumber(),
                DeleteCascadeMode.CASCADE_ALL,
                new DeleteResultDTO.CascadedCountDTO(
                        0,
                        cascadeResult.companionInvoicesDeleted,
                        cascadeResult.paymentsDeleted,
                        cascadeResult.receiptsDeleted
                ),
                0
        );
    }

    @Transactional(readOnly = true)
    public DeleteImpactPreviewDTO previewDeletePenawaran(Long penawaranId) {
        Penawaran penawaran = penawaranRepository.findByIdAndDeletedAtIsNull(penawaranId)
                .orElseThrow(() -> new AppException(ErrorCode.PENAWARAN_NOT_FOUND, "Penawaran tidak ditemukan"));

        List<Penawaran> addendums = penawaranRepository
                .findByParentPenawaranIdAndDeletedAtIsNullOrderByAddendumNumberIndexAsc(penawaran.getId());

        Set<Long> deletedPenawaranIds = collectPenawaranIds(penawaran, addendums);
        List<Invoice> linkedInvoices = invoiceRepository.findActiveByAnyPenawaranIdIn(deletedPenawaranIds);
        InvoiceCascadeScope invoiceScope = analyzeInvoiceCascadeScope(linkedInvoices);

        List<String> cascadeAllBlockers = new ArrayList<>();
        cascadeAllBlockers.addAll(detectMultiSphConsolidatedInvoiceBlockers(invoiceScope.allTargetInvoices, deletedPenawaranIds));
        cascadeAllBlockers.addAll(invoiceScope.blockers);

        boolean hasLinkedInvoices = !invoiceScope.allTargetInvoices.isEmpty();

        DeleteImpactPreviewDTO preview = new DeleteImpactPreviewDTO();
        preview.setEntityType("PENAWARAN");
        preview.setEntityId(penawaran.getId());
        preview.setEntityNumber(penawaran.getNumber());
        preview.setEntityStatus(penawaran.getStatus() != null ? penawaran.getStatus().name() : null);
        preview.setEntityAmount(penawaran.getTotalAmount());
        preview.setCanDelete(true);
        preview.setSupportsModeSelection(hasLinkedInvoices);
        preview.setDefaultMode(hasLinkedInvoices ? DeleteCascadeMode.DETACH_ONLY : DeleteCascadeMode.CASCADE_ALL);

        for (Penawaran addendum : addendums) {
            preview.getAffectedAddendums().add(toPenawaranImpactItem(addendum));
        }
        for (Invoice inv : invoiceScope.allTargetInvoices) {
            preview.getAffectedInvoices().add(toInvoiceImpactItem(inv));
        }
        for (Payment payment : invoiceScope.affectedPayments) {
            preview.getAffectedPayments().add(toPaymentImpactItem(payment));
        }
        for (Receipt receipt : invoiceScope.affectedReceipts) {
            preview.getAffectedReceipts().add(toReceiptImpactItem(receipt));
        }
        for (Invoice externalInv : invoiceScope.sharedPaymentExternalInvoices) {
            preview.getSharedPaymentExternalInvoices().add(toInvoiceImpactItem(externalInv));
        }
        preview.setDirectDepositRefundAmount(invoiceScope.totalDirectDepositRefundAmount);

        List<Penawaran> allDeletedPenawarans = new ArrayList<>();
        allDeletedPenawarans.add(penawaran);
        allDeletedPenawarans.addAll(addendums);
        Set<Long> previewDeletedInvoiceIds = new LinkedHashSet<>();
        for (Invoice inv : invoiceScope.allTargetInvoices) {
            previewDeletedInvoiceIds.add(inv.getId());
        }
        List<Kegiatan> orphanedAutoKegiatan = findOrphanedAutoCreatedKegiatanForSph(
                allDeletedPenawarans,
                deletedPenawaranIds,
                previewDeletedInvoiceIds
        );
        for (Kegiatan k : orphanedAutoKegiatan) {
            preview.getAffectedKegiatan().add(toKegiatanImpactItem(k));
        }

        for (String blocker : cascadeAllBlockers) {
            preview.getWarnings().add("Mode CASCADE_ALL tidak dapat digunakan: " + blocker);
        }
        if (!orphanedAutoKegiatan.isEmpty()) {
            preview.getWarnings().add(
                    "Terdapat " + orphanedAutoKegiatan.size()
                            + " kegiatan yang dibuat otomatis melalui SPH ini dan akan ikut terhapus (jika tidak digunakan oleh SPH/faktur aktif lain)."
            );
        }
        if (!addendums.isEmpty()) {
            preview.getWarnings().add(
                    "Terdapat " + addendums.size() + " addendum aktif yang akan ikut terhapus bersama penawaran ini."
            );
        }
        if (hasLinkedInvoices) {
            preview.getWarnings().add(
                    "Terdapat " + invoiceScope.allTargetInvoices.size()
                            + " faktur terkait. Mode DETACH_ONLY hanya melepas tautan SPH tanpa mengubah faktur/pembayaran."
            );
        }
        if (!invoiceScope.sharedPaymentExternalInvoices.isEmpty()) {
            preview.getWarnings().add(
                    "Pada mode CASCADE_ALL, pembayaran lintas faktur akan mempengaruhi "
                            + invoiceScope.sharedPaymentExternalInvoices.size() + " faktur lain."
            );
        }
        if (invoiceScope.totalDirectDepositRefundAmount.compareTo(BigDecimal.ZERO) > 0) {
            preview.getWarnings().add(
                    "Pada mode CASCADE_ALL, pemakaian deposit langsung Rp "
                            + invoiceScope.totalDirectDepositRefundAmount
                            + " akan dikembalikan ke saldo deposit customer."
            );
        }

        return preview;
    }

    @Transactional
    public DeleteResultDTO softDeletePenawaran(Long penawaranId, DeleteTransactionRequest request, String username) {
        String reason = verifyOperatorAndReason(request, username);

        Penawaran penawaran = penawaranRepository.findByIdAndDeletedAtIsNull(penawaranId)
                .orElseThrow(() -> new AppException(ErrorCode.PENAWARAN_NOT_FOUND, "Penawaran tidak ditemukan"));

        // Pre-discover involved customers (target SPH + addendums + linked invoices + companion retention + payments)
        List<Penawaran> initialAddendums = penawaranRepository
                .findByParentPenawaranIdAndDeletedAtIsNullOrderByAddendumNumberIndexAsc(penawaran.getId());
        Set<Long> initialPenawaranIds = collectPenawaranIds(penawaran, initialAddendums);
        List<Invoice> initialLinkedInvoices = invoiceRepository.findActiveByAnyPenawaranIdIn(initialPenawaranIds);
        List<Invoice> initialAllInvoices = new ArrayList<>(initialLinkedInvoices);
        for (Invoice inv : initialLinkedInvoices) {
            initialAllInvoices.addAll(invoiceRepository.findActiveByParentSettlementInvoiceId(inv.getId()));
        }
        List<Long> initialInvoiceIds = initialAllInvoices.stream().map(Invoice::getId).distinct().toList();
        List<Payment> initialPayments = initialInvoiceIds.isEmpty()
                ? Collections.emptyList()
                : paymentRepository.findActivePaymentsByInvoiceIdIn(initialInvoiceIds);

        Set<Long> customerIdsToLock = new TreeSet<>();
        if (penawaran.getCustomer() != null && penawaran.getCustomer().getId() != null) {
            customerIdsToLock.add(penawaran.getCustomer().getId());
        }
        for (Penawaran add : initialAddendums) {
            if (add.getCustomer() != null && add.getCustomer().getId() != null) {
                customerIdsToLock.add(add.getCustomer().getId());
            }
        }
        for (Invoice inv : initialAllInvoices) {
            if (inv.getCustomer() != null && inv.getCustomer().getId() != null) {
                customerIdsToLock.add(inv.getCustomer().getId());
            }
        }
        for (Payment p : initialPayments) {
            if (p.getCustomer() != null && p.getCustomer().getId() != null) {
                customerIdsToLock.add(p.getCustomer().getId());
            }
        }
        Map<Long, Customer> lockedCustomers = new LinkedHashMap<>();
        for (Long customerId : customerIdsToLock) {
            Customer locked = customerRepository.findByIdForUpdate(customerId)
                    .orElseThrow(() -> new AppException(ErrorCode.CUSTOMER_NOT_FOUND, "Customer tidak ditemukan"));
            lockedCustomers.put(customerId, locked);
        }

        // Refresh target SPH under customer lock to prevent concurrent double-delete races
        entityManager.refresh(penawaran);
        if (penawaran.isDeleted()) {
            throw new AppException(ErrorCode.PENAWARAN_NOT_FOUND, "Penawaran tidak ditemukan");
        }

        List<Penawaran> addendums = refreshActivePenawaransUnderLock(
                penawaranRepository.findByParentPenawaranIdAndDeletedAtIsNullOrderByAddendumNumberIndexAsc(penawaran.getId())
        );
        Set<Long> deletedPenawaranIds = collectPenawaranIds(penawaran, addendums);
        List<Invoice> linkedInvoices = refreshActiveInvoicesUnderLock(
                invoiceRepository.findActiveByAnyPenawaranIdIn(deletedPenawaranIds)
        );

        DeleteCascadeMode effectiveMode;
        if (linkedInvoices.isEmpty()) {
            effectiveMode = (request != null && request.getCascadeMode() != null)
                    ? request.getCascadeMode()
                    : DeleteCascadeMode.CASCADE_ALL;
        } else {
            effectiveMode = (request != null && request.getCascadeMode() != null)
                    ? request.getCascadeMode()
                    : DeleteCascadeMode.DETACH_ONLY;
        }

        PenawaranStatus prevStatus = penawaran.getStatus();
        OffsetDateTime now = OffsetDateTime.now();

        int detachedInvoicesCount = 0;
        int cascadedInvoicesCount = 0;
        int cascadedPaymentsCount = 0;
        int cascadedReceiptsCount = 0;
        Set<Long> deletedInvoiceIds = new LinkedHashSet<>();

        if (!linkedInvoices.isEmpty()) {
            if (effectiveMode == DeleteCascadeMode.DETACH_ONLY) {
                for (Invoice inv : linkedInvoices) {
                    if (inv.getSourcePenawaran() != null
                            && deletedPenawaranIds.contains(inv.getSourcePenawaran().getId())) {
                        inv.setSourcePenawaran(null);
                    }
                    if (inv.getDetails() != null) {
                        for (InvoiceDetail detail : inv.getDetails()) {
                            if (detail.getSourcePenawaran() != null
                                    && deletedPenawaranIds.contains(detail.getSourcePenawaran().getId())) {
                                detail.setSourcePenawaran(null);
                            }
                            if (detail.getSourcePenawaranDetail() != null
                                    && detail.getSourcePenawaranDetail().getPenawaran() != null
                                    && deletedPenawaranIds.contains(detail.getSourcePenawaranDetail().getPenawaran().getId())) {
                                detail.setSourcePenawaranDetail(null);
                            }
                            if (detail.getSphKegiatan() != null
                                    && detail.getSphKegiatan().getPenawaran() != null
                                    && deletedPenawaranIds.contains(detail.getSphKegiatan().getPenawaran().getId())) {
                                detail.setSphKegiatan(null);
                            }
                        }
                    }
                    inv.setUpdatedBy(username);
                    inv.setUpdatedAt(now);
                    invoiceRepository.save(inv);
                    detachedInvoicesCount++;
                }
            } else {
                // CASCADE_ALL: check Multi-SPH consolidated invoice blockers first
                List<Invoice> targetAndCompanions = new ArrayList<>(linkedInvoices);
                for (Invoice inv : linkedInvoices) {
                    targetAndCompanions.addAll(
                            refreshActiveInvoicesUnderLock(
                                    invoiceRepository.findActiveByParentSettlementInvoiceId(inv.getId())
                            )
                    );
                }
                List<String> multiSphBlockers = detectMultiSphConsolidatedInvoiceBlockers(
                        targetAndCompanions,
                        deletedPenawaranIds
                );
                if (!multiSphBlockers.isEmpty()) {
                    throw new AppException(ErrorCode.CONFLICT, multiSphBlockers.get(0));
                }

                InvoiceCascadeExecutionResult cascadeResult = executeInvoiceCascadeSoftDelete(
                        linkedInvoices,
                        lockedCustomers,
                        "Penawaran " + penawaran.getNumber(),
                        true,
                        reason,
                        username,
                        now
                );
                cascadedInvoicesCount = cascadeResult.rootInvoicesDeleted + cascadeResult.companionInvoicesDeleted;
                cascadedPaymentsCount = cascadeResult.paymentsDeleted;
                cascadedReceiptsCount = cascadeResult.receiptsDeleted;
                deletedInvoiceIds.addAll(cascadeResult.deletedInvoiceIds);
            }
        }

        for (Penawaran addendum : addendums) {
            addendum.setStatus(PenawaranStatus.CANCELLED);
            addendum.setDeletedAt(now);
            addendum.setDeletedBy(username);
            addendum.setDeleteReason("Otomatis terhapus bersama Penawaran " + penawaran.getNumber() + ": " + reason);
            addendum.setUpdatedBy(username);
            addendum.setUpdatedAt(now);
            penawaranRepository.save(addendum);
        }

        penawaran.setStatus(PenawaranStatus.CANCELLED);
        penawaran.setDeletedAt(now);
        penawaran.setDeletedBy(username);
        penawaran.setDeleteReason(reason);
        penawaran.setUpdatedBy(username);
        penawaran.setUpdatedAt(now);
        penawaranRepository.save(penawaran);

        List<Penawaran> allDeletedPenawarans = new ArrayList<>();
        allDeletedPenawarans.add(penawaran);
        allDeletedPenawarans.addAll(addendums);
        List<Kegiatan> orphanedAutoKegiatan = findOrphanedAutoCreatedKegiatanForSph(
                allDeletedPenawarans,
                deletedPenawaranIds,
                deletedInvoiceIds
        );
        int cascadedKegiatanCount = 0;
        for (Kegiatan k : orphanedAutoKegiatan) {
            entityManager.refresh(k);
            if (k.isDeleted()) {
                continue;
            }
            k.setStatus(KegiatanStatus.CANCELLED);
            k.setDeletedAt(now);
            k.setDeletedBy(username);
            k.setDeleteReason("Otomatis terhapus bersama SPH " + penawaran.getNumber() + ": " + reason);
            k.setUpdatedBy(username);
            k.setUpdatedAt(now);
            kegiatanRepository.save(k);
            cascadedKegiatanCount++;
        }

        auditLogService.log(
                "SOFT_DELETE_PENAWARAN",
                "PENAWARAN",
                penawaran.getId(),
                "Status: " + prevStatus + ", Mode: " + effectiveMode + ", Total: Rp" + penawaran.getTotalAmount(),
                "Penawaran " + penawaran.getNumber() + " dihapus oleh " + username + " (" + effectiveMode + "). Alasan: " + reason
        );

        DeleteResultDTO.CascadedCountDTO cascadedCount = new DeleteResultDTO.CascadedCountDTO(
                cascadedKegiatanCount,
                0,
                addendums.size(),
                cascadedInvoicesCount,
                cascadedPaymentsCount,
                cascadedReceiptsCount
        );

        return new DeleteResultDTO(
                "PENAWARAN",
                penawaran.getId(),
                penawaran.getNumber(),
                effectiveMode,
                cascadedCount,
                detachedInvoicesCount
        );
    }

    @Transactional(readOnly = true)
    public DeleteImpactPreviewDTO previewDeleteKegiatan(Long kegiatanId) {
        Kegiatan kegiatan = kegiatanRepository.findByIdAndDeletedAtIsNull(kegiatanId)
                .orElseThrow(() -> new AppException(ErrorCode.KEGIATAN_NOT_FOUND, "Kegiatan tidak ditemukan"));

        KegiatanPenawaranScope penawaranScope = collectLinkedPenawaranForKegiatan(kegiatanId, false);
        List<Invoice> linkedInvoices = collectLinkedInvoicesForKegiatan(kegiatanId, penawaranScope.allPenawaranIds, false);
        InvoiceCascadeScope invoiceScope = analyzeInvoiceCascadeScope(linkedInvoices);

        List<String> cascadeAllBlockers = new ArrayList<>();
        cascadeAllBlockers.addAll(detectMultiSphConsolidatedInvoiceBlockers(
                invoiceScope.allTargetInvoices,
                penawaranScope.allPenawaranIds
        ));
        cascadeAllBlockers.addAll(invoiceScope.blockers);

        boolean hasLinkedDocs = !penawaranScope.allPenawaranIds.isEmpty() || !invoiceScope.allTargetInvoices.isEmpty();

        DeleteImpactPreviewDTO preview = new DeleteImpactPreviewDTO();
        preview.setEntityType("KEGIATAN");
        preview.setEntityId(kegiatan.getId());
        preview.setEntityNumber(formatKegiatanLabel(kegiatan));
        preview.setEntityStatus(kegiatan.getStatus() != null ? kegiatan.getStatus().name() : null);
        preview.setEntityAmount(kegiatan.getTotalAmount());
        preview.setCanDelete(true);
        preview.setSupportsModeSelection(hasLinkedDocs);
        preview.setDefaultMode(hasLinkedDocs ? DeleteCascadeMode.DETACH_ONLY : DeleteCascadeMode.CASCADE_ALL);

        for (Penawaran p : penawaranScope.primaryPenawarans) {
            preview.getAffectedPenawaran().add(toPenawaranImpactItem(p));
        }
        for (Penawaran addendum : penawaranScope.addendums) {
            preview.getAffectedAddendums().add(toPenawaranImpactItem(addendum));
        }
        for (Invoice inv : invoiceScope.allTargetInvoices) {
            preview.getAffectedInvoices().add(toInvoiceImpactItem(inv));
        }
        for (Payment payment : invoiceScope.affectedPayments) {
            preview.getAffectedPayments().add(toPaymentImpactItem(payment));
        }
        for (Receipt receipt : invoiceScope.affectedReceipts) {
            preview.getAffectedReceipts().add(toReceiptImpactItem(receipt));
        }
        for (Invoice externalInv : invoiceScope.sharedPaymentExternalInvoices) {
            preview.getSharedPaymentExternalInvoices().add(toInvoiceImpactItem(externalInv));
        }
        preview.setDirectDepositRefundAmount(invoiceScope.totalDirectDepositRefundAmount);

        for (String blocker : cascadeAllBlockers) {
            preview.getWarnings().add("Mode CASCADE_ALL tidak dapat digunakan: " + blocker);
        }
        if (hasLinkedDocs) {
            preview.getWarnings().add(
                    "Kegiatan ini terhubung ke " + penawaranScope.allPenawaranIds.size()
                            + " penawaran dan " + invoiceScope.allTargetInvoices.size()
                            + " faktur aktif. Mode DETACH_ONLY hanya melepas tautan kegiatan tanpa mengubah SPH/faktur/pembayaran."
            );
        }
        if (!invoiceScope.sharedPaymentExternalInvoices.isEmpty()) {
            preview.getWarnings().add(
                    "Pada mode CASCADE_ALL, pembayaran lintas faktur akan mempengaruhi "
                            + invoiceScope.sharedPaymentExternalInvoices.size() + " faktur lain."
            );
        }
        if (invoiceScope.totalDirectDepositRefundAmount.compareTo(BigDecimal.ZERO) > 0) {
            preview.getWarnings().add(
                    "Pada mode CASCADE_ALL, pemakaian deposit langsung Rp "
                            + invoiceScope.totalDirectDepositRefundAmount
                            + " akan dikembalikan ke saldo deposit customer."
            );
        }

        return preview;
    }

    @Transactional
    public DeleteResultDTO softDeleteKegiatan(Long kegiatanId, DeleteTransactionRequest request, String username) {
        String reason = verifyOperatorAndReason(request, username);

        Kegiatan kegiatan = kegiatanRepository.findByIdAndDeletedAtIsNull(kegiatanId)
                .orElseThrow(() -> new AppException(ErrorCode.KEGIATAN_NOT_FOUND, "Kegiatan tidak ditemukan"));

        // Pre-discover involved customers and acquire pessimistic locks in deterministic ID order
        KegiatanPenawaranScope initialPenawaranScope = collectLinkedPenawaranForKegiatan(kegiatanId, false);
        List<Invoice> initialLinkedInvoices = collectLinkedInvoicesForKegiatan(
                kegiatanId,
                initialPenawaranScope.allPenawaranIds,
                false
        );
        List<Invoice> initialAllInvoices = new ArrayList<>(initialLinkedInvoices);
        for (Invoice inv : initialLinkedInvoices) {
            initialAllInvoices.addAll(invoiceRepository.findActiveByParentSettlementInvoiceId(inv.getId()));
        }
        List<Long> initialInvoiceIds = initialAllInvoices.stream().map(Invoice::getId).distinct().toList();
        List<Payment> initialPayments = initialInvoiceIds.isEmpty()
                ? Collections.emptyList()
                : paymentRepository.findActivePaymentsByInvoiceIdIn(initialInvoiceIds);

        Set<Long> customerIdsToLock = new TreeSet<>();
        if (kegiatan.getCustomer() != null && kegiatan.getCustomer().getId() != null) {
            customerIdsToLock.add(kegiatan.getCustomer().getId());
        }
        for (Penawaran p : initialPenawaranScope.allPenawarans) {
            if (p.getCustomer() != null && p.getCustomer().getId() != null) {
                customerIdsToLock.add(p.getCustomer().getId());
            }
        }
        for (Invoice inv : initialAllInvoices) {
            if (inv.getCustomer() != null && inv.getCustomer().getId() != null) {
                customerIdsToLock.add(inv.getCustomer().getId());
            }
        }
        for (Payment p : initialPayments) {
            if (p.getCustomer() != null && p.getCustomer().getId() != null) {
                customerIdsToLock.add(p.getCustomer().getId());
            }
        }

        Map<Long, Customer> lockedCustomers = new LinkedHashMap<>();
        for (Long customerId : customerIdsToLock) {
            Customer locked = customerRepository.findByIdForUpdate(customerId)
                    .orElseThrow(() -> new AppException(ErrorCode.CUSTOMER_NOT_FOUND, "Customer tidak ditemukan"));
            lockedCustomers.put(customerId, locked);
        }

        // Refresh target kegiatan under lock to prevent concurrent double-delete races
        entityManager.refresh(kegiatan);
        if (kegiatan.isDeleted()) {
            throw new AppException(ErrorCode.KEGIATAN_NOT_FOUND, "Kegiatan tidak ditemukan");
        }

        KegiatanPenawaranScope penawaranScope = collectLinkedPenawaranForKegiatan(kegiatanId, true);
        List<Invoice> linkedInvoices = collectLinkedInvoicesForKegiatan(
                kegiatanId,
                penawaranScope.allPenawaranIds,
                true
        );

        boolean hasLinkedDocs = !penawaranScope.allPenawaranIds.isEmpty() || !linkedInvoices.isEmpty();
        DeleteCascadeMode effectiveMode;
        if (!hasLinkedDocs) {
            effectiveMode = (request != null && request.getCascadeMode() != null)
                    ? request.getCascadeMode()
                    : DeleteCascadeMode.CASCADE_ALL;
        } else {
            effectiveMode = (request != null && request.getCascadeMode() != null)
                    ? request.getCascadeMode()
                    : DeleteCascadeMode.DETACH_ONLY;
        }

        KegiatanStatus prevStatus = kegiatan.getStatus();
        OffsetDateTime now = OffsetDateTime.now();

        int detachedInvoicesCount = 0;
        int cascadedPenawaranCount = 0;
        int cascadedAddendumsCount = 0;
        int cascadedInvoicesCount = 0;
        int cascadedPaymentsCount = 0;
        int cascadedReceiptsCount = 0;

        if (effectiveMode == DeleteCascadeMode.DETACH_ONLY) {
            for (Penawaran p : penawaranScope.allPenawarans) {
                boolean penawaranModified = false;
                if (p.getKegiatanList() != null) {
                    for (SphKegiatan sk : p.getKegiatanList()) {
                        if (sk.getKegiatan() != null && kegiatanId.equals(sk.getKegiatan().getId())) {
                            sk.setKegiatan(null);
                            penawaranModified = true;
                        }
                    }
                }
                if (p.getDetails() != null) {
                    for (PenawaranDetail detail : p.getDetails()) {
                        if (detail.getKegiatan() != null && kegiatanId.equals(detail.getKegiatan().getId())) {
                            detail.setKegiatan(null);
                            penawaranModified = true;
                        }
                        if (detail.getKegiatanItem() != null
                                && detail.getKegiatanItem().getKegiatan() != null
                                && kegiatanId.equals(detail.getKegiatanItem().getKegiatan().getId())) {
                            detail.setKegiatanItem(null);
                            penawaranModified = true;
                        }
                    }
                }
                if (penawaranModified) {
                    p.setUpdatedBy(username);
                    p.setUpdatedAt(now);
                    penawaranRepository.save(p);
                }
            }

            for (Invoice inv : linkedInvoices) {
                boolean invoiceModified = false;
                if (inv.getDetails() != null) {
                    for (InvoiceDetail detail : inv.getDetails()) {
                        if (detail.getSourceKegiatan() != null
                                && kegiatanId.equals(detail.getSourceKegiatan().getId())) {
                            detail.setSourceKegiatan(null);
                            invoiceModified = true;
                        }
                        if (detail.getSourceKegiatanItem() != null
                                && detail.getSourceKegiatanItem().getKegiatan() != null
                                && kegiatanId.equals(detail.getSourceKegiatanItem().getKegiatan().getId())) {
                            detail.setSourceKegiatanItem(null);
                            invoiceModified = true;
                        }
                    }
                }
                if (invoiceModified) {
                    inv.setUpdatedBy(username);
                    inv.setUpdatedAt(now);
                    invoiceRepository.save(inv);
                    detachedInvoicesCount++;
                }
            }
        } else {
            // CASCADE_ALL
            if (!linkedInvoices.isEmpty()) {
                List<Invoice> targetAndCompanions = new ArrayList<>(linkedInvoices);
                for (Invoice inv : linkedInvoices) {
                    targetAndCompanions.addAll(
                            refreshActiveInvoicesUnderLock(
                                    invoiceRepository.findActiveByParentSettlementInvoiceId(inv.getId())
                            )
                    );
                }
                List<String> multiSphBlockers = detectMultiSphConsolidatedInvoiceBlockers(
                        targetAndCompanions,
                        penawaranScope.allPenawaranIds
                );
                if (!multiSphBlockers.isEmpty()) {
                    throw new AppException(ErrorCode.CONFLICT, multiSphBlockers.get(0));
                }

                InvoiceCascadeExecutionResult cascadeResult = executeInvoiceCascadeSoftDelete(
                        linkedInvoices,
                        lockedCustomers,
                        "Kegiatan " + kegiatan.getCode(),
                        true,
                        reason,
                        username,
                        now
                );
                cascadedInvoicesCount = cascadeResult.rootInvoicesDeleted + cascadeResult.companionInvoicesDeleted;
                cascadedPaymentsCount = cascadeResult.paymentsDeleted;
                cascadedReceiptsCount = cascadeResult.receiptsDeleted;
            }

            for (Penawaran addendum : penawaranScope.addendums) {
                addendum.setStatus(PenawaranStatus.CANCELLED);
                addendum.setDeletedAt(now);
                addendum.setDeletedBy(username);
                addendum.setDeleteReason("Otomatis terhapus bersama Kegiatan " + kegiatan.getCode() + ": " + reason);
                addendum.setUpdatedBy(username);
                addendum.setUpdatedAt(now);
                penawaranRepository.save(addendum);
                cascadedAddendumsCount++;
            }

            for (Penawaran p : penawaranScope.primaryPenawarans) {
                p.setStatus(PenawaranStatus.CANCELLED);
                p.setDeletedAt(now);
                p.setDeletedBy(username);
                p.setDeleteReason("Otomatis terhapus bersama Kegiatan " + kegiatan.getCode() + ": " + reason);
                p.setUpdatedBy(username);
                p.setUpdatedAt(now);
                penawaranRepository.save(p);
                cascadedPenawaranCount++;
            }
        }

        kegiatan.setStatus(KegiatanStatus.CANCELLED);
        kegiatan.setDeletedAt(now);
        kegiatan.setDeletedBy(username);
        kegiatan.setDeleteReason(reason);
        kegiatan.setUpdatedBy(username);
        kegiatan.setUpdatedAt(now);
        kegiatanRepository.save(kegiatan);

        auditLogService.log(
                "SOFT_DELETE_KEGIATAN",
                "KEGIATAN",
                kegiatan.getId(),
                "Status: " + prevStatus + ", Mode: " + effectiveMode + ", Total: Rp" + kegiatan.getTotalAmount(),
                "Kegiatan " + kegiatan.getCode() + " dihapus oleh " + username + " (" + effectiveMode + "). Alasan: " + reason
        );

        return new DeleteResultDTO(
                "KEGIATAN",
                kegiatan.getId(),
                kegiatan.getCode(),
                effectiveMode,
                new DeleteResultDTO.CascadedCountDTO(
                        0,
                        cascadedPenawaranCount,
                        cascadedAddendumsCount,
                        cascadedInvoicesCount,
                        cascadedPaymentsCount,
                        cascadedReceiptsCount
                ),
                detachedInvoicesCount
        );
    }

    protected List<Kegiatan> findOrphanedAutoCreatedKegiatanForSph(
            Collection<Penawaran> deletedPenawarans,
            Set<Long> deletedPenawaranIds,
            Set<Long> deletedInvoiceIds
    ) {
        Map<Long, Kegiatan> candidates = new LinkedHashMap<>();
        if (deletedPenawarans != null) {
            for (Penawaran p : deletedPenawarans) {
                if (p == null) {
                    continue;
                }
                if (p.getKegiatanList() != null) {
                    for (SphKegiatan sk : p.getKegiatanList()) {
                        Kegiatan k = sk.getKegiatan();
                        if (k != null && !k.isDeleted()) {
                            candidates.putIfAbsent(k.getId(), k);
                        }
                    }
                }
                if (p.getDetails() != null) {
                    for (PenawaranDetail d : p.getDetails()) {
                        Kegiatan k = d.getKegiatan();
                        if (k != null && !k.isDeleted()) {
                            candidates.putIfAbsent(k.getId(), k);
                        }
                    }
                }
            }
        }

        List<Kegiatan> orphaned = new ArrayList<>();
        for (Kegiatan k : candidates.values()) {
            if (k.getDescription() == null || !k.getDescription().startsWith(AUTO_CREATED_KEGIATAN_DESC_PREFIX)) {
                continue;
            }
            boolean usedByOtherActiveSph = penawaranRepository.findPenawaranByKegiatanId(k.getId()).stream()
                    .anyMatch(p -> !p.isDeleted() && !deletedPenawaranIds.contains(p.getId()));
            if (usedByOtherActiveSph) {
                continue;
            }
            boolean usedByOtherActiveInvoice = invoiceDetailRepository.findInvoicesByKegiatanId(k.getId()).stream()
                    .anyMatch(inv -> !inv.isDeleted() && !deletedInvoiceIds.contains(inv.getId()));
            if (usedByOtherActiveInvoice) {
                continue;
            }
            orphaned.add(k);
        }
        return orphaned;
    }

    protected KegiatanPenawaranScope collectLinkedPenawaranForKegiatan(Long kegiatanId, boolean refreshUnderLock) {
        List<Penawaran> direct = penawaranRepository.findPenawaranByKegiatanId(kegiatanId);
        if (refreshUnderLock) {
            direct = refreshActivePenawaransUnderLock(direct);
        }

        Map<Long, Penawaran> primaryMap = new LinkedHashMap<>();
        for (Penawaran p : direct) {
            if (!p.isDeleted()) {
                primaryMap.putIfAbsent(p.getId(), p);
            }
        }

        Map<Long, Penawaran> addendumMap = new LinkedHashMap<>();
        for (Penawaran p : new ArrayList<>(primaryMap.values())) {
            List<Penawaran> childAddendums = penawaranRepository
                    .findByParentPenawaranIdAndDeletedAtIsNullOrderByAddendumNumberIndexAsc(p.getId());
            if (refreshUnderLock) {
                childAddendums = refreshActivePenawaransUnderLock(childAddendums);
            }
            for (Penawaran add : childAddendums) {
                if (!add.isDeleted()) {
                    primaryMap.remove(add.getId());
                    addendumMap.putIfAbsent(add.getId(), add);
                }
            }
        }

        List<Penawaran> allPenawarans = new ArrayList<>();
        allPenawarans.addAll(primaryMap.values());
        allPenawarans.addAll(addendumMap.values());

        Set<Long> allPenawaranIds = new LinkedHashSet<>();
        for (Penawaran p : allPenawarans) {
            allPenawaranIds.add(p.getId());
        }

        return new KegiatanPenawaranScope(
                new ArrayList<>(primaryMap.values()),
                new ArrayList<>(addendumMap.values()),
                allPenawarans,
                allPenawaranIds
        );
    }

    protected List<Invoice> collectLinkedInvoicesForKegiatan(
            Long kegiatanId,
            Set<Long> linkedPenawaranIds,
            boolean refreshUnderLock
    ) {
        Map<Long, Invoice> invoiceMap = new LinkedHashMap<>();
        List<Invoice> byKegiatan = invoiceDetailRepository.findInvoicesByKegiatanId(kegiatanId);
        if (refreshUnderLock) {
            byKegiatan = refreshActiveInvoicesUnderLock(byKegiatan);
        }
        for (Invoice inv : byKegiatan) {
            if (!inv.isDeleted()) {
                invoiceMap.putIfAbsent(inv.getId(), inv);
            }
        }
        if (linkedPenawaranIds != null && !linkedPenawaranIds.isEmpty()) {
            List<Invoice> byPenawaran = invoiceRepository.findActiveByAnyPenawaranIdIn(linkedPenawaranIds);
            if (refreshUnderLock) {
                byPenawaran = refreshActiveInvoicesUnderLock(byPenawaran);
            }
            for (Invoice inv : byPenawaran) {
                if (!inv.isDeleted()) {
                    invoiceMap.putIfAbsent(inv.getId(), inv);
                }
            }
        }
        return new ArrayList<>(invoiceMap.values());
    }

    protected static class KegiatanPenawaranScope {
        final List<Penawaran> primaryPenawarans;
        final List<Penawaran> addendums;
        final List<Penawaran> allPenawarans;
        final Set<Long> allPenawaranIds;

        KegiatanPenawaranScope(
                List<Penawaran> primaryPenawarans,
                List<Penawaran> addendums,
                List<Penawaran> allPenawarans,
                Set<Long> allPenawaranIds
        ) {
            this.primaryPenawarans = primaryPenawarans;
            this.addendums = addendums;
            this.allPenawarans = allPenawarans;
            this.allPenawaranIds = allPenawaranIds;
        }
    }

    protected Set<Long> collectPenawaranIds(Penawaran rootPenawaran, Collection<Penawaran> addendums) {
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(rootPenawaran.getId());
        if (addendums != null) {
            for (Penawaran add : addendums) {
                ids.add(add.getId());
            }
        }
        return ids;
    }

    protected List<Penawaran> refreshActivePenawaransUnderLock(Collection<Penawaran> penawarans) {
        List<Penawaran> active = new ArrayList<>();
        for (Penawaran p : penawarans) {
            entityManager.refresh(p);
            if (!p.isDeleted()) {
                active.add(p);
            }
        }
        return active;
    }

    protected List<String> detectMultiSphConsolidatedInvoiceBlockers(
            Collection<Invoice> invoices,
            Set<Long> deletedPenawaranIds
    ) {
        List<String> blockers = new ArrayList<>();
        Set<Long> seenInvoiceIds = new HashSet<>();
        for (Invoice inv : invoices) {
            if (inv == null || inv.isDeleted() || !seenInvoiceIds.add(inv.getId())) {
                continue;
            }
            Set<String> externalSphNumbers = new LinkedHashSet<>();
            if (inv.getSourcePenawaran() != null
                    && !inv.getSourcePenawaran().isDeleted()
                    && !deletedPenawaranIds.contains(inv.getSourcePenawaran().getId())) {
                externalSphNumbers.add(inv.getSourcePenawaran().getNumber());
            }
            if (inv.getDetails() != null) {
                for (InvoiceDetail d : inv.getDetails()) {
                    if (d.getSourcePenawaran() != null
                            && !d.getSourcePenawaran().isDeleted()
                            && !deletedPenawaranIds.contains(d.getSourcePenawaran().getId())) {
                        externalSphNumbers.add(d.getSourcePenawaran().getNumber());
                    }
                    if (d.getSourcePenawaranDetail() != null
                            && d.getSourcePenawaranDetail().getPenawaran() != null) {
                        Penawaran detailParentSph = d.getSourcePenawaranDetail().getPenawaran();
                        if (!detailParentSph.isDeleted() && !deletedPenawaranIds.contains(detailParentSph.getId())) {
                            externalSphNumbers.add(detailParentSph.getNumber());
                        }
                    }
                }
            }
            if (!externalSphNumbers.isEmpty()) {
                blockers.add(
                        "Faktur gabungan " + inv.getNumber()
                                + " juga terhubung ke SPH aktif lain ("
                                + String.join(", ", externalSphNumbers)
                                + "). Gunakan mode DETACH_ONLY untuk melepas tautan SPH ini saja."
                );
            }
        }
        return blockers;
    }

    protected String verifyOperatorAndReason(DeleteTransactionRequest request, String username) {
        String rawPassword = request != null ? request.getPassword() : null;
        operatorPasswordVerifier.verifyCurrentOperatorPassword(username, rawPassword);
        return validateAndTrimReason(request);
    }

    protected String validateAndTrimReason(DeleteTransactionRequest request) {
        if (request == null || request.getReason() == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Alasan penghapusan wajib diisi (minimal 3 karakter)");
        }
        String trimmed = request.getReason().trim();
        if (trimmed.length() < 3 || trimmed.length() > 500) {
            throw new AppException(
                    ErrorCode.VALIDATION_ERROR,
                    "Alasan penghapusan minimal 3 karakter dan maksimal 500 karakter"
            );
        }
        return trimmed;
    }

    protected List<Payment> refreshActivePaymentsUnderLock(Collection<Payment> payments) {
        List<Payment> activePayments = new ArrayList<>();
        for (Payment payment : payments) {
            entityManager.refresh(payment);
            if (!payment.isDeleted()) {
                activePayments.add(payment);
            }
        }
        return activePayments;
    }

    protected List<Invoice> refreshActiveInvoicesUnderLock(Collection<Invoice> invoices) {
        List<Invoice> activeInvoices = new ArrayList<>();
        for (Invoice invoice : invoices) {
            entityManager.refresh(invoice);
            if (!invoice.isDeleted()) {
                activeInvoices.add(invoice);
            }
        }
        return activeInvoices;
    }

    protected Map<Long, Customer> lockCustomersForInvoicesAndPayments(
            Collection<Invoice> invoices,
            Collection<Payment> payments
    ) {
        Set<Long> customerIds = new TreeSet<>();
        if (invoices != null) {
            for (Invoice inv : invoices) {
                if (inv.getCustomer() != null && inv.getCustomer().getId() != null) {
                    customerIds.add(inv.getCustomer().getId());
                }
            }
        }
        if (payments != null) {
            for (Payment p : payments) {
                if (p.getCustomer() != null && p.getCustomer().getId() != null) {
                    customerIds.add(p.getCustomer().getId());
                }
            }
        }
        Map<Long, Customer> locked = new LinkedHashMap<>();
        for (Long customerId : customerIds) {
            Customer customer = customerRepository.findByIdForUpdate(customerId)
                    .orElseThrow(() -> new AppException(ErrorCode.CUSTOMER_NOT_FOUND, "Customer tidak ditemukan"));
            locked.put(customerId, customer);
        }
        return locked;
    }

    protected InvoiceCascadeScope analyzeInvoiceCascadeScope(Collection<Invoice> rootInvoices) {
        return analyzeInvoiceCascadeScope(rootInvoices, false);
    }

    protected InvoiceCascadeScope analyzeInvoiceCascadeScope(
            Collection<Invoice> rootInvoices,
            boolean refreshUnderLock
    ) {
        Map<Long, Invoice> rootMap = new LinkedHashMap<>();
        if (rootInvoices != null) {
            for (Invoice inv : rootInvoices) {
                if (inv == null) {
                    continue;
                }
                if (refreshUnderLock) {
                    entityManager.refresh(inv);
                }
                if (!inv.isDeleted()) {
                    rootMap.putIfAbsent(inv.getId(), inv);
                }
            }
        }

        Map<Long, Invoice> companionMap = new LinkedHashMap<>();
        for (Invoice rootInv : rootMap.values()) {
            List<Invoice> companions = invoiceRepository.findActiveByParentSettlementInvoiceId(rootInv.getId());
            if (refreshUnderLock) {
                companions = refreshActiveInvoicesUnderLock(companions);
            }
            for (Invoice companion : companions) {
                if (!rootMap.containsKey(companion.getId())) {
                    companionMap.putIfAbsent(companion.getId(), companion);
                }
            }
        }

        Map<Long, Invoice> allTargetMap = new LinkedHashMap<>(rootMap);
        allTargetMap.putAll(companionMap);
        Set<Long> allTargetIds = allTargetMap.keySet();

        Map<Long, Invoice> blockingSettlementMap = new LinkedHashMap<>();
        for (Invoice targetInv : allTargetMap.values()) {
            List<Invoice> referencing = invoiceRepository.findActiveByPreviousDpInvoiceId(targetInv.getId());
            if (refreshUnderLock) {
                referencing = refreshActiveInvoicesUnderLock(referencing);
            }
            for (Invoice refInv : referencing) {
                if (!allTargetIds.contains(refInv.getId())) {
                    blockingSettlementMap.putIfAbsent(refInv.getId(), refInv);
                }
            }
        }

        List<Payment> affectedPayments = allTargetIds.isEmpty()
                ? new ArrayList<>()
                : paymentRepository.findActivePaymentsByInvoiceIdIn(allTargetIds);
        if (refreshUnderLock && !affectedPayments.isEmpty()) {
            affectedPayments = refreshActivePaymentsUnderLock(affectedPayments);
        }

        Map<Long, Receipt> affectedReceiptMap = new LinkedHashMap<>();
        Map<Long, Invoice> sharedExternalInvoiceMap = new LinkedHashMap<>();
        for (Payment payment : affectedPayments) {
            receiptRepository.findByPaymentIdAndDeletedAtIsNull(payment.getId())
                    .ifPresent(r -> affectedReceiptMap.putIfAbsent(r.getId(), r));

            if (payment.getStatus() == PaymentStatus.CONFIRMED) {
                List<PaymentAllocation> allocations = paymentAllocationRepository.findByPaymentId(payment.getId());
                for (PaymentAllocation allocation : allocations) {
                    Invoice allocInv = allocation.getInvoice();
                    if (allocInv != null && !allocInv.isDeleted() && !allTargetIds.contains(allocInv.getId())) {
                        sharedExternalInvoiceMap.putIfAbsent(allocInv.getId(), allocInv);
                    }
                }
            }
        }

        Map<Long, BigDecimal> perInvoiceDirectDepositUsed = new LinkedHashMap<>();
        BigDecimal totalDirectDepositRefundAmount = BigDecimal.ZERO;
        for (Invoice targetInv : allTargetMap.values()) {
            BigDecimal directUsed = nonNull(
                    depositTransactionRepository.sumDirectDepositUsedByInvoiceIdIn(List.of(targetInv.getId()))
            );
            if (directUsed.compareTo(BigDecimal.ZERO) > 0) {
                perInvoiceDirectDepositUsed.put(targetInv.getId(), directUsed);
                totalDirectDepositRefundAmount = totalDirectDepositRefundAmount.add(directUsed);
            }
        }

        List<String> blockers = new ArrayList<>();
        for (Invoice settlementInv : blockingSettlementMap.values()) {
            blockers.add(
                    "Faktur DP ini masih digunakan sebagai potongan pada Faktur Pelunasan "
                            + settlementInv.getNumber()
                            + ". Hapus Faktur Pelunasan tersebut terlebih dahulu."
            );
        }

        // Per-customer net excess deposit feasibility check
        Set<Long> involvedCustomerIds = new TreeSet<>();
        for (Invoice inv : allTargetMap.values()) {
            if (inv.getCustomer() != null && inv.getCustomer().getId() != null) {
                involvedCustomerIds.add(inv.getCustomer().getId());
            }
        }
        for (Payment p : affectedPayments) {
            if (p.getCustomer() != null && p.getCustomer().getId() != null) {
                involvedCustomerIds.add(p.getCustomer().getId());
            }
        }

        for (Long customerId : involvedCustomerIds) {
            BigDecimal customerDirectDepositIn = BigDecimal.ZERO;
            for (Invoice inv : allTargetMap.values()) {
                if (inv.getCustomer() != null && customerId.equals(inv.getCustomer().getId())) {
                    customerDirectDepositIn = customerDirectDepositIn.add(
                            nonNull(perInvoiceDirectDepositUsed.get(inv.getId()))
                    );
                }
            }

            BigDecimal customerConfirmedDepositIn = BigDecimal.ZERO;
            BigDecimal customerConfirmedExcessOut = BigDecimal.ZERO;
            for (Payment p : affectedPayments) {
                if (p.getStatus() == PaymentStatus.CONFIRMED
                        && p.getCustomer() != null
                        && customerId.equals(p.getCustomer().getId())) {
                    customerConfirmedDepositIn = customerConfirmedDepositIn.add(nonNull(p.getDepositAmount()));
                    customerConfirmedExcessOut = customerConfirmedExcessOut.add(nonNull(p.getExcessAmount()));
                }
            }

            if (customerConfirmedExcessOut.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal currentBalance = depositService.getDepositBalance(customerId);
                BigDecimal projected = currentBalance
                        .add(customerConfirmedDepositIn)
                        .add(customerDirectDepositIn)
                        .subtract(customerConfirmedExcessOut);
                if (projected.compareTo(BigDecimal.ZERO) < 0) {
                    blockers.add(
                            "Tidak dapat menghapus faktur: Kelebihan deposit Rp " + customerConfirmedExcessOut
                                    + " telah digunakan pada transaksi lain."
                    );
                }
            }
        }

        return new InvoiceCascadeScope(
                new ArrayList<>(rootMap.values()),
                new ArrayList<>(companionMap.values()),
                new ArrayList<>(allTargetMap.values()),
                blockingSettlementMap.values(),
                affectedPayments,
                new ArrayList<>(affectedReceiptMap.values()),
                new ArrayList<>(sharedExternalInvoiceMap.values()),
                perInvoiceDirectDepositUsed,
                totalDirectDepositRefundAmount,
                blockers
        );
    }

    protected InvoiceCascadeExecutionResult executeInvoiceCascadeSoftDelete(
            Collection<Invoice> rootInvoices,
            Map<Long, Customer> lockedCustomers,
            String cascadeSourceLabel,
            boolean prefixRootInvoiceReason,
            String reason,
            String username,
            OffsetDateTime now
    ) {
        InvoiceCascadeScope scope = analyzeInvoiceCascadeScope(rootInvoices, true);

        // Ensure any newly discovered customers are locked before mutating balances
        Set<Long> missingCustomerIds = new TreeSet<>();
        for (Invoice inv : scope.allTargetInvoices) {
            if (inv.getCustomer() != null && !lockedCustomers.containsKey(inv.getCustomer().getId())) {
                missingCustomerIds.add(inv.getCustomer().getId());
            }
        }
        for (Payment p : scope.affectedPayments) {
            if (p.getCustomer() != null && !lockedCustomers.containsKey(p.getCustomer().getId())) {
                missingCustomerIds.add(p.getCustomer().getId());
            }
        }
        for (Long customerId : missingCustomerIds) {
            Customer customer = customerRepository.findByIdForUpdate(customerId)
                    .orElseThrow(() -> new AppException(ErrorCode.CUSTOMER_NOT_FOUND, "Customer tidak ditemukan"));
            lockedCustomers.put(customerId, customer);
        }

        if (!scope.blockers.isEmpty()) {
            throw new AppException(ErrorCode.CONFLICT, scope.blockers.get(0));
        }

        // Phase 1a (DEPOSIT_IN): Refund direct DEPOSIT_USED per invoice BEFORE any DEPOSIT_REFUND deductions
        for (Invoice inv : scope.allTargetInvoices) {
            BigDecimal directUsed = nonNull(scope.perInvoiceDirectDepositUsed.get(inv.getId()));
            if (directUsed.compareTo(BigDecimal.ZERO) > 0) {
                Customer lockedCustomer = lockedCustomers.get(inv.getCustomer().getId());
                depositService.recordDepositIn(
                        lockedCustomer,
                        directUsed,
                        "INVOICE_DELETE",
                        inv.getId(),
                        "Pengembalian pemakaian deposit langsung akibat penghapusan Faktur " + inv.getNumber(),
                        username
                );
                BigDecimal newPaid = nonNull(inv.getPaidAmount()).subtract(directUsed).max(BigDecimal.ZERO);
                inv.setPaidAmount(newPaid);
                inv.updatePaymentStatus();
                invoiceRepository.save(inv);
            }
        }

        // Phase 1b + Phase 2 + Payment/Invoice rollback + Receipt cascade per customer
        Map<Long, List<Payment>> paymentsByCustomer = new TreeMap<>();
        for (Payment p : scope.affectedPayments) {
            paymentsByCustomer.computeIfAbsent(p.getCustomer().getId(), k -> new ArrayList<>()).add(p);
        }

        int paymentsDeleted = 0;
        int receiptsDeleted = 0;
        String paymentReasonPrefix = "Otomatis terhapus bersama " + cascadeSourceLabel;
        for (Map.Entry<Long, List<Payment>> entry : paymentsByCustomer.entrySet()) {
            Customer lockedCustomer = lockedCustomers.get(entry.getKey());
            List<Payment> customerPayments = entry.getValue();
            paymentsDeleted += (int) customerPayments.stream().filter(p -> !p.isDeleted()).count();
            receiptsDeleted += softDeletePaymentsWithReversal(
                    lockedCustomer,
                    customerPayments,
                    Collections.emptySet(),
                    paymentReasonPrefix,
                    reason,
                    username,
                    now
            );
        }

        // Soft-delete companion retention invoices first, then root invoices
        int companionDeleted = 0;
        for (Invoice companion : scope.companionRetentionInvoices) {
            companion.setStatus(InvoiceStatus.CANCELLED);
            companion.setDeletedAt(now);
            companion.setDeletedBy(username);
            companion.setDeleteReason("Otomatis terhapus bersama " + cascadeSourceLabel + ": " + reason);
            companion.setUpdatedBy(username);
            companion.setUpdatedAt(now);
            invoiceRepository.save(companion);
            companionDeleted++;
        }

        int rootDeleted = 0;
        for (Invoice rootInv : scope.rootInvoices) {
            rootInv.setStatus(InvoiceStatus.CANCELLED);
            rootInv.setDeletedAt(now);
            rootInv.setDeletedBy(username);
            rootInv.setDeleteReason(prefixRootInvoiceReason
                    ? "Otomatis terhapus bersama " + cascadeSourceLabel + ": " + reason
                    : reason);
            rootInv.setUpdatedBy(username);
            rootInv.setUpdatedAt(now);
            invoiceRepository.save(rootInv);
            rootDeleted++;
        }

        Set<Long> deletedInvoiceIds = new LinkedHashSet<>();
        for (Invoice companion : scope.companionRetentionInvoices) {
            deletedInvoiceIds.add(companion.getId());
        }
        for (Invoice rootInv : scope.rootInvoices) {
            deletedInvoiceIds.add(rootInv.getId());
        }

        return new InvoiceCascadeExecutionResult(companionDeleted, rootDeleted, paymentsDeleted, receiptsDeleted, deletedInvoiceIds);
    }

    protected static class InvoiceCascadeScope {
        final List<Invoice> rootInvoices;
        final List<Invoice> companionRetentionInvoices;
        final List<Invoice> allTargetInvoices;
        final Collection<Invoice> blockingSettlementInvoices;
        final List<Payment> affectedPayments;
        final List<Receipt> affectedReceipts;
        final List<Invoice> sharedPaymentExternalInvoices;
        final Map<Long, BigDecimal> perInvoiceDirectDepositUsed;
        final BigDecimal totalDirectDepositRefundAmount;
        final List<String> blockers;

        InvoiceCascadeScope(
                List<Invoice> rootInvoices,
                List<Invoice> companionRetentionInvoices,
                List<Invoice> allTargetInvoices,
                Collection<Invoice> blockingSettlementInvoices,
                List<Payment> affectedPayments,
                List<Receipt> affectedReceipts,
                List<Invoice> sharedPaymentExternalInvoices,
                Map<Long, BigDecimal> perInvoiceDirectDepositUsed,
                BigDecimal totalDirectDepositRefundAmount,
                List<String> blockers
        ) {
            this.rootInvoices = rootInvoices;
            this.companionRetentionInvoices = companionRetentionInvoices;
            this.allTargetInvoices = allTargetInvoices;
            this.blockingSettlementInvoices = blockingSettlementInvoices;
            this.affectedPayments = affectedPayments;
            this.affectedReceipts = affectedReceipts;
            this.sharedPaymentExternalInvoices = sharedPaymentExternalInvoices;
            this.perInvoiceDirectDepositUsed = perInvoiceDirectDepositUsed;
            this.totalDirectDepositRefundAmount = totalDirectDepositRefundAmount;
            this.blockers = blockers;
        }
    }

    protected static class InvoiceCascadeExecutionResult {
        final int companionInvoicesDeleted;
        final int rootInvoicesDeleted;
        final int paymentsDeleted;
        final int receiptsDeleted;
        final Set<Long> deletedInvoiceIds;

        InvoiceCascadeExecutionResult(
                int companionInvoicesDeleted,
                int rootInvoicesDeleted,
                int paymentsDeleted,
                int receiptsDeleted,
                Set<Long> deletedInvoiceIds
        ) {
            this.companionInvoicesDeleted = companionInvoicesDeleted;
            this.rootInvoicesDeleted = rootInvoicesDeleted;
            this.paymentsDeleted = paymentsDeleted;
            this.receiptsDeleted = receiptsDeleted;
            this.deletedInvoiceIds = deletedInvoiceIds != null ? deletedInvoiceIds : Collections.emptySet();
        }
    }

    protected void validatePaymentsDepositReversalFeasibility(
            Long customerId,
            Collection<Payment> payments,
            BigDecimal directDepositInTotal
    ) {
        BigDecimal totalDepositIn = nonNull(directDepositInTotal);
        BigDecimal totalExcessRefund = BigDecimal.ZERO;

        for (Payment payment : payments) {
            if (payment.getStatus() == PaymentStatus.CONFIRMED) {
                totalDepositIn = totalDepositIn.add(nonNull(payment.getDepositAmount()));
                totalExcessRefund = totalExcessRefund.add(nonNull(payment.getExcessAmount()));
            }
        }

        if (totalExcessRefund.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal currentDeposit = depositService.getDepositBalance(customerId);
            if (currentDeposit.add(totalDepositIn).compareTo(totalExcessRefund) < 0) {
                throw new AppException(
                        ErrorCode.CONFLICT,
                        "Tidak dapat menghapus pembayaran: Kelebihan deposit Rp " + totalExcessRefund
                                + " telah digunakan pada transaksi lain."
                );
            }
        }
    }

    protected int softDeletePaymentsWithReversal(
            Customer lockedCustomer,
            Collection<Payment> payments,
            Set<Long> skipInvoiceRollbackIds,
            String reasonPrefix,
            String reason,
            String username,
            OffsetDateTime now
    ) {
        List<Payment> activePayments = new ArrayList<>();
        List<Payment> confirmedPayments = new ArrayList<>();
        for (Payment payment : payments) {
            if (payment.isDeleted()) {
                continue;
            }
            activePayments.add(payment);
            if (payment.getStatus() == PaymentStatus.CONFIRMED) {
                confirmedPayments.add(payment);
            }
        }

        // Phase 1: Refund used deposit back into customer ledger (DEPOSIT_IN)
        for (Payment payment : confirmedPayments) {
            BigDecimal depositAmount = nonNull(payment.getDepositAmount());
            if (depositAmount.compareTo(BigDecimal.ZERO) > 0) {
                depositService.recordDepositIn(
                        lockedCustomer,
                        depositAmount,
                        "PAYMENT_DELETE",
                        payment.getId(),
                        "Pengembalian saldo deposit akibat penghapusan pembayaran " + payment.getNumber(),
                        username
                );
            }
        }

        // Phase 2: Reverse excess deposit created by payment (DEPOSIT_REFUND)
        for (Payment payment : confirmedPayments) {
            BigDecimal excess = nonNull(payment.getExcessAmount());
            if (excess.compareTo(BigDecimal.ZERO) > 0) {
                depositService.recordDepositRefund(
                        lockedCustomer,
                        excess,
                        "PAYMENT_DELETE",
                        payment.getId(),
                        "Pembatalan kelebihan pembayaran akibat penghapusan " + payment.getNumber(),
                        username
                );
            }
        }

        // Roll back allocated invoice paid amounts ONLY for previously CONFIRMED payments
        for (Payment payment : confirmedPayments) {
            List<PaymentAllocation> allocations = paymentAllocationRepository.findByPaymentId(payment.getId());
            for (PaymentAllocation allocation : allocations) {
                Long invoiceId = allocation.getInvoice().getId();
                if (skipInvoiceRollbackIds != null && skipInvoiceRollbackIds.contains(invoiceId)) {
                    continue;
                }
                Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                        .orElseThrow(() -> new AppException(ErrorCode.INVOICE_NOT_FOUND, "Faktur tidak ditemukan"));
                BigDecimal newPaid = nonNull(invoice.getPaidAmount())
                        .subtract(nonNull(allocation.getTotalSettled()))
                        .max(BigDecimal.ZERO);
                invoice.setPaidAmount(newPaid);
                invoice.updatePaymentStatus();
                invoiceRepository.save(invoice);
            }
            payment.setStatus(PaymentStatus.CANCELLED);
        }

        // Soft-delete all active payments (including already-CANCELLED ones without double reversal) and cascade active receipts
        int receiptsDeleted = 0;
        for (Payment payment : activePayments) {
            String effectiveReason = (reasonPrefix != null && !reasonPrefix.isBlank())
                    ? reasonPrefix + ": " + reason
                    : reason;
            payment.setDeletedAt(now);
            payment.setDeletedBy(username);
            payment.setDeleteReason(effectiveReason);
            payment.setUpdatedBy(username);
            payment.setUpdatedAt(now);
            paymentRepository.save(payment);

            if (softDeleteActiveReceiptForPayment(payment, reason, username, now)) {
                receiptsDeleted++;
            }
        }

        return receiptsDeleted;
    }

    protected boolean softDeleteActiveReceiptForPayment(
            Payment payment,
            String reason,
            String username,
            OffsetDateTime now
    ) {
        Optional<Receipt> activeReceiptOpt = receiptRepository.findByPaymentIdAndDeletedAtIsNull(payment.getId());
        if (activeReceiptOpt.isEmpty()) {
            return false;
        }
        Receipt receipt = activeReceiptOpt.get();
        receipt.setStatus(ReceiptStatus.CANCELLED);
        receipt.setDeletedAt(now);
        receipt.setDeletedBy(username);
        receipt.setDeleteReason("Otomatis terhapus bersama Pembayaran " + payment.getNumber() + ": " + reason);
        receiptRepository.save(receipt);
        return true;
    }

    protected String formatKegiatanLabel(Kegiatan kegiatan) {
        if (kegiatan.getName() != null && !kegiatan.getName().isBlank()) {
            return kegiatan.getCode() + " - " + kegiatan.getName();
        }
        return kegiatan.getCode();
    }

    protected DeleteImpactItemDTO toKegiatanImpactItem(Kegiatan kegiatan) {
        return new DeleteImpactItemDTO(
                kegiatan.getId(),
                formatKegiatanLabel(kegiatan),
                kegiatan.getStatus() != null ? kegiatan.getStatus().name() : null,
                null,
                kegiatan.getTotalAmount(),
                null
        );
    }

    protected DeleteImpactItemDTO toPenawaranImpactItem(Penawaran penawaran) {
        return new DeleteImpactItemDTO(
                penawaran.getId(),
                penawaran.getNumber(),
                penawaran.getStatus() != null ? penawaran.getStatus().name() : null,
                null,
                penawaran.getTotalAmount(),
                null
        );
    }

    protected DeleteImpactItemDTO toInvoiceImpactItem(Invoice invoice) {
        return new DeleteImpactItemDTO(
                invoice.getId(),
                invoice.getNumber(),
                invoice.getStatus() != null ? invoice.getStatus().name() : null,
                invoice.getPaymentStatus() != null ? invoice.getPaymentStatus().name() : null,
                invoice.getTotalAmount(),
                invoice.getPaidAmount()
        );
    }

    protected DeleteImpactItemDTO toPaymentImpactItem(Payment payment) {
        return new DeleteImpactItemDTO(
                payment.getId(),
                payment.getNumber(),
                payment.getStatus() != null ? payment.getStatus().name() : null,
                null,
                payment.getAmount(),
                null
        );
    }

    protected DeleteImpactItemDTO toReceiptImpactItem(Receipt receipt) {
        return new DeleteImpactItemDTO(
                receipt.getId(),
                receipt.getNumber(),
                receipt.getStatus() != null ? receipt.getStatus().name() : null,
                null,
                receipt.getAmount(),
                null
        );
    }

    protected BigDecimal nonNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
