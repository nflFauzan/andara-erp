package com.andara.erp.dto.delete;

public class DeleteResultDTO {

    private String deletedEntityType;
    private Long deletedEntityId;
    private String deletedEntityNumber;
    private DeleteCascadeMode cascadeMode;
    private CascadedCountDTO cascadedCount;
    private int detachedInvoicesCount;

    public DeleteResultDTO() {
    }

    public DeleteResultDTO(
            String deletedEntityType,
            Long deletedEntityId,
            String deletedEntityNumber,
            DeleteCascadeMode cascadeMode,
            CascadedCountDTO cascadedCount,
            int detachedInvoicesCount
    ) {
        this.deletedEntityType = deletedEntityType;
        this.deletedEntityId = deletedEntityId;
        this.deletedEntityNumber = deletedEntityNumber;
        this.cascadeMode = cascadeMode;
        this.cascadedCount = cascadedCount;
        this.detachedInvoicesCount = detachedInvoicesCount;
    }

    public String getDeletedEntityType() {
        return deletedEntityType;
    }

    public void setDeletedEntityType(String deletedEntityType) {
        this.deletedEntityType = deletedEntityType;
    }

    public Long getDeletedEntityId() {
        return deletedEntityId;
    }

    public void setDeletedEntityId(Long deletedEntityId) {
        this.deletedEntityId = deletedEntityId;
    }

    public String getDeletedEntityNumber() {
        return deletedEntityNumber;
    }

    public void setDeletedEntityNumber(String deletedEntityNumber) {
        this.deletedEntityNumber = deletedEntityNumber;
    }

    public DeleteCascadeMode getCascadeMode() {
        return cascadeMode;
    }

    public void setCascadeMode(DeleteCascadeMode cascadeMode) {
        this.cascadeMode = cascadeMode;
    }

    public CascadedCountDTO getCascadedCount() {
        return cascadedCount;
    }

    public void setCascadedCount(CascadedCountDTO cascadedCount) {
        this.cascadedCount = cascadedCount;
    }

    public int getDetachedInvoicesCount() {
        return detachedInvoicesCount;
    }

    public void setDetachedInvoicesCount(int detachedInvoicesCount) {
        this.detachedInvoicesCount = detachedInvoicesCount;
    }

    public static class CascadedCountDTO {

        private int addendums;
        private int invoices;
        private int payments;
        private int receipts;

        public CascadedCountDTO() {
        }

        public CascadedCountDTO(int addendums, int invoices, int payments, int receipts) {
            this.addendums = addendums;
            this.invoices = invoices;
            this.payments = payments;
            this.receipts = receipts;
        }

        public int getAddendums() {
            return addendums;
        }

        public void setAddendums(int addendums) {
            this.addendums = addendums;
        }

        public int getInvoices() {
            return invoices;
        }

        public void setInvoices(int invoices) {
            this.invoices = invoices;
        }

        public int getPayments() {
            return payments;
        }

        public void setPayments(int payments) {
            this.payments = payments;
        }

        public int getReceipts() {
            return receipts;
        }

        public void setReceipts(int receipts) {
            this.receipts = receipts;
        }
    }
}
