package com.andara.erp.service;

import com.andara.erp.common.exception.AppException;
import com.andara.erp.common.exception.ErrorCode;
import com.andara.erp.dto.delete.DeleteCascadeMode;
import com.andara.erp.dto.delete.DeleteImpactPreviewDTO;
import com.andara.erp.dto.delete.DeleteResultDTO;
import com.andara.erp.dto.delete.DeleteTransactionRequest;
import com.andara.erp.dto.deposit.UseDepositRequest;
import com.andara.erp.dto.invoice.PenawaranBillableItemDTO;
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
    private InvoiceService invoiceService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private KegiatanRepository kegiatanRepository;

    @Autowired
    private PenawaranRepository penawaranRepository;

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
    private final List<Long> createdPenawaranIds = new ArrayList<>();
    private final List<Long> createdKegiatanIds = new ArrayList<>();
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

        // Delete invoices in reverse creation order so child/settlement/retention FK references are removed first
        for (int i = createdInvoiceIds.size() - 1; i >= 0; i--) {
            invoiceRepository.findById(createdInvoiceIds.get(i)).ifPresent(invoiceRepository::delete);
        }
        createdInvoiceIds.clear();

        for (int i = createdPenawaranIds.size() - 1; i >= 0; i--) {
            penawaranRepository.findById(createdPenawaranIds.get(i)).ifPresent(penawaranRepository::delete);
        }
        createdPenawaranIds.clear();

        for (int i = createdKegiatanIds.size() - 1; i >= 0; i--) {
            kegiatanRepository.findById(createdKegiatanIds.get(i)).ifPresent(kegiatanRepository::delete);
        }
        createdKegiatanIds.clear();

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

    @Test
    void testSoftDeleteIssuedInvoiceWithoutPaymentsReleasesSphBillableQuota() {
        Customer customer = createTestCustomer("INV-SPH");
        String uid = UUID.randomUUID().toString().substring(0, 8);

        Penawaran sph = new Penawaran();
        sph.setNumber("SPH-DEL-" + uid);
        sph.setCustomer(customer);
        sph.setDate(LocalDate.now());
        sph.setStatus(PenawaranStatus.APPROVED);
        sph.setCreatedBy("operator");
        sph.setUpdatedBy("operator");
        PenawaranDetail sphDetail = new PenawaranDetail("Jasa Pengujian Beton", new BigDecimal("10.00"), "Titik", new BigDecimal("1000000.00"), 1);
        sph.addDetail(sphDetail);
        sph = penawaranRepository.save(sph);
        createdPenawaranIds.add(sph.getId());
        PenawaranDetail savedSphDetail = sph.getDetails().get(0);

        Invoice invoice = new Invoice();
        invoice.setNumber("INV-DEL-SPH-" + uid);
        invoice.setCustomer(customer);
        invoice.setSourcePenawaran(sph);
        invoice.setDate(LocalDate.now());
        invoice.setDueDate(LocalDate.now().plusDays(14));
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        invoice.setTaxPpnType(TaxPpnType.NONE);
        invoice.setTaxPphType(TaxPphType.NONE);
        invoice.setCreatedBy("operator");
        invoice.setUpdatedBy("operator");
        InvoiceDetail invDetail = new InvoiceDetail("Jasa Pengujian Beton", new BigDecimal("10.00"), "Titik", new BigDecimal("1000000.00"), 1);
        invDetail.setSourcePenawaran(sph);
        invDetail.setSourcePenawaranDetail(savedSphDetail);
        invoice.addDetail(invDetail);
        invoice = invoiceRepository.save(invoice);
        createdInvoiceIds.add(invoice.getId());

        // Before delete: SPH item is fully billed (10 / 10)
        List<PenawaranBillableItemDTO> billableBefore = invoiceService.getBillableItemsFromPenawaran(sph.getId());
        assertEquals(1, billableBefore.size());
        assertEquals(0, new BigDecimal("10.00").compareTo(billableBefore.get(0).getAlreadyBilledVolume()));
        assertEquals(0, BigDecimal.ZERO.compareTo(billableBefore.get(0).getRemainingBillableVolume()));
        assertTrue(billableBefore.get(0).isFullyBilled());

        // Preview delete invoice
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteInvoice(invoice.getId());
        assertEquals("INVOICE", preview.getEntityType());
        assertEquals(invoice.getId(), preview.getEntityId());
        assertEquals(invoice.getNumber(), preview.getEntityNumber());
        assertTrue(preview.isCanDelete());
        assertFalse(preview.isSupportsModeSelection());
        assertEquals(DeleteCascadeMode.CASCADE_ALL, preview.getDefaultMode());
        assertTrue(preview.getAffectedInvoices().isEmpty());
        assertTrue(preview.getAffectedPayments().isEmpty());
        assertTrue(preview.getAffectedReceipts().isEmpty());
        assertTrue(preview.getSharedPaymentExternalInvoices().isEmpty());
        assertEquals(0, BigDecimal.ZERO.compareTo(preview.getDirectDepositRefundAmount()));

        // Execute soft-delete
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "  Salah terbit faktur ke SPH  ", null);
        DeleteResultDTO result = transactionDeleteService.softDeleteInvoice(invoice.getId(), req, "operator");
        assertEquals("INVOICE", result.getDeletedEntityType());
        assertEquals(invoice.getId(), result.getDeletedEntityId());
        assertEquals(invoice.getNumber(), result.getDeletedEntityNumber());
        assertEquals(0, result.getCascadedCount().getInvoices());
        assertEquals(0, result.getCascadedCount().getPayments());
        assertEquals(0, result.getCascadedCount().getReceipts());

        Invoice deletedInv = invoiceRepository.findById(invoice.getId()).orElseThrow();
        assertTrue(deletedInv.isDeleted());
        assertEquals(InvoiceStatus.CANCELLED, deletedInv.getStatus());
        assertEquals("operator", deletedInv.getDeletedBy());
        assertEquals("Salah terbit faktur ke SPH", deletedInv.getDeleteReason());

        // After delete: SPH billable quota is fully released (0 billed, 10 remaining)
        List<PenawaranBillableItemDTO> billableAfter = invoiceService.getBillableItemsFromPenawaran(sph.getId());
        assertEquals(1, billableAfter.size());
        assertEquals(0, BigDecimal.ZERO.compareTo(billableAfter.get(0).getAlreadyBilledVolume()));
        assertEquals(0, new BigDecimal("10.00").compareTo(billableAfter.get(0).getRemainingBillableVolume()));
        assertFalse(billableAfter.get(0).isFullyBilled());
    }

    @Test
    void testSoftDeleteInvoiceWithDirectDepositUsageRefundsCustomerDeposit() {
        Customer customer = createTestCustomer("INV-DEP");
        depositService.recordDepositIn(customer, new BigDecimal("5000000.00"), "INITIAL", 10L, "Saldo awal deposit", "operator");

        Invoice invoice = createTestInvoice(customer, new BigDecimal("5000000.00"), "INV-DEP");

        UseDepositRequest useReq = new UseDepositRequest();
        useReq.setCustomerId(customer.getId());
        useReq.setInvoiceId(invoice.getId());
        useReq.setAmount(new BigDecimal("3000000.00"));
        useReq.setNotes("Pakai deposit langsung ke faktur");
        depositService.useDeposit(useReq, "operator");

        assertEquals(0, new BigDecimal("2000000.00").compareTo(depositService.getDepositBalance(customer.getId())));

        // Preview must report directDepositRefundAmount = 3M and warning
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteInvoice(invoice.getId());
        assertTrue(preview.isCanDelete());
        assertEquals(0, new BigDecimal("3000000.00").compareTo(preview.getDirectDepositRefundAmount()));
        assertFalse(preview.getWarnings().isEmpty());

        // DETACH_ONLY is rejected for invoice delete when direct deposit usage exists
        DeleteTransactionRequest detachReq = new DeleteTransactionRequest("operator123", "Coba detach", DeleteCascadeMode.DETACH_ONLY);
        AppException modeEx = assertThrows(AppException.class, () ->
                transactionDeleteService.softDeleteInvoice(invoice.getId(), detachReq, "operator"));
        assertEquals(ErrorCode.INVALID_REQUEST, modeEx.getErrorCode());

        // Execute soft-delete
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Batal faktur dengan deposit langsung", DeleteCascadeMode.CASCADE_ALL);
        DeleteResultDTO result = transactionDeleteService.softDeleteInvoice(invoice.getId(), req, "operator");
        assertEquals("INVOICE", result.getDeletedEntityType());
        assertEquals(invoice.getId(), result.getDeletedEntityId());

        // Deposit balance restored to 5M via DEPOSIT_IN ledger row with referenceType=INVOICE_DELETE
        assertEquals(0, new BigDecimal("5000000.00").compareTo(depositService.getDepositBalance(customer.getId())));
        List<DepositTransaction> ledger = depositTransactionRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId());
        boolean hasInvoiceDeleteRefund = ledger.stream().anyMatch(tx ->
                tx.getType() == DepositTransactionType.DEPOSIT_IN
                        && "INVOICE_DELETE".equals(tx.getReferenceType())
                        && invoice.getId().equals(tx.getReferenceId())
                        && new BigDecimal("3000000.00").compareTo(tx.getAmount()) == 0
        );
        assertTrue(hasInvoiceDeleteRefund, "Expected DEPOSIT_IN ledger row with referenceType=INVOICE_DELETE and referenceId=invoice.id");

        Invoice deletedInv = invoiceRepository.findById(invoice.getId()).orElseThrow();
        assertTrue(deletedInv.isDeleted());
        assertEquals(InvoiceStatus.CANCELLED, deletedInv.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(deletedInv.getPaidAmount()));
        assertEquals(InvoicePaymentStatus.UNPAID, deletedInv.getPaymentStatus());
    }

    @Test
    void testSoftDeleteDpInvoiceBlockedWhenReferencedByActiveSettlementInvoice() {
        Customer customer = createTestCustomer("INV-DP-BLK");
        Invoice dpInvoice = createTestInvoice(customer, new BigDecimal("3000000.00"), "DP");

        Invoice settlementInvoice = createTestInvoice(customer, new BigDecimal("7000000.00"), "SETTLE");
        settlementInvoice.setPreviousDpInvoice(dpInvoice);
        settlementInvoice = invoiceRepository.save(settlementInvoice);

        // Preview must report blocker referencing settlement invoice number
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteInvoice(dpInvoice.getId());
        assertFalse(preview.isCanDelete());
        assertFalse(preview.getBlockers().isEmpty());
        String settlementNumber = settlementInvoice.getNumber();
        assertTrue(preview.getBlockers().stream().anyMatch(b -> b.contains(settlementNumber)));

        // Execute soft-delete must fail with CONFLICT
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Coba hapus faktur DP", null);
        AppException conflictEx = assertThrows(AppException.class, () ->
                transactionDeleteService.softDeleteInvoice(dpInvoice.getId(), req, "operator"));
        assertEquals(ErrorCode.CONFLICT, conflictEx.getErrorCode());
        assertTrue(conflictEx.getMessage().contains(settlementNumber));

        // DP invoice remains active
        Invoice stillActive = invoiceRepository.findByIdAndDeletedAtIsNull(dpInvoice.getId()).orElseThrow();
        assertEquals(InvoiceStatus.ISSUED, stillActive.getStatus());
    }

    @Test
    void testSoftDeleteInvoiceWithSharedPaymentWarnsExternalInvoiceAndRevertsBoth() {
        Customer customer = createTestCustomer("INV-SHARED");
        Invoice invoiceA = createTestInvoice(customer, new BigDecimal("5000000.00"), "SHR-A");
        Invoice invoiceB = createTestInvoice(customer, new BigDecimal("5000000.00"), "SHR-B");

        // Single payment of 10M allocated 5M to Invoice A and 5M to Invoice B
        CreatePaymentRequest payReq = new CreatePaymentRequest();
        payReq.setCustomerId(customer.getId());
        payReq.setPaymentDate(LocalDate.now());
        payReq.setCashAmount(new BigDecimal("10000000.00"));
        payReq.setDepositAmount(BigDecimal.ZERO);
        payReq.setAmount(new BigDecimal("10000000.00"));
        payReq.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        AllocationItemRequest allocA = new AllocationItemRequest();
        allocA.setInvoiceId(invoiceA.getId());
        allocA.setAmount(new BigDecimal("5000000.00"));
        AllocationItemRequest allocB = new AllocationItemRequest();
        allocB.setInvoiceId(invoiceB.getId());
        allocB.setAmount(new BigDecimal("5000000.00"));
        payReq.setAllocations(List.of(allocA, allocB));
        PaymentDTO sharedPayment = paymentService.createPayment(payReq, "operator");
        createdPaymentIds.add(sharedPayment.getId());
        ReceiptDTO receipt = createTestReceipt(sharedPayment.getId());

        // Preview on Invoice A must list shared payment, receipt, external Invoice B, and cross-invoice warning
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteInvoice(invoiceA.getId());
        assertTrue(preview.isCanDelete());
        assertEquals(1, preview.getAffectedPayments().size());
        assertEquals(sharedPayment.getId(), preview.getAffectedPayments().get(0).getId());
        assertEquals(1, preview.getAffectedReceipts().size());
        assertEquals(receipt.getId(), preview.getAffectedReceipts().get(0).getId());
        assertEquals(1, preview.getSharedPaymentExternalInvoices().size());
        assertEquals(invoiceB.getId(), preview.getSharedPaymentExternalInvoices().get(0).getId());
        assertTrue(preview.getWarnings().stream().anyMatch(w -> w.toLowerCase().contains("lintas faktur")));

        // Execute soft-delete on Invoice A
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Hapus faktur A dengan pembayaran gabungan", null);
        DeleteResultDTO result = transactionDeleteService.softDeleteInvoice(invoiceA.getId(), req, "operator");
        assertEquals("INVOICE", result.getDeletedEntityType());
        assertEquals(0, result.getCascadedCount().getInvoices());
        assertEquals(1, result.getCascadedCount().getPayments());
        assertEquals(1, result.getCascadedCount().getReceipts());

        // Invoice A is soft-deleted & cancelled; shared payment & receipt are soft-deleted & cancelled
        Invoice afterA = invoiceRepository.findById(invoiceA.getId()).orElseThrow();
        assertTrue(afterA.isDeleted());
        assertEquals(InvoiceStatus.CANCELLED, afterA.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(afterA.getPaidAmount()));

        Payment afterPay = paymentRepository.findById(sharedPayment.getId()).orElseThrow();
        assertTrue(afterPay.isDeleted());
        assertEquals(PaymentStatus.CANCELLED, afterPay.getStatus());

        Receipt afterReceipt = receiptRepository.findById(receipt.getId()).orElseThrow();
        assertTrue(afterReceipt.isDeleted());
        assertEquals(ReceiptStatus.CANCELLED, afterReceipt.getStatus());

        // External Invoice B remains ACTIVE, but its paidAmount & paymentStatus are reverted to UNPAID (0)
        Invoice afterB = invoiceRepository.findByIdAndDeletedAtIsNull(invoiceB.getId()).orElseThrow();
        assertEquals(InvoiceStatus.ISSUED, afterB.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(afterB.getPaidAmount()));
        assertEquals(InvoicePaymentStatus.UNPAID, afterB.getPaymentStatus());
    }

    @Test
    void testSoftDeleteSettlementInvoiceCascadesRetentionCompanionInvoice() {
        Customer customer = createTestCustomer("INV-RET");
        Invoice settlementInvoice = createTestInvoice(customer, new BigDecimal("8000000.00"), "STL");

        Invoice retentionInvoice = createTestInvoice(customer, new BigDecimal("2000000.00"), "RET");
        retentionInvoice.setIsRetentionInvoice(true);
        retentionInvoice.setParentSettlementInvoice(settlementInvoice);
        retentionInvoice = invoiceRepository.save(retentionInvoice);

        PaymentDTO settlePay = createTestPayment(customer, new BigDecimal("8000000.00"), BigDecimal.ZERO, settlementInvoice, new BigDecimal("8000000.00"));
        ReceiptDTO settleReceipt = createTestReceipt(settlePay.getId());
        PaymentDTO retentionPay = createTestPayment(customer, new BigDecimal("2000000.00"), BigDecimal.ZERO, retentionInvoice, new BigDecimal("2000000.00"));

        // Preview on settlement invoice must include companion retention invoice, both payments, and receipt
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteInvoice(settlementInvoice.getId());
        assertTrue(preview.isCanDelete());
        assertEquals(1, preview.getAffectedInvoices().size());
        assertEquals(retentionInvoice.getId(), preview.getAffectedInvoices().get(0).getId());
        assertEquals(2, preview.getAffectedPayments().size());
        assertEquals(1, preview.getAffectedReceipts().size());
        assertEquals(settleReceipt.getId(), preview.getAffectedReceipts().get(0).getId());
        assertFalse(preview.getWarnings().isEmpty());

        // Execute soft-delete on settlement invoice
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Hapus faktur pelunasan beserta retensi", null);
        DeleteResultDTO result = transactionDeleteService.softDeleteInvoice(settlementInvoice.getId(), req, "operator");
        assertEquals("INVOICE", result.getDeletedEntityType());
        assertEquals(settlementInvoice.getId(), result.getDeletedEntityId());
        assertEquals(1, result.getCascadedCount().getInvoices());
        assertEquals(2, result.getCascadedCount().getPayments());
        assertEquals(1, result.getCascadedCount().getReceipts());

        // Settlement & companion retention invoices are both soft-deleted & cancelled
        Invoice afterSettlement = invoiceRepository.findById(settlementInvoice.getId()).orElseThrow();
        assertTrue(afterSettlement.isDeleted());
        assertEquals(InvoiceStatus.CANCELLED, afterSettlement.getStatus());

        Invoice afterRetention = invoiceRepository.findById(retentionInvoice.getId()).orElseThrow();
        assertTrue(afterRetention.isDeleted());
        assertEquals(InvoiceStatus.CANCELLED, afterRetention.getStatus());
        assertTrue(afterRetention.getDeleteReason().contains(settlementInvoice.getNumber()));

        // Both payments and receipt are soft-deleted & cancelled
        assertTrue(paymentRepository.findById(settlePay.getId()).orElseThrow().isDeleted());
        assertTrue(paymentRepository.findById(retentionPay.getId()).orElseThrow().isDeleted());
        assertTrue(receiptRepository.findById(settleReceipt.getId()).orElseThrow().isDeleted());
    }

    private Penawaran createTestSph(Customer customer, String suffix, BigDecimal unitPrice, BigDecimal qty) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Penawaran sph = new Penawaran();
        sph.setNumber("SPH-DEL-" + suffix + "-" + uid);
        sph.setCustomer(customer);
        sph.setDate(LocalDate.now());
        sph.setStatus(PenawaranStatus.APPROVED);
        sph.setCreatedBy("operator");
        sph.setUpdatedBy("operator");
        PenawaranDetail detail = new PenawaranDetail("Jasa " + suffix, qty, "Paket", unitPrice, 1);
        sph.addDetail(detail);
        Penawaran saved = penawaranRepository.save(sph);
        createdPenawaranIds.add(saved.getId());
        return saved;
    }

    private Penawaran createTestAddendum(Penawaran parentSph, String suffix, BigDecimal unitPrice) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Penawaran addendum = new Penawaran();
        addendum.setNumber("SPH-ADD-" + suffix + "-" + uid);
        addendum.setCustomer(parentSph.getCustomer());
        addendum.setParentPenawaran(parentSph);
        addendum.setIsAddendum(true);
        addendum.setAddendumNumberIndex(1);
        addendum.setDate(LocalDate.now());
        addendum.setStatus(PenawaranStatus.APPROVED);
        addendum.setCreatedBy("operator");
        addendum.setUpdatedBy("operator");
        PenawaranDetail detail = new PenawaranDetail("Addendum " + suffix, BigDecimal.ONE, "Paket", unitPrice, 1);
        addendum.addDetail(detail);
        Penawaran saved = penawaranRepository.save(addendum);
        createdPenawaranIds.add(saved.getId());
        return saved;
    }

    private Invoice createTestInvoiceForSph(Customer customer, Penawaran sph, String suffix, BigDecimal totalAmount) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Invoice invoice = new Invoice();
        invoice.setNumber("INV-SPH-" + suffix + "-" + uid);
        invoice.setCustomer(customer);
        invoice.setSourcePenawaran(sph);
        invoice.setDate(LocalDate.now());
        invoice.setDueDate(LocalDate.now().plusDays(14));
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        invoice.setTaxPpnType(TaxPpnType.NONE);
        invoice.setTaxPphType(TaxPphType.NONE);
        invoice.setCreatedBy("operator");
        invoice.setUpdatedBy("operator");
        InvoiceDetail detail = new InvoiceDetail("Tagihan " + suffix, BigDecimal.ONE, "Paket", totalAmount, 1);
        detail.setSourcePenawaran(sph);
        if (!sph.getDetails().isEmpty()) {
            detail.setSourcePenawaranDetail(sph.getDetails().get(0));
        }
        invoice.addDetail(detail);
        Invoice saved = invoiceRepository.save(invoice);
        createdInvoiceIds.add(saved.getId());
        return saved;
    }

    @Test
    void testSoftDeleteSphDetachOnlyUnlinksPaidInvoiceAndPreservesFinancials() {
        Customer customer = createTestCustomer("SPH-DET");
        Penawaran sph = createTestSph(customer, "DET", new BigDecimal("10000000.00"), BigDecimal.ONE);
        Penawaran addendum = createTestAddendum(sph, "DET", new BigDecimal("2000000.00"));

        Invoice invoice = createTestInvoiceForSph(customer, sph, "DET", new BigDecimal("10000000.00"));
        PaymentDTO payment = createTestPayment(
                customer,
                new BigDecimal("10000000.00"),
                BigDecimal.ZERO,
                invoice,
                new BigDecimal("10000000.00")
        );
        ReceiptDTO receipt = createTestReceipt(payment.getId());

        // Preview must support mode selection with default DETACH_ONLY and list addendum, invoice, payment, receipt
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeletePenawaran(sph.getId());
        assertEquals("PENAWARAN", preview.getEntityType());
        assertEquals(sph.getId(), preview.getEntityId());
        assertEquals(sph.getNumber(), preview.getEntityNumber());
        assertTrue(preview.isCanDelete());
        assertTrue(preview.isSupportsModeSelection());
        assertEquals(DeleteCascadeMode.DETACH_ONLY, preview.getDefaultMode());
        assertEquals(1, preview.getAffectedAddendums().size());
        assertEquals(addendum.getId(), preview.getAffectedAddendums().get(0).getId());
        assertEquals(1, preview.getAffectedInvoices().size());
        assertEquals(invoice.getId(), preview.getAffectedInvoices().get(0).getId());
        assertEquals(1, preview.getAffectedPayments().size());
        assertEquals(1, preview.getAffectedReceipts().size());

        // Execute DETACH_ONLY (also testing default when cascadeMode is null)
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "  SPH lama dibersihkan tanpa ganggu faktur  ", null);
        DeleteResultDTO result = transactionDeleteService.softDeletePenawaran(sph.getId(), req, "operator");
        assertEquals("PENAWARAN", result.getDeletedEntityType());
        assertEquals(sph.getId(), result.getDeletedEntityId());
        assertEquals(DeleteCascadeMode.DETACH_ONLY, result.getCascadeMode());
        assertEquals(1, result.getDetachedInvoicesCount());
        assertEquals(1, result.getCascadedCount().getAddendums());
        assertEquals(0, result.getCascadedCount().getInvoices());
        assertEquals(0, result.getCascadedCount().getPayments());
        assertEquals(0, result.getCascadedCount().getReceipts());

        // SPH and Addendum are soft-deleted and CANCELLED
        Penawaran afterSph = penawaranRepository.findById(sph.getId()).orElseThrow();
        assertTrue(afterSph.isDeleted());
        assertEquals(PenawaranStatus.CANCELLED, afterSph.getStatus());
        assertEquals("operator", afterSph.getDeletedBy());
        assertEquals("SPH lama dibersihkan tanpa ganggu faktur", afterSph.getDeleteReason());

        Penawaran afterAddendum = penawaranRepository.findById(addendum.getId()).orElseThrow();
        assertTrue(afterAddendum.isDeleted());
        assertEquals(PenawaranStatus.CANCELLED, afterAddendum.getStatus());

        // Invoice remains ACTIVE and PAID, but unlinked from deleted SPH
        Invoice afterInv = invoiceRepository.findByIdAndDeletedAtIsNull(invoice.getId()).orElseThrow();
        assertEquals(InvoiceStatus.ISSUED, afterInv.getStatus());
        assertEquals(InvoicePaymentStatus.PAID, afterInv.getPaymentStatus());
        assertEquals(0, new BigDecimal("10000000.00").compareTo(afterInv.getPaidAmount()));
        assertNull(afterInv.getSourcePenawaran());
        assertTrue(invoiceRepository.findActiveByAnyPenawaranIdIn(List.of(sph.getId(), addendum.getId())).isEmpty());

        // Payment and Receipt remain ACTIVE and untouched
        Payment afterPay = paymentRepository.findByIdAndDeletedAtIsNull(payment.getId()).orElseThrow();
        assertEquals(PaymentStatus.CONFIRMED, afterPay.getStatus());
        Receipt afterReceipt = receiptRepository.findByIdAndDeletedAtIsNull(receipt.getId()).orElseThrow();
        assertEquals(ReceiptStatus.VALID, afterReceipt.getStatus());
    }

    @Test
    void testSoftDeleteSphCascadeAllDeletesFullChainAndReversesFinancials() {
        Customer customer = createTestCustomer("SPH-CAS");
        depositService.recordDepositIn(customer, new BigDecimal("2000000.00"), "INITIAL", 20L, "Saldo awal", "operator");

        Penawaran sph = createTestSph(customer, "CAS", new BigDecimal("10000000.00"), BigDecimal.ONE);
        Penawaran addendum = createTestAddendum(sph, "CAS", new BigDecimal("3000000.00"));
        Invoice invoice = createTestInvoiceForSph(customer, sph, "CAS", new BigDecimal("10000000.00"));

        // Cash 9M + Deposit 2M = 11M, allocated 10M -> excess 1M -> deposit balance becomes 2M - 2M + 1M = 1M
        PaymentDTO payment = createTestPayment(
                customer,
                new BigDecimal("9000000.00"),
                new BigDecimal("2000000.00"),
                invoice,
                new BigDecimal("10000000.00")
        );
        ReceiptDTO receipt = createTestReceipt(payment.getId());
        assertEquals(0, new BigDecimal("1000000.00").compareTo(depositService.getDepositBalance(customer.getId())));

        // Execute CASCADE_ALL
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Batal proyek keseluruhan", DeleteCascadeMode.CASCADE_ALL);
        DeleteResultDTO result = transactionDeleteService.softDeletePenawaran(sph.getId(), req, "operator");
        assertEquals("PENAWARAN", result.getDeletedEntityType());
        assertEquals(sph.getId(), result.getDeletedEntityId());
        assertEquals(DeleteCascadeMode.CASCADE_ALL, result.getCascadeMode());
        assertEquals(0, result.getDetachedInvoicesCount());
        assertEquals(1, result.getCascadedCount().getAddendums());
        assertEquals(1, result.getCascadedCount().getInvoices());
        assertEquals(1, result.getCascadedCount().getPayments());
        assertEquals(1, result.getCascadedCount().getReceipts());

        // Entire chain is soft-deleted & CANCELLED
        assertTrue(penawaranRepository.findById(sph.getId()).orElseThrow().isDeleted());
        assertEquals(PenawaranStatus.CANCELLED, penawaranRepository.findById(sph.getId()).orElseThrow().getStatus());
        assertTrue(penawaranRepository.findById(addendum.getId()).orElseThrow().isDeleted());
        assertTrue(invoiceRepository.findById(invoice.getId()).orElseThrow().isDeleted());
        assertEquals(InvoiceStatus.CANCELLED, invoiceRepository.findById(invoice.getId()).orElseThrow().getStatus());
        assertTrue(paymentRepository.findById(payment.getId()).orElseThrow().isDeleted());
        assertEquals(PaymentStatus.CANCELLED, paymentRepository.findById(payment.getId()).orElseThrow().getStatus());
        assertTrue(receiptRepository.findById(receipt.getId()).orElseThrow().isDeleted());
        assertEquals(ReceiptStatus.CANCELLED, receiptRepository.findById(receipt.getId()).orElseThrow().getStatus());

        // Deposit balance restored to initial 2M (+2M DEPOSIT_IN, -1M DEPOSIT_REFUND)
        assertEquals(0, new BigDecimal("2000000.00").compareTo(depositService.getDepositBalance(customer.getId())));
    }

    @Test
    void testSoftDeleteSphCascadeAllWithSelfContainedExcessAndUsedDepositSucceeds() {
        Customer customer = createTestCustomer("SPH-NETDEP");
        Penawaran sph = createTestSph(customer, "NETDEP", new BigDecimal("70000000.00"), BigDecimal.ONE);
        Invoice inv1 = createTestInvoiceForSph(customer, sph, "NET-1", new BigDecimal("50000000.00"));
        Invoice inv2 = createTestInvoiceForSph(customer, sph, "NET-2", new BigDecimal("20000000.00"));

        // Payment 1: Cash 60M allocated 50M to inv1 -> excess 10M enters customer deposit (balance = 10M)
        PaymentDTO pay1 = createTestPayment(
                customer,
                new BigDecimal("60000000.00"),
                BigDecimal.ZERO,
                inv1,
                new BigDecimal("50000000.00")
        );
        assertEquals(0, new BigDecimal("10000000.00").compareTo(depositService.getDepositBalance(customer.getId())));

        // Payment 2: Cash 10M + Deposit 10M = 20M allocated to inv2 -> consumes the 10M deposit (balance = 0)
        PaymentDTO pay2 = createTestPayment(
                customer,
                new BigDecimal("10000000.00"),
                new BigDecimal("10000000.00"),
                inv2,
                new BigDecimal("20000000.00")
        );
        assertEquals(0, BigDecimal.ZERO.compareTo(depositService.getDepositBalance(customer.getId())));

        // Preview should NOT report a deposit blocker
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeletePenawaran(sph.getId());
        assertTrue(preview.isCanDelete());
        assertEquals(2, preview.getAffectedInvoices().size());
        assertEquals(2, preview.getAffectedPayments().size());
        assertTrue(preview.getBlockers().isEmpty());

        // CASCADE_ALL must succeed via two-phase net deposit reversal (DEPOSIT_IN +10M first, then DEPOSIT_REFUND -10M)
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Batal SPH dengan siklus deposit internal", DeleteCascadeMode.CASCADE_ALL);
        DeleteResultDTO result = transactionDeleteService.softDeletePenawaran(sph.getId(), req, "operator");
        assertEquals(DeleteCascadeMode.CASCADE_ALL, result.getCascadeMode());
        assertEquals(2, result.getCascadedCount().getInvoices());
        assertEquals(2, result.getCascadedCount().getPayments());

        // All entities deleted & net deposit balance remains 0
        assertTrue(penawaranRepository.findById(sph.getId()).orElseThrow().isDeleted());
        assertTrue(invoiceRepository.findById(inv1.getId()).orElseThrow().isDeleted());
        assertTrue(invoiceRepository.findById(inv2.getId()).orElseThrow().isDeleted());
        assertTrue(paymentRepository.findById(pay1.getId()).orElseThrow().isDeleted());
        assertTrue(paymentRepository.findById(pay2.getId()).orElseThrow().isDeleted());
        assertEquals(0, BigDecimal.ZERO.compareTo(depositService.getDepositBalance(customer.getId())));
    }

    @Test
    void testSoftDeleteSphCascadeAllBlockedOnMultiSphConsolidatedInvoice() {
        Customer customer = createTestCustomer("SPH-MULTI");
        Penawaran sphA = createTestSph(customer, "MULTI-A", new BigDecimal("5000000.00"), BigDecimal.ONE);
        Penawaran sphB = createTestSph(customer, "MULTI-B", new BigDecimal("7000000.00"), BigDecimal.ONE);

        // Consolidated invoice referencing both SPH A (header + detail 1) and SPH B (detail 2)
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Invoice consolidated = new Invoice();
        consolidated.setNumber("INV-MULTI-" + uid);
        consolidated.setCustomer(customer);
        consolidated.setSourcePenawaran(sphA);
        consolidated.setDate(LocalDate.now());
        consolidated.setDueDate(LocalDate.now().plusDays(14));
        consolidated.setStatus(InvoiceStatus.ISSUED);
        consolidated.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        consolidated.setTaxPpnType(TaxPpnType.NONE);
        consolidated.setTaxPphType(TaxPphType.NONE);
        consolidated.setCreatedBy("operator");
        consolidated.setUpdatedBy("operator");

        InvoiceDetail detA = new InvoiceDetail("Item dari SPH A", BigDecimal.ONE, "Paket", new BigDecimal("5000000.00"), 1);
        detA.setSourcePenawaran(sphA);
        detA.setSourcePenawaranDetail(sphA.getDetails().get(0));
        consolidated.addDetail(detA);

        InvoiceDetail detB = new InvoiceDetail("Item dari SPH B", BigDecimal.ONE, "Paket", new BigDecimal("7000000.00"), 2);
        detB.setSourcePenawaran(sphB);
        detB.setSourcePenawaranDetail(sphB.getDetails().get(0));
        consolidated.addDetail(detB);

        consolidated = invoiceRepository.save(consolidated);
        createdInvoiceIds.add(consolidated.getId());

        // Preview keeps canDelete=true (DETACH_ONLY allowed) and warns about CASCADE_ALL conflict naming SPH B
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeletePenawaran(sphA.getId());
        assertTrue(preview.isCanDelete());
        assertTrue(preview.isSupportsModeSelection());
        assertEquals(DeleteCascadeMode.DETACH_ONLY, preview.getDefaultMode());
        String sphBNumber = sphB.getNumber();
        assertTrue(preview.getWarnings().stream().anyMatch(w -> w.contains(sphBNumber)));

        // CASCADE_ALL MUST be blocked with 409 CONFLICT naming the external active SPH B and consolidated invoice
        DeleteTransactionRequest cascadeReq = new DeleteTransactionRequest("operator123", "Coba cascade multi-SPH", DeleteCascadeMode.CASCADE_ALL);
        AppException conflictEx = assertThrows(AppException.class, () ->
                transactionDeleteService.softDeletePenawaran(sphA.getId(), cascadeReq, "operator"));
        assertEquals(ErrorCode.CONFLICT, conflictEx.getErrorCode());
        assertTrue(conflictEx.getMessage().contains(sphBNumber));
        assertTrue(conflictEx.getMessage().contains(consolidated.getNumber()));

        // SPH A and consolidated invoice remain untouched after blocked CASCADE_ALL
        assertTrue(penawaranRepository.findByIdAndDeletedAtIsNull(sphA.getId()).isPresent());
        assertTrue(invoiceRepository.findByIdAndDeletedAtIsNull(consolidated.getId()).isPresent());

        // DETACH_ONLY MUST succeed cleanly: unlinks SPH A while keeping consolidated invoice & SPH B intact
        DeleteTransactionRequest detachReq = new DeleteTransactionRequest("operator123", "Lepas tautan SPH A saja", DeleteCascadeMode.DETACH_ONLY);
        DeleteResultDTO detachResult = transactionDeleteService.softDeletePenawaran(sphA.getId(), detachReq, "operator");
        assertEquals(DeleteCascadeMode.DETACH_ONLY, detachResult.getCascadeMode());
        assertEquals(1, detachResult.getDetachedInvoicesCount());
        assertEquals(0, detachResult.getCascadedCount().getInvoices());

        assertTrue(penawaranRepository.findById(sphA.getId()).orElseThrow().isDeleted());
        assertTrue(penawaranRepository.findByIdAndDeletedAtIsNull(sphB.getId()).isPresent());

        Invoice afterConsolidated = invoiceRepository.findByIdAndDeletedAtIsNull(consolidated.getId()).orElseThrow();
        assertNull(afterConsolidated.getSourcePenawaran());
        assertTrue(invoiceRepository.findActiveByAnyPenawaranIdIn(List.of(sphA.getId())).isEmpty());
        // External SPH B reference on detail 2 is preserved!
        List<Invoice> stillLinkedToSphB = invoiceRepository.findActiveByAnyPenawaranIdIn(List.of(sphB.getId()));
        assertEquals(1, stillLinkedToSphB.size());
        assertEquals(consolidated.getId(), stillLinkedToSphB.get(0).getId());
    }

    private Kegiatan createTestKegiatan(Customer customer, String suffix, String description, BigDecimal unitPrice) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Kegiatan kegiatan = new Kegiatan();
        kegiatan.setCustomer(customer);
        kegiatan.setCode("KEG-DEL-" + suffix + "-" + uid);
        kegiatan.setName("Kegiatan Delete Test " + suffix);
        kegiatan.setLocation("Jakarta");
        kegiatan.setDescription(description);
        kegiatan.setStatus(KegiatanStatus.ACTIVE);
        kegiatan.setCreatedBy("operator");
        kegiatan.setUpdatedBy("operator");

        KegiatanItem item = new KegiatanItem();
        item.setDescription("Item Uji " + suffix);
        item.setVolume(BigDecimal.ONE);
        item.setUnit("Paket");
        item.setUnitPrice(unitPrice);
        item.setSubtotal(unitPrice);
        item.setSortOrder(1);
        item.setCreatedBy("operator");
        item.setUpdatedBy("operator");
        kegiatan.addItem(item);
        kegiatan.setTotalAmount(unitPrice);

        Kegiatan saved = kegiatanRepository.save(kegiatan);
        createdKegiatanIds.add(saved.getId());
        return saved;
    }

    @Test
    void testSoftDeleteSphAutoCleansOrphanedAutoCreatedKegiatanAndPreservesManual() {
        Customer customer = createTestCustomer("SPH-KEG-CLEAN");
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String sphNumber = "SPH-AUTO-" + uid;

        // 1. Orphaned auto-created Kegiatan (only referenced by this SPH) -> MUST be soft-deleted
        Kegiatan autoOrphan = createTestKegiatan(
                customer,
                "AUTO-ORPHAN",
                "Didaftarkan otomatis melalui SPH " + sphNumber,
                new BigDecimal("4000000.00")
        );

        // 2. Shared auto-created Kegiatan (also referenced by another active SPH) -> MUST be preserved
        Kegiatan autoShared = createTestKegiatan(
                customer,
                "AUTO-SHARED",
                "Didaftarkan otomatis melalui SPH " + sphNumber,
                new BigDecimal("3000000.00")
        );

        // 3. Manual Kegiatan (description does not start with auto prefix) -> MUST be preserved
        Kegiatan manualKegiatan = createTestKegiatan(
                customer,
                "MANUAL",
                "Kegiatan dibuat manual oleh admin",
                new BigDecimal("5000000.00")
        );

        // Create target SPH referencing all 3 Kegiatan
        Penawaran targetSph = new Penawaran();
        targetSph.setNumber(sphNumber);
        targetSph.setCustomer(customer);
        targetSph.setDate(LocalDate.now());
        targetSph.setStatus(PenawaranStatus.APPROVED);
        targetSph.setCreatedBy("operator");
        targetSph.setUpdatedBy("operator");

        SphKegiatan skOrphan = new SphKegiatan(autoOrphan.getName(), 1);
        skOrphan.setKegiatan(autoOrphan);
        targetSph.addKegiatan(skOrphan);
        skOrphan.addItem(new PenawaranDetail("Item Auto Orphan", BigDecimal.ONE, "Paket", new BigDecimal("4000000.00"), 1));

        SphKegiatan skShared = new SphKegiatan(autoShared.getName(), 2);
        skShared.setKegiatan(autoShared);
        targetSph.addKegiatan(skShared);
        skShared.addItem(new PenawaranDetail("Item Auto Shared", BigDecimal.ONE, "Paket", new BigDecimal("3000000.00"), 2));

        SphKegiatan skManual = new SphKegiatan(manualKegiatan.getName(), 3);
        skManual.setKegiatan(manualKegiatan);
        targetSph.addKegiatan(skManual);
        skManual.addItem(new PenawaranDetail("Item Manual", BigDecimal.ONE, "Paket", new BigDecimal("5000000.00"), 3));

        targetSph = penawaranRepository.save(targetSph);
        createdPenawaranIds.add(targetSph.getId());

        // Create another active SPH that also references autoShared
        Penawaran otherSph = new Penawaran();
        otherSph.setNumber("SPH-OTHER-" + uid);
        otherSph.setCustomer(customer);
        otherSph.setDate(LocalDate.now());
        otherSph.setStatus(PenawaranStatus.APPROVED);
        otherSph.setCreatedBy("operator");
        otherSph.setUpdatedBy("operator");

        SphKegiatan otherSk = new SphKegiatan(autoShared.getName(), 1);
        otherSk.setKegiatan(autoShared);
        otherSph.addKegiatan(otherSk);
        otherSk.addItem(new PenawaranDetail("Item Shared di SPH Lain", BigDecimal.ONE, "Paket", new BigDecimal("3000000.00"), 1));

        otherSph = penawaranRepository.save(otherSph);
        createdPenawaranIds.add(otherSph.getId());

        // Preview must list ONLY autoOrphan in affectedKegiatan
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeletePenawaran(targetSph.getId());
        assertTrue(preview.isCanDelete());
        assertEquals(1, preview.getAffectedKegiatan().size());
        assertEquals(autoOrphan.getId(), preview.getAffectedKegiatan().get(0).getId());
        assertFalse(preview.getWarnings().isEmpty());

        // Execute soft-delete on targetSph
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Batal SPH dan bersihkan kegiatan otomatis", DeleteCascadeMode.CASCADE_ALL);
        DeleteResultDTO result = transactionDeleteService.softDeletePenawaran(targetSph.getId(), req, "operator");
        assertEquals("PENAWARAN", result.getDeletedEntityType());
        assertEquals(1, result.getCascadedCount().getKegiatan());

        // Verify: autoOrphan is soft-deleted & CANCELLED
        Kegiatan afterOrphan = kegiatanRepository.findById(autoOrphan.getId()).orElseThrow();
        assertTrue(afterOrphan.isDeleted());
        assertEquals(KegiatanStatus.CANCELLED, afterOrphan.getStatus());
        assertEquals("operator", afterOrphan.getDeletedBy());
        assertTrue(afterOrphan.getDeleteReason().contains(targetSph.getNumber()));
        assertTrue(kegiatanRepository.findByIdAndDeletedAtIsNull(autoOrphan.getId()).isEmpty());

        // Verify: autoShared and manualKegiatan remain ACTIVE & not deleted
        Kegiatan afterShared = kegiatanRepository.findByIdAndDeletedAtIsNull(autoShared.getId()).orElseThrow();
        assertEquals(KegiatanStatus.ACTIVE, afterShared.getStatus());
        assertFalse(afterShared.isDeleted());

        Kegiatan afterManual = kegiatanRepository.findByIdAndDeletedAtIsNull(manualKegiatan.getId()).orElseThrow();
        assertEquals(KegiatanStatus.ACTIVE, afterManual.getStatus());
        assertFalse(afterManual.isDeleted());
    }

    @Test
    void testSoftDeleteKegiatanDetachOnlyUnlinksSphAndInvoice() {
        Customer customer = createTestCustomer("KEG-DET");
        Kegiatan kegiatan = createTestKegiatan(customer, "DET", "Kegiatan proyek jalan", new BigDecimal("10000000.00"));
        KegiatanItem kegItem = kegiatan.getItems().get(0);

        String uid = UUID.randomUUID().toString().substring(0, 8);
        Penawaran sph = new Penawaran();
        sph.setNumber("SPH-KEG-DET-" + uid);
        sph.setCustomer(customer);
        sph.setDate(LocalDate.now());
        sph.setStatus(PenawaranStatus.APPROVED);
        sph.setCreatedBy("operator");
        sph.setUpdatedBy("operator");

        SphKegiatan sk = new SphKegiatan(kegiatan.getName(), 1);
        sk.setKegiatan(kegiatan);
        sph.addKegiatan(sk);
        PenawaranDetail pDet = new PenawaranDetail("Jasa Pengujian", BigDecimal.ONE, "Paket", new BigDecimal("10000000.00"), 1);
        pDet.setKegiatan(kegiatan);
        pDet.setKegiatanItem(kegItem);
        sk.addItem(pDet);
        sph = penawaranRepository.save(sph);
        createdPenawaranIds.add(sph.getId());

        Invoice invoice = new Invoice();
        invoice.setNumber("INV-KEG-DET-" + uid);
        invoice.setCustomer(customer);
        invoice.setSourcePenawaran(sph);
        invoice.setDate(LocalDate.now());
        invoice.setDueDate(LocalDate.now().plusDays(14));
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        invoice.setTaxPpnType(TaxPpnType.NONE);
        invoice.setTaxPphType(TaxPphType.NONE);
        invoice.setCreatedBy("operator");
        invoice.setUpdatedBy("operator");

        InvoiceDetail invDet = new InvoiceDetail("Tagihan Jasa Pengujian", BigDecimal.ONE, "Paket", new BigDecimal("10000000.00"), 1);
        invDet.setSourcePenawaran(sph);
        invDet.setSourcePenawaranDetail(sph.getKegiatanList().get(0).getItems().get(0));
        invDet.setSphKegiatan(sph.getKegiatanList().get(0));
        invDet.setSourceKegiatan(kegiatan);
        invDet.setSourceKegiatanItem(kegItem);
        invoice.addDetail(invDet);
        invoice = invoiceRepository.save(invoice);
        createdInvoiceIds.add(invoice.getId());

        // Preview delete kegiatan
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteKegiatan(kegiatan.getId());
        assertEquals("KEGIATAN", preview.getEntityType());
        assertEquals(kegiatan.getId(), preview.getEntityId());
        assertTrue(preview.isCanDelete());
        assertTrue(preview.isSupportsModeSelection());
        assertEquals(DeleteCascadeMode.DETACH_ONLY, preview.getDefaultMode());
        assertEquals(1, preview.getAffectedPenawaran().size());
        assertEquals(sph.getId(), preview.getAffectedPenawaran().get(0).getId());
        assertEquals(1, preview.getAffectedInvoices().size());
        assertEquals(invoice.getId(), preview.getAffectedInvoices().get(0).getId());

        // Execute DETACH_ONLY (also tests null -> default DETACH_ONLY)
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Hapus kegiatan saja tanpa hapus SPH/Faktur", null);
        DeleteResultDTO result = transactionDeleteService.softDeleteKegiatan(kegiatan.getId(), req, "operator");
        assertEquals("KEGIATAN", result.getDeletedEntityType());
        assertEquals(kegiatan.getId(), result.getDeletedEntityId());
        assertEquals(DeleteCascadeMode.DETACH_ONLY, result.getCascadeMode());
        assertEquals(1, result.getDetachedInvoicesCount());
        assertEquals(0, result.getCascadedCount().getPenawaran());
        assertEquals(0, result.getCascadedCount().getInvoices());

        // Kegiatan is soft-deleted & CANCELLED
        Kegiatan afterKeg = kegiatanRepository.findById(kegiatan.getId()).orElseThrow();
        assertTrue(afterKeg.isDeleted());
        assertEquals(KegiatanStatus.CANCELLED, afterKeg.getStatus());
        assertEquals("operator", afterKeg.getDeletedBy());
        assertTrue(kegiatanRepository.findByIdAndDeletedAtIsNull(kegiatan.getId()).isEmpty());

        // SPH and Invoice remain ACTIVE, and are unlinked from the deleted Kegiatan
        Penawaran afterSph = penawaranRepository.findByIdAndDeletedAtIsNull(sph.getId()).orElseThrow();
        assertEquals(PenawaranStatus.APPROVED, afterSph.getStatus());
        assertTrue(penawaranRepository.findPenawaranByKegiatanId(kegiatan.getId()).isEmpty());

        Invoice afterInv = invoiceRepository.findByIdAndDeletedAtIsNull(invoice.getId()).orElseThrow();
        assertEquals(InvoiceStatus.ISSUED, afterInv.getStatus());
    }

    @Test
    void testSoftDeleteKegiatanCascadeAllDeletesSphInvoicePaymentAndReceipt() {
        Customer customer = createTestCustomer("KEG-CAS");
        Kegiatan kegiatan = createTestKegiatan(customer, "CAS", "Kegiatan proyek jembatan", new BigDecimal("10000000.00"));
        KegiatanItem kegItem = kegiatan.getItems().get(0);

        String uid = UUID.randomUUID().toString().substring(0, 8);
        Penawaran sph = new Penawaran();
        sph.setNumber("SPH-KEG-CAS-" + uid);
        sph.setCustomer(customer);
        sph.setDate(LocalDate.now());
        sph.setStatus(PenawaranStatus.APPROVED);
        sph.setCreatedBy("operator");
        sph.setUpdatedBy("operator");

        SphKegiatan sk = new SphKegiatan(kegiatan.getName(), 1);
        sk.setKegiatan(kegiatan);
        sph.addKegiatan(sk);
        PenawaranDetail pDet = new PenawaranDetail("Jasa Uji Jembatan", BigDecimal.ONE, "Paket", new BigDecimal("10000000.00"), 1);
        pDet.setKegiatan(kegiatan);
        pDet.setKegiatanItem(kegItem);
        sk.addItem(pDet);
        sph = penawaranRepository.save(sph);
        createdPenawaranIds.add(sph.getId());

        Penawaran addendum = createTestAddendum(sph, "KEG-CAS", new BigDecimal("2000000.00"));

        Invoice invoice = new Invoice();
        invoice.setNumber("INV-KEG-CAS-" + uid);
        invoice.setCustomer(customer);
        invoice.setSourcePenawaran(sph);
        invoice.setDate(LocalDate.now());
        invoice.setDueDate(LocalDate.now().plusDays(14));
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        invoice.setTaxPpnType(TaxPpnType.NONE);
        invoice.setTaxPphType(TaxPphType.NONE);
        invoice.setCreatedBy("operator");
        invoice.setUpdatedBy("operator");

        InvoiceDetail invDet = new InvoiceDetail("Tagihan Uji Jembatan", BigDecimal.ONE, "Paket", new BigDecimal("10000000.00"), 1);
        invDet.setSourcePenawaran(sph);
        invDet.setSourcePenawaranDetail(sph.getKegiatanList().get(0).getItems().get(0));
        invDet.setSphKegiatan(sph.getKegiatanList().get(0));
        invDet.setSourceKegiatan(kegiatan);
        invDet.setSourceKegiatanItem(kegItem);
        invoice.addDetail(invDet);
        invoice = invoiceRepository.save(invoice);
        createdInvoiceIds.add(invoice.getId());

        PaymentDTO payment = createTestPayment(
                customer,
                new BigDecimal("10000000.00"),
                BigDecimal.ZERO,
                invoice,
                new BigDecimal("10000000.00")
        );
        ReceiptDTO receipt = createTestReceipt(payment.getId());

        // Preview must list penawaran, addendum, invoice, payment, receipt
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteKegiatan(kegiatan.getId());
        assertEquals("KEGIATAN", preview.getEntityType());
        assertTrue(preview.isCanDelete());
        assertTrue(preview.isSupportsModeSelection());
        assertEquals(1, preview.getAffectedPenawaran().size());
        assertEquals(1, preview.getAffectedAddendums().size());
        assertEquals(1, preview.getAffectedInvoices().size());
        assertEquals(1, preview.getAffectedPayments().size());
        assertEquals(1, preview.getAffectedReceipts().size());

        // Execute CASCADE_ALL
        DeleteTransactionRequest req = new DeleteTransactionRequest("operator123", "Batal seluruh proyek kegiatan", DeleteCascadeMode.CASCADE_ALL);
        DeleteResultDTO result = transactionDeleteService.softDeleteKegiatan(kegiatan.getId(), req, "operator");
        assertEquals("KEGIATAN", result.getDeletedEntityType());
        assertEquals(kegiatan.getId(), result.getDeletedEntityId());
        assertEquals(DeleteCascadeMode.CASCADE_ALL, result.getCascadeMode());
        assertEquals(1, result.getCascadedCount().getPenawaran());
        assertEquals(1, result.getCascadedCount().getAddendums());
        assertEquals(1, result.getCascadedCount().getInvoices());
        assertEquals(1, result.getCascadedCount().getPayments());
        assertEquals(1, result.getCascadedCount().getReceipts());

        // Entire chain is soft-deleted & CANCELLED
        assertTrue(kegiatanRepository.findById(kegiatan.getId()).orElseThrow().isDeleted());
        assertEquals(KegiatanStatus.CANCELLED, kegiatanRepository.findById(kegiatan.getId()).orElseThrow().getStatus());
        assertTrue(penawaranRepository.findById(sph.getId()).orElseThrow().isDeleted());
        assertTrue(penawaranRepository.findById(addendum.getId()).orElseThrow().isDeleted());
        assertTrue(invoiceRepository.findById(invoice.getId()).orElseThrow().isDeleted());
        assertTrue(paymentRepository.findById(payment.getId()).orElseThrow().isDeleted());
        assertTrue(receiptRepository.findById(receipt.getId()).orElseThrow().isDeleted());
    }

    @Test
    void testSoftDeleteConfirmedPaymentWithWriteOffReversesFullSettledAmount() {
        Customer customer = createTestCustomer("WO-REV");
        Invoice invoice = createTestInvoice(customer, new BigDecimal("7030000.00"), "WO-7030");

        CreatePaymentRequest createReq = new CreatePaymentRequest();
        createReq.setCustomerId(customer.getId());
        createReq.setPaymentDate(LocalDate.now());
        createReq.setCashAmount(new BigDecimal("7000000.00"));
        createReq.setDepositAmount(BigDecimal.ZERO);
        createReq.setAmount(new BigDecimal("7000000.00"));
        createReq.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        AllocationItemRequest alloc = new AllocationItemRequest(
                invoice.getId(),
                new BigDecimal("7000000.00"),
                new BigDecimal("30000.00"),
                "Ikhlaskan sisa Rp 30.000"
        );
        createReq.setAllocations(List.of(alloc));

        PaymentDTO payment = paymentService.createPayment(createReq, "operator");
        createdPaymentIds.add(payment.getId());

        Invoice settled = invoiceRepository.findById(invoice.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.PAID, settled.getPaymentStatus());
        assertEquals(0, new BigDecimal("7030000.00").compareTo(settled.getPaidAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(settled.getOutstanding()));

        DeleteTransactionRequest delReq = new DeleteTransactionRequest(
                "operator123",
                "Salah input pembayaran write-off",
                DeleteCascadeMode.CASCADE_ALL
        );
        transactionDeleteService.softDeletePayment(payment.getId(), delReq, "operator");

        Invoice reverted = invoiceRepository.findById(invoice.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.UNPAID, reverted.getPaymentStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(reverted.getPaidAmount()));
        assertEquals(0, new BigDecimal("7030000.00").compareTo(reverted.getOutstanding()));
    }
}
