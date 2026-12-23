package com.andara.erp.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "penawaran")
public class Penawaran {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String number;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_penawaran_id")
    private Penawaran parentPenawaran;

    @Column(name = "is_addendum", nullable = false)
    private Boolean isAddendum = false;

    @Column(name = "addendum_number_index")
    private Integer addendumNumberIndex = 0;

    @OneToMany(mappedBy = "parentPenawaran")
    @OrderBy("addendumNumberIndex ASC, id ASC")
    private List<Penawaran> addendums = new ArrayList<>();

    @Column(nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private PenawaranStatus status = PenawaranStatus.DRAFT;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(columnDefinition = "TEXT")
    private String terms;

    @Column(name = "total_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @OneToMany(mappedBy = "penawaran", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC, id ASC")
    private List<PenawaranDetail> details = new ArrayList<>();

    @OneToMany(mappedBy = "penawaran", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC, id ASC")
    private List<SphKegiatan> kegiatanList = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "created_by", length = 50)
    private String createdBy;

    @Column(name = "updated_by", length = 50)
    private String updatedBy;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @Column(name = "deleted_by", length = 50)
    private String deletedBy;

    @Column(name = "delete_reason", columnDefinition = "TEXT")
    private String deleteReason;

    public Penawaran() {
    }

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (date == null) {
            date = LocalDate.now();
        }
        if (status == null) {
            status = PenawaranStatus.DRAFT;
        }
        recalculateTotalAmount();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now();
        recalculateTotalAmount();
    }

    public void recalculateTotalAmount() {
        if (kegiatanList != null && !kegiatanList.isEmpty()) {
            this.totalAmount = kegiatanList.stream()
                    .map(k -> {
                        k.recalculateSubtotal();
                        return k.getSubtotal() != null ? k.getSubtotal() : BigDecimal.ZERO;
                    })
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return;
        }

        if (details == null || details.isEmpty()) {
            this.totalAmount = BigDecimal.ZERO;
            return;
        }
        this.totalAmount = details.stream()
                .map(detail -> {
                    detail.calculateAmount();
                    return detail.getAmount() != null ? detail.getAmount() : BigDecimal.ZERO;
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void addKegiatan(SphKegiatan k) {
        kegiatanList.add(k);
        k.setPenawaran(this);
        recalculateTotalAmount();
    }

    public void removeKegiatan(SphKegiatan k) {
        kegiatanList.remove(k);
        k.setPenawaran(null);
        recalculateTotalAmount();
    }

    public void addDetail(PenawaranDetail detail) {
        details.add(detail);
        detail.setPenawaran(this);
        recalculateTotalAmount();
    }

    public void removeDetail(PenawaranDetail detail) {
        details.remove(detail);
        detail.setPenawaran(null);
        recalculateTotalAmount();
    }

    // Getters and Setters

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

    public Customer getCustomer() {
        return customer;
    }

    public void setCustomer(Customer customer) {
        this.customer = customer;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public PenawaranStatus getStatus() {
        return status;
    }

    public void setStatus(PenawaranStatus status) {
        this.status = status;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getTerms() {
        return terms;
    }

    public void setTerms(String terms) {
        this.terms = terms;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public List<PenawaranDetail> getDetails() {
        return details;
    }

    public void setDetails(List<PenawaranDetail> details) {
        this.details = details;
        if (details != null) {
            for (PenawaranDetail d : details) {
                d.setPenawaran(this);
            }
        }
        recalculateTotalAmount();
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public List<SphKegiatan> getKegiatanList() {
        return kegiatanList;
    }

    public void setKegiatanList(List<SphKegiatan> kegiatanList) {
        this.kegiatanList = kegiatanList;
        if (kegiatanList != null) {
            for (SphKegiatan k : kegiatanList) {
                k.setPenawaran(this);
            }
        }
        recalculateTotalAmount();
    }

    public Penawaran getParentPenawaran() {
        return parentPenawaran;
    }

    public void setParentPenawaran(Penawaran parentPenawaran) {
        this.parentPenawaran = parentPenawaran;
    }

    public Boolean getIsAddendum() {
        return isAddendum != null && isAddendum;
    }

    public void setIsAddendum(Boolean isAddendum) {
        this.isAddendum = isAddendum != null ? isAddendum : false;
    }

    public Integer getAddendumNumberIndex() {
        return addendumNumberIndex != null ? addendumNumberIndex : 0;
    }

    public void setAddendumNumberIndex(Integer addendumNumberIndex) {
        this.addendumNumberIndex = addendumNumberIndex;
    }

    public List<Penawaran> getAddendums() {
        return addendums;
    }

    public void setAddendums(List<Penawaran> addendums) {
        this.addendums = addendums;
    }

    public OffsetDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(OffsetDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }

    public String getDeletedBy() {
        return deletedBy;
    }

    public void setDeletedBy(String deletedBy) {
        this.deletedBy = deletedBy;
    }

    public String getDeleteReason() {
        return deleteReason;
    }

    public void setDeleteReason(String deleteReason) {
        this.deleteReason = deleteReason;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
