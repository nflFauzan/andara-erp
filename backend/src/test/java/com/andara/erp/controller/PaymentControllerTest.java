package com.andara.erp.controller;

import com.andara.erp.dto.deposit.UseDepositRequest;
import com.andara.erp.dto.payment.AllocationItemRequest;
import com.andara.erp.dto.payment.CreatePaymentRequest;
import com.andara.erp.entity.*;
import com.andara.erp.repository.CustomerRepository;
import com.andara.erp.repository.DepositTransactionRepository;
import com.andara.erp.repository.InvoiceRepository;
import com.andara.erp.repository.PaymentRepository;
import com.andara.erp.repository.PaymentAllocationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/andara_erp",
        "spring.datasource.username=andara_user",
        "spring.datasource.password=andara_dev_password_123"
})
@AutoConfigureMockMvc
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentAllocationRepository paymentAllocationRepository;

    @Autowired
    private DepositTransactionRepository depositTransactionRepository;

    @Autowired
    private com.andara.erp.repository.ReceiptRepository receiptRepository;

    private Customer testCustomer;
    private Invoice testInvoice;
    private final List<Invoice> extraTestInvoices = new ArrayList<>();
    private Set<Long> initialPaymentIds;
    private Set<Long> initialReceiptIds;
    private Set<Long> initialDepositTxIds;
    private BigDecimal initialCustomerDepositBalance;

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        if (testInvoice != null && testInvoice.getId() != null) {
            List<PaymentAllocation> allocs = paymentAllocationRepository.findByInvoiceId(testInvoice.getId());
            paymentAllocationRepository.deleteAll(allocs);
            invoiceRepository.deleteById(testInvoice.getId());
        }
        for (Invoice extra : extraTestInvoices) {
            if (extra != null && extra.getId() != null && invoiceRepository.existsById(extra.getId())) {
                List<PaymentAllocation> allocs = paymentAllocationRepository.findByInvoiceId(extra.getId());
                paymentAllocationRepository.deleteAll(allocs);
                invoiceRepository.deleteById(extra.getId());
            }
        }
        extraTestInvoices.clear();

        // Only delete receipts created during the test run
        if (initialReceiptIds != null) {
            List<com.andara.erp.entity.Receipt> testReceipts = receiptRepository.findAll().stream()
                    .filter(r -> !initialReceiptIds.contains(r.getId()))
                    .toList();
            receiptRepository.deleteAll(testReceipts);
        }

        // Only delete payments created during the test run
        if (initialPaymentIds != null) {
            List<Payment> testPayments = paymentRepository.findAll().stream()
                    .filter(p -> !initialPaymentIds.contains(p.getId()))
                    .toList();
            paymentRepository.deleteAll(testPayments);
        }

        // Only delete deposit transactions created during the test run
        if (initialDepositTxIds != null) {
            List<DepositTransaction> testTxs = depositTransactionRepository.findAll().stream()
                    .filter(d -> !initialDepositTxIds.contains(d.getId()))
                    .toList();
            depositTransactionRepository.deleteAll(testTxs);
        }

        // Restore initial customer deposit balance
        if (testCustomer != null && initialCustomerDepositBalance != null) {
            customerRepository.findById(testCustomer.getId()).ifPresent(c -> {
                c.setDepositBalance(initialCustomerDepositBalance);
                customerRepository.save(c);
            });
        }
    }

    @BeforeEach
    void setUp() {
        // Snapshot existing IDs before running test to ensure pre-existing data is preserved
        initialPaymentIds = paymentRepository.findAll().stream().map(Payment::getId).collect(Collectors.toSet());
        initialReceiptIds = receiptRepository.findAll().stream().map(com.andara.erp.entity.Receipt::getId).collect(Collectors.toSet());
        initialDepositTxIds = depositTransactionRepository.findAll().stream().map(DepositTransaction::getId).collect(Collectors.toSet());

        // Find existing customer or ensure available
        testCustomer = customerRepository.findById(1L).orElseThrow();
        initialCustomerDepositBalance = testCustomer.getDepositBalance();

        // Create a dedicated invoice for tests
        Invoice invoice = new Invoice();
        invoice.setCustomer(testCustomer);
        invoice.setDate(LocalDate.now());
        invoice.setDueDate(LocalDate.now().plusDays(30));
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        invoice.setNumber("INV-TEST-" + System.currentTimeMillis());
        invoice.setNotes("Invoice for payment testing");

        InvoiceDetail detail = new InvoiceDetail();
        detail.setDescription("Pekerjaan Test Pembayaran");
        detail.setQuantity(new BigDecimal("10"));
        detail.setUnit("unit");
        detail.setUnitPrice(new BigDecimal("1000000.00")); // total 10.000.000
        detail.setSortOrder(1);
        invoice.addDetail(detail);

        testInvoice = invoiceRepository.save(invoice);
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void getPaymentList_ShouldReturnPaginatedList() throws Exception {
        mockMvc.perform(get("/api/pembayaran")
                        .param("page", "0")
                        .param("size", "10")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_PartialAllocation_ShouldUpdateInvoiceToPartial() throws Exception {
        CreatePaymentRequest request = new CreatePaymentRequest();
        request.setCustomerId(testCustomer.getId());
        request.setPaymentDate(LocalDate.now());
        request.setAmount(new BigDecimal("4000000.00")); // 4 jt dari 10 jt
        request.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        request.setDestinationAccount("BCA 123456789");
        request.setReference("TRF-PARTIAL-001");
        request.setNotes("Pembayaran termin pertama");

        AllocationItemRequest alloc = new AllocationItemRequest(testInvoice.getId(), new BigDecimal("4000000.00"), "Alokasi termin 1");
        request.setAllocations(List.of(alloc));

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value(4000000.0))
                .andExpect(jsonPath("$.data.allocatedAmount").value(4000000.0))
                .andExpect(jsonPath("$.data.excessAmount").value(0.0))
                .andExpect(jsonPath("$.data.allocations[0].invoicePaidAmount").value(4000000.0))
                .andExpect(jsonPath("$.data.allocations[0].invoiceOutstanding").value(6000000.0));

        // Verify updated invoice state
        Invoice updated = invoiceRepository.findById(testInvoice.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.PARTIAL, updated.getPaymentStatus());
        assertEquals(new BigDecimal("4000000.00"), updated.getPaidAmount());
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_Overpayment_ShouldAutomaticallyCreateCustomerDeposit() throws Exception {
        // Invoice is 10jt. Customer pays 15jt. Excess 5jt should be deposited automatically.
        CreatePaymentRequest request = new CreatePaymentRequest();
        request.setCustomerId(testCustomer.getId());
        request.setPaymentDate(LocalDate.now());
        request.setAmount(new BigDecimal("15000000.00"));
        request.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        request.setReference("TRF-OVER-001");
        request.setNotes("Pembayaran lebih, sisa masuk deposit");

        AllocationItemRequest alloc = new AllocationItemRequest(testInvoice.getId(), new BigDecimal("10000000.00"), "Pelunasan faktur");
        request.setAllocations(List.of(alloc));

        BigDecimal initialDeposit = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        if (initialDeposit == null) initialDeposit = BigDecimal.ZERO;

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value(15000000.0))
                .andExpect(jsonPath("$.data.allocatedAmount").value(10000000.0))
                .andExpect(jsonPath("$.data.excessAmount").value(5000000.0));

        // Verify invoice is PAID
        Invoice updated = invoiceRepository.findById(testInvoice.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.PAID, updated.getPaymentStatus());
        assertEquals(new BigDecimal("10000000.00"), updated.getPaidAmount());

        // Verify customer deposit balance increased by 5.000.000
        BigDecimal newDeposit = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        assertEquals(initialDeposit.add(new BigDecimal("5000000.00")), newDeposit);
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_OverAllocation_ShouldRejectWith409() throws Exception {
        // Payment amount is 5jt, but allocation request is 8jt
        CreatePaymentRequest request = new CreatePaymentRequest();
        request.setCustomerId(testCustomer.getId());
        request.setPaymentDate(LocalDate.now());
        request.setAmount(new BigDecimal("5000000.00"));
        request.setPaymentMethod(PaymentMethod.CASH);

        AllocationItemRequest alloc = new AllocationItemRequest(testInvoice.getId(), new BigDecimal("8000000.00"), "Alokasi berlebih");
        request.setAllocations(List.of(alloc));

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("PAYMENT_OVER_ALLOCATED"));
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void useDeposit_ShouldDeductBalanceAndApplyToInvoice() throws Exception {
        // First seed a deposit for customer by overpaying
        CreatePaymentRequest seedPayment = new CreatePaymentRequest();
        seedPayment.setCustomerId(testCustomer.getId());
        seedPayment.setPaymentDate(LocalDate.now());
        seedPayment.setAmount(new BigDecimal("3000000.00")); // Unallocated 3jt -> becomes deposit
        seedPayment.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        seedPayment.setNotes("Deposit awal untuk tes penggunaan");

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(seedPayment)))
                .andExpect(status().isCreated());

        BigDecimal depositBefore = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        assertTrue(depositBefore.compareTo(new BigDecimal("3000000.00")) >= 0);

        // Now use 2jt deposit to pay testInvoice
        UseDepositRequest useRequest = new UseDepositRequest();
        useRequest.setCustomerId(testCustomer.getId());
        useRequest.setInvoiceId(testInvoice.getId());
        useRequest.setAmount(new BigDecimal("2000000.00"));
        useRequest.setNotes("Pakai deposit 2jt untuk faktur test");

        mockMvc.perform(post("/api/deposits/use")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(useRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.type").value("DEPOSIT_USED"))
                .andExpect(jsonPath("$.data.amount").value(2000000.0));

        // Verify deposit deducted
        BigDecimal depositAfter = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        assertEquals(depositBefore.subtract(new BigDecimal("2000000.00")), depositAfter);

        // Verify invoice paidAmount increased by 2jt
        Invoice updated = invoiceRepository.findById(testInvoice.getId()).orElseThrow();
        assertEquals(new BigDecimal("2000000.00"), updated.getPaidAmount());
        assertEquals(InvoicePaymentStatus.PARTIAL, updated.getPaymentStatus());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adminAccessToPaymentMutation_ShouldReturn403Forbidden() throws Exception {
        // PRD §5.3 & AGENTS.md §11.3: Admin cannot create payment or mutate deposit
        CreatePaymentRequest request = new CreatePaymentRequest();
        request.setCustomerId(testCustomer.getId());
        request.setPaymentDate(LocalDate.now());
        request.setAmount(new BigDecimal("1000000.00"));
        request.setPaymentMethod(PaymentMethod.CASH);

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        UseDepositRequest useDepositRequest = new UseDepositRequest(testCustomer.getId(), testInvoice.getId(), new BigDecimal("500000.00"), "Admin try");
        mockMvc.perform(post("/api/deposits/use")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(useDepositRequest)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_WithDepositMethod_ShouldDeductDepositLedgerAndSettleInvoice() throws Exception {
        // 1. Seed customer deposit with 5.000.000
        CreatePaymentRequest seedPayment = new CreatePaymentRequest();
        seedPayment.setCustomerId(testCustomer.getId());
        seedPayment.setPaymentDate(LocalDate.now());
        seedPayment.setAmount(new BigDecimal("5000000.00"));
        seedPayment.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        seedPayment.setNotes("Seed deposit untuk pembayaran faktur");

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(seedPayment)))
                .andExpect(status().isCreated());

        BigDecimal depositBefore = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        assertTrue(depositBefore.compareTo(new BigDecimal("5000000.00")) >= 0);

        // 2. Pay testInvoice (sisa tagihan 5.000.000) using DEPOSIT source
        CreatePaymentRequest depositPayment = new CreatePaymentRequest();
        depositPayment.setCustomerId(testCustomer.getId());
        depositPayment.setPaymentDate(LocalDate.now());
        depositPayment.setAmount(new BigDecimal("5000000.00"));
        depositPayment.setPaymentMethod(PaymentMethod.DEPOSIT);
        depositPayment.setNotes("Pelunasan Faktur menggunakan Saldo Deposit");

        List<AllocationItemRequest> allocations = new ArrayList<>();
        AllocationItemRequest allocItem = new AllocationItemRequest();
        allocItem.setInvoiceId(testInvoice.getId());
        allocItem.setAmount(new BigDecimal("5000000.00"));
        allocItem.setNotes("Alokasi pelunasan dari deposit");
        allocations.add(allocItem);
        depositPayment.setAllocations(allocations);

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(depositPayment)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentMethod").value("DEPOSIT"))
                .andExpect(jsonPath("$.data.amount").value(5000000.0))
                .andExpect(jsonPath("$.data.allocatedAmount").value(5000000.0));

        // 3. Verify deposit balance is deducted
        BigDecimal depositAfter = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        assertEquals(depositBefore.subtract(new BigDecimal("5000000.00")), depositAfter);

        // 4. Verify Invoice is now PARTIAL (paid 5jt of 10jt)
        Invoice updatedInvoice = invoiceRepository.findById(testInvoice.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.PARTIAL, updatedInvoice.getPaymentStatus());
        assertEquals(new BigDecimal("5000000.00"), updatedInvoice.getPaidAmount());
        assertEquals(new BigDecimal("5000000.00"), updatedInvoice.getOutstanding());
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_WithDepositMethod_InsufficientBalance_ShouldReturnError() throws Exception {
        // Customer balance is 0 or less than payment amount
        CreatePaymentRequest depositPayment = new CreatePaymentRequest();
        depositPayment.setCustomerId(testCustomer.getId());
        depositPayment.setPaymentDate(LocalDate.now());
        depositPayment.setAmount(new BigDecimal("99999999.00")); // Far exceeds deposit
        depositPayment.setPaymentMethod(PaymentMethod.DEPOSIT);

        List<AllocationItemRequest> allocations = new ArrayList<>();
        AllocationItemRequest allocItem = new AllocationItemRequest();
        allocItem.setInvoiceId(testInvoice.getId());
        allocItem.setAmount(new BigDecimal("99999999.00"));
        allocations.add(allocItem);
        depositPayment.setAllocations(allocations);

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(depositPayment)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("DEPOSIT_INSUFFICIENT"));
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_WithSplitFunding_CashAndDeposit_ShouldSettleInvoiceAndDeductDeposit() throws Exception {
        // 1. Seed customer deposit with 4.000.000
        CreatePaymentRequest seedPayment = new CreatePaymentRequest();
        seedPayment.setCustomerId(testCustomer.getId());
        seedPayment.setPaymentDate(LocalDate.now());
        seedPayment.setAmount(new BigDecimal("4000000.00"));
        seedPayment.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        seedPayment.setNotes("Seed deposit untuk pengujian split funding");

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(seedPayment)))
                .andExpect(status().isCreated());

        BigDecimal depositBefore = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        assertTrue(depositBefore.compareTo(new BigDecimal("4000000.00")) >= 0);

        // 2. Pay testInvoice (total 10.000.000) using Split Funding:
        //    cashAmount: 6.000.000
        //    depositAmount: 4.000.000
        //    amount: 10.000.000
        CreatePaymentRequest splitPayment = new CreatePaymentRequest();
        splitPayment.setCustomerId(testCustomer.getId());
        splitPayment.setPaymentDate(LocalDate.now());
        splitPayment.setAmount(new BigDecimal("10000000.00"));
        splitPayment.setCashAmount(new BigDecimal("6000000.00"));
        splitPayment.setDepositAmount(new BigDecimal("4000000.00"));
        splitPayment.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        splitPayment.setDestinationAccount("Bank BCA 12345678");
        splitPayment.setNotes("Pelunasan Faktur kombinasi Kas + Saldo Deposit");

        List<AllocationItemRequest> allocations = new ArrayList<>();
        AllocationItemRequest allocItem = new AllocationItemRequest();
        allocItem.setInvoiceId(testInvoice.getId());
        allocItem.setAmount(new BigDecimal("10000000.00"));
        allocItem.setNotes("Pelunasan penuh split funding");
        allocations.add(allocItem);
        splitPayment.setAllocations(allocations);

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(splitPayment)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value(10000000.0))
                .andExpect(jsonPath("$.data.cashAmount").value(6000000.0))
                .andExpect(jsonPath("$.data.depositAmount").value(4000000.0))
                .andExpect(jsonPath("$.data.allocatedAmount").value(10000000.0));

        // 3. Deposit ledger must be reduced by 4.000.000
        BigDecimal depositAfter = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        assertEquals(depositBefore.subtract(new BigDecimal("4000000.00")), depositAfter);

        // 4. Invoice is now PAID (LUNAS)
        Invoice updatedInvoice = invoiceRepository.findById(testInvoice.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.PAID, updatedInvoice.getPaymentStatus());
        assertEquals(new BigDecimal("10000000.00"), updatedInvoice.getPaidAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), updatedInvoice.getOutstanding());
    }

    private Invoice createExtraInvoice(BigDecimal total) {
        Invoice inv = new Invoice();
        inv.setCustomer(testCustomer);
        inv.setDate(LocalDate.now());
        inv.setDueDate(LocalDate.now().plusDays(30));
        inv.setStatus(InvoiceStatus.ISSUED);
        inv.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        inv.setNumber("INV-WO-" + System.nanoTime());
        inv.setNotes("Invoice test write-off");

        InvoiceDetail d = new InvoiceDetail();
        d.setDescription("Pekerjaan Write-Off");
        d.setQuantity(BigDecimal.ONE);
        d.setUnit("paket");
        d.setUnitPrice(total);
        d.setSortOrder(1);
        inv.addDetail(d);

        Invoice saved = invoiceRepository.save(inv);
        extraTestInvoices.add(saved);
        return saved;
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_WithWriteOff_MarksInvoiceLunasAndKeepsCashAccurate() throws Exception {
        Invoice inv7030 = createExtraInvoice(new BigDecimal("7030000.00"));
        BigDecimal depositBefore = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        if (depositBefore == null) depositBefore = BigDecimal.ZERO;

        CreatePaymentRequest req = new CreatePaymentRequest();
        req.setCustomerId(testCustomer.getId());
        req.setPaymentDate(LocalDate.now());
        req.setAmount(new BigDecimal("7000000.00"));
        req.setCashAmount(new BigDecimal("7000000.00"));
        req.setDepositAmount(BigDecimal.ZERO);
        req.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        req.setReference("TRF-WO-7000");
        req.setNotes("Pelunasan dengan pembulatan Rp 30.000");

        AllocationItemRequest alloc = new AllocationItemRequest(
                inv7030.getId(),
                new BigDecimal("7000000.00"),
                new BigDecimal("30000.00"),
                "Bonus pembulatan Rp 30.000"
        );
        req.setAllocations(List.of(alloc));

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value(7000000.0))
                .andExpect(jsonPath("$.data.allocatedAmount").value(7000000.0))
                .andExpect(jsonPath("$.data.totalDiscountAmount").value(30000.0))
                .andExpect(jsonPath("$.data.excessAmount").value(0.0))
                .andExpect(jsonPath("$.data.allocations[0].allocatedAmount").value(7000000.0))
                .andExpect(jsonPath("$.data.allocations[0].discountAmount").value(30000.0))
                .andExpect(jsonPath("$.data.allocations[0].invoicePaidAmount").value(7030000.0))
                .andExpect(jsonPath("$.data.allocations[0].invoiceOutstanding").value(0.0));

        Invoice reloaded = invoiceRepository.findById(inv7030.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.PAID, reloaded.getPaymentStatus());
        assertEquals(new BigDecimal("7030000.00"), reloaded.getPaidAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), reloaded.getOutstanding());

        BigDecimal depositAfter = depositTransactionRepository.calculateCurrentBalanceByCustomerId(testCustomer.getId());
        if (depositAfter == null) depositAfter = BigDecimal.ZERO;
        assertEquals(0, depositBefore.compareTo(depositAfter));
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_WithWriteOffExceedingOutstanding_ShouldReturn400() throws Exception {
        CreatePaymentRequest req = new CreatePaymentRequest();
        req.setCustomerId(testCustomer.getId());
        req.setPaymentDate(LocalDate.now());
        req.setAmount(new BigDecimal("9500000.00"));
        req.setPaymentMethod(PaymentMethod.BANK_TRANSFER);

        AllocationItemRequest alloc = new AllocationItemRequest(
                testInvoice.getId(),
                new BigDecimal("9500000.00"),
                new BigDecimal("600000.00"), // 9.5jt + 600rb = 10.1jt > 10jt outstanding
                "Potongan melebihi sisa tagihan"
        );
        req.setAllocations(List.of(alloc));

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void createPayment_MultiInvoiceWithPureWriteOffLine_ShouldSucceed() throws Exception {
        Invoice smallRem = createExtraInvoice(new BigDecimal("30000.00"));

        CreatePaymentRequest req = new CreatePaymentRequest();
        req.setCustomerId(testCustomer.getId());
        req.setPaymentDate(LocalDate.now());
        req.setAmount(new BigDecimal("5000000.00"));
        req.setPaymentMethod(PaymentMethod.BANK_TRANSFER);

        AllocationItemRequest allocMain = new AllocationItemRequest(
                testInvoice.getId(),
                new BigDecimal("5000000.00"),
                BigDecimal.ZERO,
                "Bayar sebagian faktur utama"
        );
        AllocationItemRequest allocPureWriteOff = new AllocationItemRequest(
                smallRem.getId(),
                BigDecimal.ZERO,
                new BigDecimal("30000.00"),
                "Ikhlaskan sisa receh faktur lama"
        );
        req.setAllocations(List.of(allocMain, allocPureWriteOff));

        mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(5000000.0))
                .andExpect(jsonPath("$.data.allocatedAmount").value(5000000.0))
                .andExpect(jsonPath("$.data.totalDiscountAmount").value(30000.0));

        Invoice reloadedSmall = invoiceRepository.findById(smallRem.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.PAID, reloadedSmall.getPaymentStatus());
        assertEquals(new BigDecimal("30000.00"), reloadedSmall.getPaidAmount());
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void cancelPayment_WithWriteOff_ShouldReverseFullSettledAmount() throws Exception {
        CreatePaymentRequest req = new CreatePaymentRequest();
        req.setCustomerId(testCustomer.getId());
        req.setPaymentDate(LocalDate.now());
        req.setAmount(new BigDecimal("9950000.00"));
        req.setPaymentMethod(PaymentMethod.BANK_TRANSFER);

        AllocationItemRequest alloc = new AllocationItemRequest(
                testInvoice.getId(),
                new BigDecimal("9950000.00"),
                new BigDecimal("50000.00"),
                "Pembulatan Rp 50.000"
        );
        req.setAllocations(List.of(alloc));

        String createBody = mockMvc.perform(post("/api/pembayaran")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long paymentId = objectMapper.readTree(createBody).path("data").path("id").asLong();

        Invoice afterPay = invoiceRepository.findById(testInvoice.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.PAID, afterPay.getPaymentStatus());
        assertEquals(new BigDecimal("10000000.00"), afterPay.getPaidAmount());

        mockMvc.perform(post("/api/pembayaran/" + paymentId + "/cancel")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        Invoice afterCancel = invoiceRepository.findById(testInvoice.getId()).orElseThrow();
        assertEquals(InvoicePaymentStatus.UNPAID, afterCancel.getPaymentStatus());
        assertEquals(BigDecimal.ZERO.setScale(2), afterCancel.getPaidAmount());
        assertEquals(new BigDecimal("10000000.00"), afterCancel.getOutstanding());
    }
}
