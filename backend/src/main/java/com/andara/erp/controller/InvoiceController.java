package com.andara.erp.controller;

import com.andara.erp.common.dto.ApiResponse;
import com.andara.erp.dto.delete.DeleteImpactPreviewDTO;
import com.andara.erp.dto.delete.DeleteResultDTO;
import com.andara.erp.dto.delete.DeleteTransactionRequest;
import com.andara.erp.dto.invoice.*;
import com.andara.erp.entity.InvoicePaymentStatus;
import com.andara.erp.entity.InvoiceStatus;
import com.andara.erp.service.InvoiceService;
import com.andara.erp.service.TransactionDeleteService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/faktur")
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final TransactionDeleteService transactionDeleteService;

    public InvoiceController(InvoiceService invoiceService, TransactionDeleteService transactionDeleteService) {
        this.invoiceService = invoiceService;
        this.transactionDeleteService = transactionDeleteService;
    }

    @GetMapping
    public ApiResponse<Page<InvoiceDTO>> getInvoiceList(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) InvoicePaymentStatus paymentStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir
    ) {
        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<InvoiceDTO> result = invoiceService.getInvoiceList(search, customerId, status, paymentStatus, startDate, endDate, pageable);
        return ApiResponse.success(result);
    }

    @GetMapping("/{id}")
    public ApiResponse<InvoiceDTO> getInvoiceById(@PathVariable Long id) {
        InvoiceDTO dto = invoiceService.getInvoiceById(id);
        return ApiResponse.success(dto);
    }

    @GetMapping("/penawaran/{penawaranId}/billable")
    public ApiResponse<List<PenawaranBillableItemDTO>> getBillableItemsFromPenawaran(@PathVariable Long penawaranId) {
        List<PenawaranBillableItemDTO> items = invoiceService.getBillableItemsFromPenawaran(penawaranId);
        return ApiResponse.success(items);
    }

    @GetMapping("/penawaran/{penawaranId}/termin-summary")
    public ApiResponse<PenawaranTerminSummaryDTO> getTerminSummary(@PathVariable Long penawaranId) {
        PenawaranTerminSummaryDTO summary = invoiceService.getTerminSummary(penawaranId);
        return ApiResponse.success(summary);
    }

    @GetMapping("/retensi")
    public ApiResponse<List<RetentionMonitoringDTO>> getRetentionMonitoring() {
        List<RetentionMonitoringDTO> items = invoiceService.getRetentionMonitoring();
        return ApiResponse.success(items);
    }

    @GetMapping("/multi-sph-billable")
    public ApiResponse<List<PenawaranBillableItemDTO>> getMultiSphBillableItems(@RequestParam List<Long> penawaranIds) {
        List<PenawaranBillableItemDTO> items = invoiceService.getMultiSphBillableItems(penawaranIds);
        return ApiResponse.success(items);
    }
    @PostMapping
    public ResponseEntity<ApiResponse<InvoiceDTO>> createInvoice(
            @Valid @RequestBody CreateInvoiceRequest request
    ) {
        InvoiceDTO created = invoiceService.createInvoice(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Faktur penjualan berhasil dibuat"));
    }

    @PutMapping("/{id}")
    public ApiResponse<InvoiceDTO> updateInvoice(
            @PathVariable Long id,
            @Valid @RequestBody UpdateInvoiceRequest request
    ) {
        InvoiceDTO updated = invoiceService.updateInvoice(id, request);
        return ApiResponse.success(updated, "Faktur penjualan berhasil diperbarui");
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<InvoiceDTO> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateInvoiceStatusRequest request
    ) {
        InvoiceDTO updated = invoiceService.updateStatus(id, request);
        return ApiResponse.success(updated, "Status faktur berhasil diubah menjadi " + updated.getStatus());
    }

    @GetMapping("/{id}/delete-preview")
    @PreAuthorize("hasRole('OPERATOR')")
    public ApiResponse<DeleteImpactPreviewDTO> previewDeleteInvoice(@PathVariable Long id) {
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeleteInvoice(id);
        return ApiResponse.success(preview);
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasRole('OPERATOR')")
    public ApiResponse<DeleteResultDTO> softDeleteInvoice(
            @PathVariable Long id,
            @Valid @RequestBody DeleteTransactionRequest request,
            Authentication authentication
    ) {
        String username = authentication != null ? authentication.getName() : "";
        DeleteResultDTO result = transactionDeleteService.softDeleteInvoice(id, request, username);
        return ApiResponse.success(result, "Faktur penjualan berhasil dihapus");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('OPERATOR')")
    public ApiResponse<Void> deleteInvoice(@PathVariable Long id) {
        invoiceService.deleteInvoice(id);
        return ApiResponse.success(null, "Faktur penjualan berhasil dihapus");
    }
}
