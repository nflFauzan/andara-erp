package com.andara.erp.dto.delete;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class DeleteImpactPreviewDTO {

    private String entityType;
    private Long entityId;
    private String entityNumber;
    private String entityStatus;
    private BigDecimal entityAmount;
    private boolean canDelete;
    private List<String> blockers = new ArrayList<>();
    private List<String> warnings = new ArrayList<>();
    private boolean supportsModeSelection;
    private DeleteCascadeMode defaultMode;
    private List<DeleteImpactItemDTO> affectedKegiatan = new ArrayList<>();
    private List<DeleteImpactItemDTO> affectedPenawaran = new ArrayList<>();
    private List<DeleteImpactItemDTO> affectedAddendums = new ArrayList<>();
    private List<DeleteImpactItemDTO> affectedInvoices = new ArrayList<>();
    private List<DeleteImpactItemDTO> affectedPayments = new ArrayList<>();
    private List<DeleteImpactItemDTO> affectedReceipts = new ArrayList<>();
    private List<DeleteImpactItemDTO> sharedPaymentExternalInvoices = new ArrayList<>();
    private BigDecimal directDepositRefundAmount = BigDecimal.ZERO;

    public DeleteImpactPreviewDTO() {
    }

    public String getEntityType() {
        return entityType;
    }

    public void setEntityType(String entityType) {
        this.entityType = entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public void setEntityId(Long entityId) {
        this.entityId = entityId;
    }

    public String getEntityNumber() {
        return entityNumber;
    }

    public void setEntityNumber(String entityNumber) {
        this.entityNumber = entityNumber;
    }

    public String getEntityStatus() {
        return entityStatus;
    }

    public void setEntityStatus(String entityStatus) {
        this.entityStatus = entityStatus;
    }

    public BigDecimal getEntityAmount() {
        return entityAmount;
    }

    public void setEntityAmount(BigDecimal entityAmount) {
        this.entityAmount = entityAmount;
    }

    public boolean isCanDelete() {
        return canDelete;
    }

    public void setCanDelete(boolean canDelete) {
        this.canDelete = canDelete;
    }

    public List<String> getBlockers() {
        return blockers;
    }

    public void setBlockers(List<String> blockers) {
        this.blockers = blockers != null ? blockers : new ArrayList<>();
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public void setWarnings(List<String> warnings) {
        this.warnings = warnings != null ? warnings : new ArrayList<>();
    }

    public boolean isSupportsModeSelection() {
        return supportsModeSelection;
    }

    public void setSupportsModeSelection(boolean supportsModeSelection) {
        this.supportsModeSelection = supportsModeSelection;
    }

    public DeleteCascadeMode getDefaultMode() {
        return defaultMode;
    }

    public void setDefaultMode(DeleteCascadeMode defaultMode) {
        this.defaultMode = defaultMode;
    }

    public List<DeleteImpactItemDTO> getAffectedKegiatan() {
        return affectedKegiatan;
    }

    public void setAffectedKegiatan(List<DeleteImpactItemDTO> affectedKegiatan) {
        this.affectedKegiatan = affectedKegiatan != null ? affectedKegiatan : new ArrayList<>();
    }

    public List<DeleteImpactItemDTO> getAffectedPenawaran() {
        return affectedPenawaran;
    }

    public void setAffectedPenawaran(List<DeleteImpactItemDTO> affectedPenawaran) {
        this.affectedPenawaran = affectedPenawaran != null ? affectedPenawaran : new ArrayList<>();
    }

    public List<DeleteImpactItemDTO> getAffectedAddendums() {
        return affectedAddendums;
    }

    public void setAffectedAddendums(List<DeleteImpactItemDTO> affectedAddendums) {
        this.affectedAddendums = affectedAddendums != null ? affectedAddendums : new ArrayList<>();
    }

    public List<DeleteImpactItemDTO> getAffectedInvoices() {
        return affectedInvoices;
    }

    public void setAffectedInvoices(List<DeleteImpactItemDTO> affectedInvoices) {
        this.affectedInvoices = affectedInvoices != null ? affectedInvoices : new ArrayList<>();
    }

    public List<DeleteImpactItemDTO> getAffectedPayments() {
        return affectedPayments;
    }

    public void setAffectedPayments(List<DeleteImpactItemDTO> affectedPayments) {
        this.affectedPayments = affectedPayments != null ? affectedPayments : new ArrayList<>();
    }

    public List<DeleteImpactItemDTO> getAffectedReceipts() {
        return affectedReceipts;
    }

    public void setAffectedReceipts(List<DeleteImpactItemDTO> affectedReceipts) {
        this.affectedReceipts = affectedReceipts != null ? affectedReceipts : new ArrayList<>();
    }

    public List<DeleteImpactItemDTO> getSharedPaymentExternalInvoices() {
        return sharedPaymentExternalInvoices;
    }

    public void setSharedPaymentExternalInvoices(List<DeleteImpactItemDTO> sharedPaymentExternalInvoices) {
        this.sharedPaymentExternalInvoices = sharedPaymentExternalInvoices != null ? sharedPaymentExternalInvoices : new ArrayList<>();
    }

    public BigDecimal getDirectDepositRefundAmount() {
        return directDepositRefundAmount;
    }

    public void setDirectDepositRefundAmount(BigDecimal directDepositRefundAmount) {
        this.directDepositRefundAmount = directDepositRefundAmount != null ? directDepositRefundAmount : BigDecimal.ZERO;
    }
}
