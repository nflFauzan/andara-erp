package com.andara.erp.service;

import com.andara.erp.common.exception.AppException;
import com.andara.erp.common.exception.ErrorCode;
import com.andara.erp.dto.delete.DeleteCascadeMode;
import com.andara.erp.dto.delete.DeleteImpactPreviewDTO;
import com.andara.erp.dto.delete.DeleteResultDTO;
import com.andara.erp.dto.delete.DeleteTransactionRequest;
import com.andara.erp.dto.deposit.UseDepositRequest;
import com.andara.erp.dto.payment.AllocationItemRequest;
import com.andara.erp.dto.payment.CreatePaymentRequest;
import com.andara.erp.dto.payment.PaymentDTO;
import com.andara.erp.dto.receipt.CreateReceiptRequest;
import com.andara.erp.dto.receipt.ReceiptDTO;
import com.andara.erp.entity.*;
import com.andara.erp.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/andara_erp",
        "spring.datasource.username=andara_user",
        "spring.datasource.password=andara_dev_password_123"
})
class TransactionDeleteServiceTest {

    @Autowired
    private OperatorPasswordVerifier operatorPasswordVerifier;

    @Autowired
    private TransactionDeleteService transactionDeleteService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private DepositService depositService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private ReceiptRepository receiptRepository;

    @Autowired
    private DepositTransactionRepository depositTransactionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final List<Long> createdReceiptIds = new ArrayList<>();
    private final List<Long> createdPaymentIds = new ArrayList<>();
    private final List<Long> createdInvoiceIds = new ArrayList<>();
    private final List<Long> createdCustomerIds = new ArrayList<>();

    @AfterEach
    void cleanupTestData() {
        for (Long receiptId : createdReceiptIds) {
            receiptRepository.findById(receiptId).ifPresent(receiptRepository::delete);
        }
        createdReceiptIds.clear();

        for (Long customerId : createdCustomerIds) {
            List<DepositTransaction> txs = depositTransactionRepository.findByCustomerIdOrderByCreatedAtDesc(customerId);
            if (!txs.isEmpty()) {
                depositTransactionRepository.deleteAll(txs);
            }
        }

        for (Long paymentId : createdPaymentIds) {
            paymentRepository.findById(paymentId).ifPresent(paymentRepository::delete);
        }
        createdPaymentIds.clear();

        for (Long invoiceId : createdInvoiceIds) {
            invoiceRepository.findById(invoiceId).ifPresent(invoiceRepository::delete);
        }
        createdInvoiceIds.clear();

        for (Long customerId : createdCustomerIds) {
            customerRepository.findById(customerId).ifPresent(customerRepository::delete);
        }
        createdCustomerIds.clear();
    }

