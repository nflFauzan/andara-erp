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

    private final OperatorPasswordVerifier operatorPasswordVerifier;
    private final DepositService depositService;
    private final AuditLogService auditLogService;
    private final ReceiptRepository receiptRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final EntityManager entityManager;

    public TransactionDeleteService(
            OperatorPasswordVerifier operatorPasswordVerifier,
            DepositService depositService,
            AuditLogService auditLogService,
            ReceiptRepository receiptRepository,
            PaymentRepository paymentRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            InvoiceRepository invoiceRepository,
            CustomerRepository customerRepository,
            EntityManager entityManager
    ) {
        this.operatorPasswordVerifier = operatorPasswordVerifier;
        this.depositService = depositService;
        this.auditLogService = auditLogService;
        this.receiptRepository = receiptRepository;
        this.paymentRepository = paymentRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.invoiceRepository = invoiceRepository;
        this.customerRepository = customerRepository;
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
                        .subtract(nonNull(allocation.getAmount()))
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
