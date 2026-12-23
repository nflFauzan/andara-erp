package com.andara.erp.dto.delete;

import java.math.BigDecimal;

public class DeleteImpactItemDTO {

    private Long id;
    private String number;
    private String status;
    private String paymentStatus;
    private BigDecimal amount;
    private BigDecimal paidAmount;

    public DeleteImpactItemDTO() {
    }

    public DeleteImpactItemDTO(Long id, String number, String status, String paymentStatus, BigDecimal amount, BigDecimal paidAmount) {
        this.id = id;
        this.number = number;
        this.status = status;
        this.paymentStatus = paymentStatus;
        this.amount = amount;
        this.paidAmount = paidAmount;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNumber() {
        return number;
    }

    public void setNumber(String number) {
        this.number = number;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public BigDecimal getPaidAmount() {
        return paidAmount;
    }

    public void setPaidAmount(BigDecimal paidAmount) {
        this.paidAmount = paidAmount;
    }
}