    private Customer createTestCustomer(String suffix) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Customer customer = new Customer(
                "CUST-DEL-" + suffix + "-" + uid,
                "Customer Delete Test " + suffix,
                "PT Delete Test " + suffix,
                "Jl. Test No. 1",
                "08123456789",
                "del-" + uid + "@test.local",
                "PIC Test",
                "Test customer",
                "operator"
        );
        Customer saved = customerRepository.save(customer);
        createdCustomerIds.add(saved.getId());
        return saved;
    }

    private Invoice createTestInvoice(Customer customer, BigDecimal totalAmount, String suffix) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Invoice invoice = new Invoice();
        invoice.setNumber("INV-DEL-" + suffix + "-" + uid);
        invoice.setCustomer(customer);
        invoice.setDate(LocalDate.now());
        invoice.setDueDate(LocalDate.now().plusDays(14));
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        invoice.setTaxPpnType(TaxPpnType.NONE);
        invoice.setTaxPphType(TaxPphType.NONE);
        invoice.setCreatedBy("operator");
        invoice.setUpdatedBy("operator");
        InvoiceDetail detail = new InvoiceDetail("Jasa Uji " + suffix, BigDecimal.ONE, "Paket", totalAmount, 1);
        invoice.addDetail(detail);
        Invoice saved = invoiceRepository.save(invoice);
        createdInvoiceIds.add(saved.getId());
        return saved;
    }

    private PaymentDTO createTestPayment(Customer customer, BigDecimal cashAmount, BigDecimal depositAmount, Invoice invoice, BigDecimal allocatedAmount) {
        CreatePaymentRequest req = new CreatePaymentRequest();
        req.setCustomerId(customer.getId());
        req.setPaymentDate(LocalDate.now());
        BigDecimal cash = cashAmount != null ? cashAmount : BigDecimal.ZERO;
        BigDecimal dep = depositAmount != null ? depositAmount : BigDecimal.ZERO;
        req.setCashAmount(cash);
        req.setDepositAmount(dep);
        req.setAmount(cash.add(dep));
        req.setPaymentMethod(cash.compareTo(BigDecimal.ZERO) > 0 ? PaymentMethod.BANK_TRANSFER : PaymentMethod.DEPOSIT);
        if (invoice != null && allocatedAmount != null && allocatedAmount.compareTo(BigDecimal.ZERO) > 0) {
            AllocationItemRequest alloc = new AllocationItemRequest();
            alloc.setInvoiceId(invoice.getId());
            alloc.setAmount(allocatedAmount);
            req.setAllocations(List.of(alloc));
        }
        PaymentDTO dto = paymentService.createPayment(req, "operator");
        createdPaymentIds.add(dto.getId());
        return dto;
    }

    private ReceiptDTO createTestReceipt(Long paymentId) {
        ReceiptDTO dto = receiptService.generateReceipt(new CreateReceiptRequest(paymentId), "operator");
        createdReceiptIds.add(dto.getId());
        return dto;
    }

    @Test
    void testOperatorPasswordVerifier() {
        // 1. Seeded active OPERATOR with valid password passes without throwing
        assertDoesNotThrow(() ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("operator", "operator123"));

        // 2. Wrong password throws INVALID_CONFIRMATION_PASSWORD (HTTP 400)
        AppException wrongPasswordEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("operator", "wrong-password"));
        assertEquals(ErrorCode.INVALID_CONFIRMATION_PASSWORD, wrongPasswordEx.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, wrongPasswordEx.getErrorCode().getHttpStatus());
        assertEquals("Kata sandi Operator tidak sesuai", wrongPasswordEx.getMessage());

        // 3. Blank or null password throws INVALID_CONFIRMATION_PASSWORD (HTTP 400)
        AppException blankPasswordEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("operator", "   "));
        assertEquals(ErrorCode.INVALID_CONFIRMATION_PASSWORD, blankPasswordEx.getErrorCode());

        AppException nullPasswordEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("operator", null));
        assertEquals(ErrorCode.INVALID_CONFIRMATION_PASSWORD, nullPasswordEx.getErrorCode());

        // 4. ADMIN user throws FORBIDDEN (HTTP 403)
        AppException adminEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("admin", "admin123"));
        assertEquals(ErrorCode.FORBIDDEN, adminEx.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, adminEx.getErrorCode().getHttpStatus());

        // 5. Missing user throws USER_NOT_FOUND (HTTP 404)
        AppException missingUserEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("non_existent_operator_xyz", "operator123"));
        assertEquals(ErrorCode.USER_NOT_FOUND, missingUserEx.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, missingUserEx.getErrorCode().getHttpStatus());

        // 6. Inactive OPERATOR throws FORBIDDEN (HTTP 403)
        User inactiveOp = new User(
                "inactive_op_test_" + System.currentTimeMillis(),
                passwordEncoder.encode("secret123"),
                "Inactive Operator Test",
                Role.OPERATOR,
                false
        );
        inactiveOp = userRepository.save(inactiveOp);
        try {
            String inactiveUsername = inactiveOp.getUsername();
            AppException inactiveEx = assertThrows(AppException.class, () ->
                    operatorPasswordVerifier.verifyCurrentOperatorPassword(inactiveUsername, "secret123"));
            assertEquals(ErrorCode.FORBIDDEN, inactiveEx.getErrorCode());
            assertEquals(HttpStatus.FORBIDDEN, inactiveEx.getErrorCode().getHttpStatus());
        } finally {
            userRepository.delete(inactiveOp);
        }
    }

    @Test
    void testSoftDeleteReceiptAllowsReissuingNewReceiptForSamePayment() {
        Customer customer = createTestCustomer("RCP");
        Invoice invoice = createTestInvoice(customer, new BigDecimal("10000000.00"), "RCP");
        PaymentDTO payment = createTestPayment(customer, new BigDecimal("10000000.00"), BigDecimal.ZERO, invoice, new BigDecimal("10000000.00"));
        ReceiptDTO receipt1 = createTestReceipt(payment.getId());

        // Preview delete receipt
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteReceipt(receipt1.getId());
        assertEquals("RECEIPT", preview.getEntityType());
        assertEquals(receipt1.getId(), preview.getEntityId());
        assertEquals(receipt1.getNumber(), preview.getEntityNumber());
        assertTrue(preview.isCanDelete());
        assertFalse(preview.isSupportsModeSelection());
        assertEquals(DeleteCascadeMode.CASCADE_ALL, preview.getDefaultMode());
        assertTrue(preview.getAffectedInvoices().isEmpty());
        assertTrue(preview.getAffectedPayments().isEmpty());
        assertTrue(preview.getAffectedReceipts().isEmpty());

        // Trimmed reason validation (< 3 chars after trim)
        DeleteTransactionRequest shortReasonReq = new DeleteTransactionRequest("operator123", "  a  ", null);
        AppException reasonEx = assertThrows(AppException.class, () ->
                transactionDeleteService.softDeleteReceipt(receipt1.getId(), shortReasonReq, "operator"));
        assertEquals(HttpStatus.BAD_REQUEST, reasonEx.getErrorCode().getHttpStatus());

        // Soft-delete receipt 1
        DeleteTransactionRequest deleteReq = new DeleteTransactionRequest("operator123", "  Salah cetak nama penerima  ", null);
        DeleteResultDTO result = transactionDeleteService.softDeleteReceipt(receipt1.getId(), deleteReq, "operator");
        assertEquals("RECEIPT", result.getDeletedEntityType());
        assertEquals(receipt1.getId(), result.getDeletedEntityId());
        assertEquals(receipt1.getNumber(), result.getDeletedEntityNumber());
        assertEquals(0, result.getDetachedInvoicesCount());
        assertNotNull(result.getCascadedCount());
        assertEquals(0, result.getCascadedCount().getReceipts());
        assertEquals(0, result.getCascadedCount().getPayments());
        assertEquals(0, result.getCascadedCount().getInvoices());
        assertEquals(0, result.getCascadedCount().getAddendums());

        // Verify receipt 1 is soft-deleted and cancelled
        Receipt deletedReceipt = receiptRepository.findById(receipt1.getId()).orElseThrow();
        assertTrue(deletedReceipt.isDeleted());
        assertEquals(ReceiptStatus.CANCELLED, deletedReceipt.getStatus());
        assertEquals("operator", deletedReceipt.getDeletedBy());
        assertEquals("Salah cetak nama penerima", deletedReceipt.getDeleteReason());
        assertTrue(receiptRepository.findByIdAndDeletedAtIsNull(receipt1.getId()).isEmpty());

        // Verify underlying payment remains active
        Payment activePayment = paymentRepository.findByIdAndDeletedAtIsNull(payment.getId()).orElseThrow();
        assertEquals(PaymentStatus.CONFIRMED, activePayment.getStatus());

        // Re-issue a new receipt for the same payment_id (partial unique index allows this)
        ReceiptDTO receipt2 = createTestReceipt(payment.getId());
        assertNotNull(receipt2.getId());
        assertNotEquals(receipt1.getId(), receipt2.getId());
        assertNotEquals(receipt1.getNumber(), receipt2.getNumber());
        assertEquals(payment.getId(), receipt2.getPaymentId());
        assertEquals(ReceiptStatus.VALID, receipt2.getStatus());
    }

    @Test
    void testSoftDeleteConfirmedPaymentReversesInvoiceDepositAndCascadesReceipt() {
        Customer customer = createTestCustomer("PAY-REV");
        depositService.recordDepositIn(customer, new BigDecimal("3000000.00"), "INITIAL", 1L, "Saldo awal test", "operator");

        Invoice invoice = createTestInvoice(customer, new BigDecimal("10000000.00"), "PAY-REV");
        // Cash 9M + Deposit 3M = 12M total, allocated 10M to invoice -> excess 2M
        PaymentDTO payment = createTestPayment(
                customer,
                new BigDecimal("9000000.00"),
                new BigDecimal("3000000.00"),
                invoice,
                new BigDecimal("10000000.00")
        );
        ReceiptDTO receipt = createTestReceipt(payment.getId());

        // Pre-delete state checks: invoice PAID, deposit balance = 3M - 3M + 2M = 2M
        Invoice beforeInv = invoiceRepository.findById(invoice.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("10000000.00").compareTo(beforeInv.getPaidAmount()));
        assertEquals(InvoicePaymentStatus.PAID, beforeInv.getPaymentStatus());
        assertEquals(0, new BigDecimal("2000000.00").compareTo(depositService.getDepositBalance(customer.getId())));

        // Preview delete payment
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeletePayment(payment.getId());
        assertEquals("PAYMENT", preview.getEntityType());
        assertTrue(preview.isCanDelete());
        assertTrue(preview.getBlockers().isEmpty());
        assertFalse(preview.getWarnings().isEmpty());
        assertEquals(1, preview.getAffectedInvoices().size());
        assertEquals(invoice.getId(), preview.getAffectedInvoices().get(0).getId());
        assertEquals(1, preview.getAffectedReceipts().size());
        assertEquals(receipt.getId(), preview.getAffectedReceipts().get(0).getId());

        // Execute soft-delete payment
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Input pembayaran ganda", null);
        DeleteResultDTO result = transactionDeleteService.softDeletePayment(payment.getId(), req, "operator");
        assertEquals("PAYMENT", result.getDeletedEntityType());
        assertEquals(payment.getId(), result.getDeletedEntityId());
        assertEquals(1, result.getCascadedCount().getReceipts());

        // Verify payment is soft-deleted and cancelled
        Payment deletedPayment = paymentRepository.findById(payment.getId()).orElseThrow();
        assertTrue(deletedPayment.isDeleted());
        assertEquals(PaymentStatus.CANCELLED, deletedPayment.getStatus());
        assertEquals("operator", deletedPayment.getDeletedBy());
        assertEquals("Input pembayaran ganda", deletedPayment.getDeleteReason());

        // Verify invoice paidAmount rolled back to 0 and status reverted to UNPAID
        Invoice afterInv = invoiceRepository.findById(invoice.getId()).orElseThrow();
        assertEquals(0, BigDecimal.ZERO.compareTo(afterInv.getPaidAmount()));
        assertEquals(InvoicePaymentStatus.UNPAID, afterInv.getPaymentStatus());

        // Verify deposit ledger reversed both depositAmount (+3M) and excess (-2M) -> back to 3M
        assertEquals(0, new BigDecimal("3000000.00").compareTo(depositService.getDepositBalance(customer.getId())));

        // Verify receipt cascaded to soft-deleted + CANCELLED
        Receipt cascadedReceipt = receiptRepository.findById(receipt.getId()).orElseThrow();
        assertTrue(cascadedReceipt.isDeleted());
        assertEquals(ReceiptStatus.CANCELLED, cascadedReceipt.getStatus());
        assertEquals("operator", cascadedReceipt.getDeletedBy());
        assertTrue(cascadedReceipt.getDeleteReason().contains(payment.getNumber()));
    }

    @Test
    void testSoftDeleteAlreadyCancelledPaymentDoesNotDoubleReverse() {
        Customer customer = createTestCustomer("NO-DBL");
        depositService.recordDepositIn(customer, new BigDecimal("1000000.00"), "INITIAL", 2L, "Saldo awal", "operator");

        Invoice invoice = createTestInvoice(customer, new BigDecimal("5000000.00"), "NO-DBL");
        // Payment 1: cash 4M + deposit 1M = 5M allocated to invoice
        PaymentDTO payment1 = createTestPayment(
                customer,
                new BigDecimal("4000000.00"),
                new BigDecimal("1000000.00"),
                invoice,
                new BigDecimal("5000000.00")
        );

        // Cancel payment 1 normally -> refunds 1M deposit and rolls back invoice paidAmount to 0
        paymentService.cancelPayment(payment1.getId(), "operator");
        assertEquals(0, new BigDecimal("1000000.00").compareTo(depositService.getDepositBalance(customer.getId())));

        // Create a second active payment of 2M on the same invoice (so invoice paidAmount = 2M, PARTIAL)
        createTestPayment(customer, new BigDecimal("2000000.00"), BigDecimal.ZERO, invoice, new BigDecimal("2000000.00"));

        int ledgerCountBefore = depositTransactionRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId()).size();
        BigDecimal balanceBefore = depositService.getDepositBalance(customer.getId());

        // Now soft-delete the already-CANCELLED payment 1
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Bersihkan riwayat batal", null);
        DeleteResultDTO result = transactionDeleteService.softDeletePayment(payment1.getId(), req, "operator");
        assertEquals("PAYMENT", result.getDeletedEntityType());
        assertEquals(0, result.getCascadedCount().getReceipts());

        // Payment 1 is marked soft-deleted
        Payment deletedPayment = paymentRepository.findById(payment1.getId()).orElseThrow();
        assertTrue(deletedPayment.isDeleted());
        assertEquals(PaymentStatus.CANCELLED, deletedPayment.getStatus());

        // Anti-double-reversal: deposit balance & ledger rows MUST NOT change, invoice paidAmount MUST remain 2M
        assertEquals(0, balanceBefore.compareTo(depositService.getDepositBalance(customer.getId())));
        assertEquals(ledgerCountBefore, depositTransactionRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId()).size());

        Invoice afterInv = invoiceRepository.findById(invoice.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("2000000.00").compareTo(afterInv.getPaidAmount()));
        assertEquals(InvoicePaymentStatus.PARTIAL, afterInv.getPaymentStatus());
    }

    @Test
    void testSoftDeletePaymentBlockedWhenExcessDepositAlreadySpent() {
        Customer customer = createTestCustomer("BLK-EXC");
        Invoice invoice1 = createTestInvoice(customer, new BigDecimal("5000000.00"), "BLK-1");
        Invoice invoice2 = createTestInvoice(customer, new BigDecimal("3000000.00"), "BLK-2");

        // Payment 1: cash 8M, allocated 5M to invoice1 -> excess 3M enters deposit
        PaymentDTO payment1 = createTestPayment(
                customer,
                new BigDecimal("8000000.00"),
                BigDecimal.ZERO,
                invoice1,
                new BigDecimal("5000000.00")
        );
        assertEquals(0, new BigDecimal("3000000.00").compareTo(depositService.getDepositBalance(customer.getId())));

        // Spend the 3M excess deposit on invoice2
        UseDepositRequest useReq = new UseDepositRequest();
        useReq.setCustomerId(customer.getId());
        useReq.setInvoiceId(invoice2.getId());
        useReq.setAmount(new BigDecimal("3000000.00"));
        useReq.setNotes("Pakai deposit ke faktur 2");
        depositService.useDeposit(useReq, "operator");
        assertEquals(0, BigDecimal.ZERO.compareTo(depositService.getDepositBalance(customer.getId())));

        // Preview must report canDelete = false with blocker
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeletePayment(payment1.getId());
        assertFalse(preview.isCanDelete());
        assertFalse(preview.getBlockers().isEmpty());

        // Execute soft-delete must fail with CONFLICT
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Coba hapus pembayaran dengan excess terpakai", null);
        AppException conflictEx = assertThrows(AppException.class, () ->
                transactionDeleteService.softDeletePayment(payment1.getId(), req, "operator"));
        assertEquals(ErrorCode.CONFLICT, conflictEx.getErrorCode());

        // Payment 1 and Invoice 1 remain untouched
        Payment stillActive = paymentRepository.findByIdAndDeletedAtIsNull(payment1.getId()).orElseThrow();
        assertEquals(PaymentStatus.CONFIRMED, stillActive.getStatus());
        Invoice stillPaid = invoiceRepository.findById(invoice1.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("5000000.00").compareTo(stillPaid.getPaidAmount()));
        assertEquals(InvoicePaymentStatus.PAID, stillPaid.getPaymentStatus());
    }
}
