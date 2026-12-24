package com.andara.erp.controller;

import com.andara.erp.dto.delete.DeleteCascadeMode;
import com.andara.erp.dto.delete.DeleteTransactionRequest;
import com.andara.erp.dto.payment.AllocationItemRequest;
import com.andara.erp.dto.payment.CreatePaymentRequest;
import com.andara.erp.dto.payment.PaymentDTO;
import com.andara.erp.dto.receipt.CreateReceiptRequest;
import com.andara.erp.dto.receipt.ReceiptDTO;
import com.andara.erp.entity.*;
import com.andara.erp.repository.*;
import com.andara.erp.service.PaymentService;
import com.andara.erp.service.ReceiptService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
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
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/andara_erp",
        "spring.datasource.username=andara_user",
        "spring.datasource.password=andara_dev_password_123"
})
@AutoConfigureMockMvc
class TransactionDeleteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private ReceiptService receiptService;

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
                "CUST-CTRL-DEL-" + suffix + "-" + uid,
                "Customer Ctrl Delete " + suffix,
                "PT Ctrl Delete " + suffix,
                "Jl. Controller Test No. 1",
                "08123456789",
                "ctrl-del-" + uid + "@test.local",
                "PIC Test",
                "Test customer",
                "operator"
        );
        Customer saved = customerRepository.save(customer);
        createdCustomerIds.add(saved.getId());
        return saved;
    }

    private Penawaran createTestPenawaran(Customer customer, String suffix, BigDecimal unitPrice) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Penawaran sph = new Penawaran();
        sph.setNumber("SPH-CTRL-DEL-" + suffix + "-" + uid);
        sph.setCustomer(customer);
        sph.setDate(LocalDate.now());
        sph.setStatus(PenawaranStatus.APPROVED);
        sph.setCreatedBy("operator");
        sph.setUpdatedBy("operator");
        PenawaranDetail detail = new PenawaranDetail("Jasa Uji Ctrl " + suffix, BigDecimal.ONE, "Paket", unitPrice, 1);
        sph.addDetail(detail);
        Penawaran saved = penawaranRepository.save(sph);
        createdPenawaranIds.add(saved.getId());
        return saved;
    }

    private Invoice createTestInvoice(Customer customer, Penawaran sourceSph, String suffix, BigDecimal totalAmount) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Invoice invoice = new Invoice();
        invoice.setNumber("INV-CTRL-DEL-" + suffix + "-" + uid);
        invoice.setCustomer(customer);
        invoice.setSourcePenawaran(sourceSph);
        invoice.setDate(LocalDate.now());
        invoice.setDueDate(LocalDate.now().plusDays(14));
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setPaymentStatus(InvoicePaymentStatus.UNPAID);
        invoice.setTaxPpnType(TaxPpnType.NONE);
        invoice.setTaxPphType(TaxPphType.NONE);
        invoice.setCreatedBy("operator");
        invoice.setUpdatedBy("operator");
        InvoiceDetail detail = new InvoiceDetail("Jasa Faktur Ctrl " + suffix, BigDecimal.ONE, "Paket", totalAmount, 1);
        if (sourceSph != null) {
            detail.setSourcePenawaran(sourceSph);
            if (!sourceSph.getDetails().isEmpty()) {
                detail.setSourcePenawaranDetail(sourceSph.getDetails().get(0));
            }
        }
        invoice.addDetail(detail);
        Invoice saved = invoiceRepository.save(invoice);
        createdInvoiceIds.add(saved.getId());
        return saved;
    }

    private PaymentDTO createTestPayment(Customer customer, Invoice invoice, BigDecimal amount) {
        CreatePaymentRequest req = new CreatePaymentRequest();
        req.setCustomerId(customer.getId());
        req.setPaymentDate(LocalDate.now());
        req.setCashAmount(amount);
        req.setDepositAmount(BigDecimal.ZERO);
        req.setAmount(amount);
        req.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        AllocationItemRequest alloc = new AllocationItemRequest();
        alloc.setInvoiceId(invoice.getId());
        alloc.setAmount(amount);
        req.setAllocations(List.of(alloc));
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
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void testAdminForbiddenOnAllDeleteEndpoints() throws Exception {
        DeleteTransactionRequest req = new DeleteTransactionRequest("admin123", "Alasan uji akses admin", DeleteCascadeMode.CASCADE_ALL);
        String payload = objectMapper.writeValueAsString(req);

        // Penawaran: GET delete-preview, POST delete, legacy DELETE
        mockMvc.perform(get("/api/penawaran/1/delete-preview"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/penawaran/1/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/penawaran/1")
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Invoice (/api/faktur): GET delete-preview, POST delete, legacy DELETE
        mockMvc.perform(get("/api/faktur/1/delete-preview"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/faktur/1/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/faktur/1")
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Payment (/api/pembayaran): GET delete-preview, POST delete
        mockMvc.perform(get("/api/pembayaran/1/delete-preview"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/pembayaran/1/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        // Receipt (/api/kwitansi): GET delete-preview, POST delete
        mockMvc.perform(get("/api/kwitansi/1/delete-preview"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/kwitansi/1/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        // Kegiatan (/api/kegiatan): GET delete-preview, POST delete, legacy DELETE
        mockMvc.perform(get("/api/kegiatan/1/delete-preview"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/kegiatan/1/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/kegiatan/1")
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void testOperatorWrongPasswordReturns400Not401() throws Exception {
        Customer customer = createTestCustomer("PWD");
        Penawaran sph = createTestPenawaran(customer, "PWD", new BigDecimal("5000000.00"));
        Invoice invoice = createTestInvoice(customer, sph, "PWD", new BigDecimal("5000000.00"));

        DeleteTransactionRequest wrongPwdReq = new DeleteTransactionRequest("wrong-password-123", "Alasan hapus uji password salah", DeleteCascadeMode.DETACH_ONLY);
        String payload = objectMapper.writeValueAsString(wrongPwdReq);

        mockMvc.perform(post("/api/penawaran/" + sph.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_CONFIRMATION_PASSWORD"));

        mockMvc.perform(post("/api/faktur/" + invoice.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_CONFIRMATION_PASSWORD"));
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void testOperatorBlankReasonReturns400ValidationError() throws Exception {
        Customer customer = createTestCustomer("RSN");
        Penawaran sph = createTestPenawaran(customer, "RSN", new BigDecimal("5000000.00"));

        DeleteTransactionRequest blankReasonReq = new DeleteTransactionRequest("operator123", "   ", DeleteCascadeMode.DETACH_ONLY);
        mockMvc.perform(post("/api/penawaran/" + sph.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankReasonReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        DeleteTransactionRequest shortReasonReq = new DeleteTransactionRequest("operator123", "ab", DeleteCascadeMode.DETACH_ONLY);
        mockMvc.perform(post("/api/penawaran/" + sph.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shortReasonReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @WithMockUser(username = "operator", roles = {"OPERATOR"})
    void testOperatorPreviewAndSoftDeleteAllFourResources() throws Exception {
        Customer customer = createTestCustomer("E2E");
        Penawaran sph = createTestPenawaran(customer, "E2E", new BigDecimal("10000000.00"));
        Invoice invoice = createTestInvoice(customer, sph, "E2E", new BigDecimal("10000000.00"));
        PaymentDTO payment = createTestPayment(customer, invoice, new BigDecimal("10000000.00"));
        ReceiptDTO receipt = createTestReceipt(payment.getId());

        DeleteTransactionRequest validReq = new DeleteTransactionRequest("operator123", "Penghapusan end-to-end uji controller", DeleteCascadeMode.CASCADE_ALL);
        String payload = objectMapper.writeValueAsString(validReq);

        // 1. Receipt: preview -> 200, delete -> 200, get -> 404
        mockMvc.perform(get("/api/kwitansi/" + receipt.getId() + "/delete-preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.entityType").value("RECEIPT"))
                .andExpect(jsonPath("$.data.entityId").value(receipt.getId()))
                .andExpect(jsonPath("$.data.canDelete").value(true));

        mockMvc.perform(post("/api/kwitansi/" + receipt.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deletedEntityType").value("RECEIPT"))
                .andExpect(jsonPath("$.data.deletedEntityId").value(receipt.getId()))
                .andExpect(jsonPath("$.data.deletedEntityNumber").value(receipt.getNumber()));

        mockMvc.perform(get("/api/kwitansi/" + receipt.getId()))
                .andExpect(status().isNotFound());

        // 2. Payment: preview -> 200, delete -> 200, get -> 404
        mockMvc.perform(get("/api/pembayaran/" + payment.getId() + "/delete-preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.entityType").value("PAYMENT"))
                .andExpect(jsonPath("$.data.entityId").value(payment.getId()))
                .andExpect(jsonPath("$.data.canDelete").value(true));

        mockMvc.perform(post("/api/pembayaran/" + payment.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deletedEntityType").value("PAYMENT"))
                .andExpect(jsonPath("$.data.deletedEntityId").value(payment.getId()))
                .andExpect(jsonPath("$.data.deletedEntityNumber").value(payment.getNumber()));

        mockMvc.perform(get("/api/pembayaran/" + payment.getId()))
                .andExpect(status().isNotFound());

        // 3. Invoice: preview -> 200, delete -> 200, get -> 404
        mockMvc.perform(get("/api/faktur/" + invoice.getId() + "/delete-preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.entityType").value("INVOICE"))
                .andExpect(jsonPath("$.data.entityId").value(invoice.getId()))
                .andExpect(jsonPath("$.data.canDelete").value(true));

        mockMvc.perform(post("/api/faktur/" + invoice.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deletedEntityType").value("INVOICE"))
                .andExpect(jsonPath("$.data.deletedEntityId").value(invoice.getId()))
                .andExpect(jsonPath("$.data.deletedEntityNumber").value(invoice.getNumber()));

        mockMvc.perform(get("/api/faktur/" + invoice.getId()))
                .andExpect(status().isNotFound());

        // 4. Penawaran: preview -> 200, delete -> 200, get -> 404
        mockMvc.perform(get("/api/penawaran/" + sph.getId() + "/delete-preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.entityType").value("PENAWARAN"))
                .andExpect(jsonPath("$.data.entityId").value(sph.getId()))
                .andExpect(jsonPath("$.data.canDelete").value(true));

        mockMvc.perform(post("/api/penawaran/" + sph.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deletedEntityType").value("PENAWARAN"))
                .andExpect(jsonPath("$.data.deletedEntityId").value(sph.getId()))
                .andExpect(jsonPath("$.data.deletedEntityNumber").value(sph.getNumber()));

        mockMvc.perform(get("/api/penawaran/" + sph.getId()))
                .andExpect(status().isNotFound());

        // 5. Kegiatan: preview -> 200, delete -> 200, get -> 404
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Kegiatan kegiatan = new Kegiatan();
        kegiatan.setCustomer(customer);
        kegiatan.setCode("KEG-CTRL-DEL-" + uid);
        kegiatan.setName("Kegiatan Uji Controller");
        kegiatan.setStatus(KegiatanStatus.ACTIVE);
        kegiatan.setTotalAmount(new BigDecimal("5000000.00"));
        kegiatan.setCreatedBy("operator");
        kegiatan.setUpdatedBy("operator");
        kegiatan = kegiatanRepository.save(kegiatan);
        createdKegiatanIds.add(kegiatan.getId());

        mockMvc.perform(get("/api/kegiatan/" + kegiatan.getId() + "/delete-preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.entityType").value("KEGIATAN"))
                .andExpect(jsonPath("$.data.entityId").value(kegiatan.getId()))
                .andExpect(jsonPath("$.data.canDelete").value(true));

        mockMvc.perform(post("/api/kegiatan/" + kegiatan.getId() + "/delete")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deletedEntityType").value("KEGIATAN"))
                .andExpect(jsonPath("$.data.deletedEntityId").value(kegiatan.getId()))
                .andExpect(jsonPath("$.data.deletedEntityNumber").value(kegiatan.getCode()));

        mockMvc.perform(get("/api/kegiatan/" + kegiatan.getId()))
                .andExpect(status().isNotFound());
    }
}
