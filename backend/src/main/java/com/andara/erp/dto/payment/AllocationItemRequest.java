package com.andara.erp.dto.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public class AllocationItemRequest {

    @NotNull(message = "Invoice wajib dipilih untuk alokasi")
    private Long invoiceId;

    @NotNull(message = "Nominal alokasi wajib diisi")
    @DecimalMin(value = "0.00", message = "Nominal alokasi tidak boleh negatif")
    private BigDecimal amount;

    @DecimalMin(value = "0.00", message = "Nominal potongan pelunasan tidak boleh negatif")
    private BigDecimal discountAmount = BigDecimal.ZERO;

    private String notes;

    public AllocationItemRequest() {
    }

    public AllocationItemRequest(Long invoiceId, BigDecimal amount) {
        this.invoiceId = invoiceId;
        this.amount = amount;
    }

    public AllocationItemRequest(Long invoiceId, BigDecimal amount, String notes) {
        this.invoiceId = invoiceId;
        this.amount = amount;
        this.notes = notes;
    }

    public AllocationItemRequest(Long invoiceId, BigDecimal amount, BigDecimal discountAmount, String notes) {
        this.invoiceId = invoiceId;
        this.amount = amount;
        this.discountAmount = discountAmount != null ? discountAmount : BigDecimal.ZERO;
        this.notes = notes;
    }

    public Long getInvoiceId() {
        return invoiceId;
    }

    public void setInvoiceId(Long invoiceId) {
        this.invoiceId = invoiceId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount != null ? discountAmount : BigDecimal.ZERO;
    }

    public void setDiscountAmount(BigDecimal discountAmount) {
        this.discountAmount = discountAmount != null ? discountAmount : BigDecimal.ZERO;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
