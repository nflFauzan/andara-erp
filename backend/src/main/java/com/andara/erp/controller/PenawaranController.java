package com.andara.erp.controller;

import com.andara.erp.common.dto.ApiResponse;
import com.andara.erp.dto.delete.DeleteImpactPreviewDTO;
import com.andara.erp.dto.delete.DeleteResultDTO;
import com.andara.erp.dto.delete.DeleteTransactionRequest;
import com.andara.erp.dto.penawaran.*;
import com.andara.erp.entity.PenawaranStatus;
import com.andara.erp.service.PenawaranService;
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
@RequestMapping("/api/penawaran")
public class PenawaranController {

    private final PenawaranService penawaranService;
    private final TransactionDeleteService transactionDeleteService;

    public PenawaranController(PenawaranService penawaranService, TransactionDeleteService transactionDeleteService) {
        this.penawaranService = penawaranService;
        this.transactionDeleteService = transactionDeleteService;
    }

    @GetMapping
    public ApiResponse<Page<PenawaranDTO>> getPenawaranList(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) PenawaranStatus status,
            @RequestParam(required = false) Boolean isAddendum,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir
    ) {
        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<PenawaranDTO> result = penawaranService.getPenawaranList(search, customerId, status, isAddendum, startDate, endDate, pageable);
        return ApiResponse.success(result);
    }

    @GetMapping("/{id}")
    public ApiResponse<PenawaranDTO> getPenawaranById(@PathVariable Long id) {
        PenawaranDTO dto = penawaranService.getPenawaranById(id);
        return ApiResponse.success(dto);
    }

    @GetMapping("/customer/{customerId}")
    public ApiResponse<List<PenawaranDTO>> getPenawaranByCustomerId(@PathVariable Long customerId) {
        List<PenawaranDTO> list = penawaranService.getPenawaranByCustomerId(customerId);
        return ApiResponse.success(list);
    }

    @GetMapping("/{parentId}/addendums")
    public ApiResponse<List<PenawaranDTO>> getAddendums(@PathVariable Long parentId) {
        List<PenawaranDTO> list = penawaranService.getAddendumsByParentId(parentId);
        return ApiResponse.success(list);
    }

    @PostMapping
    public ResponseEntity<ApiResponse<PenawaranDTO>> createPenawaran(
            @Valid @RequestBody CreatePenawaranRequest request
    ) {
        PenawaranDTO created = penawaranService.createPenawaran(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Penawaran berhasil dibuat"));
    }

    @PostMapping("/{parentId}/addendum")
    public ResponseEntity<ApiResponse<PenawaranDTO>> createAddendum(
            @PathVariable Long parentId,
            @Valid @RequestBody CreatePenawaranRequest request
    ) {
        request.setParentPenawaranId(parentId);
        request.setIsAddendum(true);
        PenawaranDTO created = penawaranService.createPenawaran(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "SPH Addendum berhasil dibuat"));
    }

    @PutMapping("/{id}")
    public ApiResponse<PenawaranDTO> updatePenawaran(
            @PathVariable Long id,
            @Valid @RequestBody UpdatePenawaranRequest request
    ) {
        PenawaranDTO updated = penawaranService.updatePenawaran(id, request);
        return ApiResponse.success(updated, "Penawaran berhasil diperbarui");
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<PenawaranDTO> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdatePenawaranStatusRequest request
    ) {
        PenawaranDTO updated = penawaranService.updateStatus(id, request);
        return ApiResponse.success(updated, "Status penawaran berhasil diubah menjadi " + updated.getStatus());
    }

    @PostMapping("/{id}/duplicate")
    public ResponseEntity<ApiResponse<PenawaranDTO>> duplicatePenawaran(@PathVariable Long id) {
        PenawaranDTO duplicated = penawaranService.duplicatePenawaran(id);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(duplicated, "Penawaran berhasil diduplikasi sebagai draft baru"));
    }

    @GetMapping("/{id}/delete-preview")
    @PreAuthorize("hasRole('OPERATOR')")
    public ApiResponse<DeleteImpactPreviewDTO> previewDeletePenawaran(@PathVariable Long id) {
        DeleteImpactPreviewDTO preview = transactionDeleteService.previewDeletePenawaran(id);
        return ApiResponse.success(preview);
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasRole('OPERATOR')")
    public ApiResponse<DeleteResultDTO> softDeletePenawaran(
            @PathVariable Long id,
            @Valid @RequestBody DeleteTransactionRequest request,
            Authentication authentication
    ) {
        String username = authentication != null ? authentication.getName() : "";
        DeleteResultDTO result = transactionDeleteService.softDeletePenawaran(id, request, username);
        return ApiResponse.success(result, "Penawaran berhasil dihapus");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('OPERATOR')")
    public ApiResponse<Void> deletePenawaran(@PathVariable Long id) {
        penawaranService.deletePenawaran(id);
        return ApiResponse.success(null, "Penawaran berhasil dihapus");
    }
}
