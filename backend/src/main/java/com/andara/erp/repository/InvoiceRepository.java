package com.andara.erp.repository;

import com.andara.erp.entity.Invoice;
import com.andara.erp.entity.InvoicePaymentStatus;
import com.andara.erp.entity.InvoiceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByNumber(String number);

    boolean existsByNumber(String number);

    Optional<Invoice> findByIdAndDeletedAtIsNull(Long id);

    @Query("SELECT inv FROM Invoice inv WHERE inv.customer.id = :customerId AND inv.deletedAt IS NULL ORDER BY inv.date DESC")
    List<Invoice> findByCustomerIdOrderByDateDesc(@Param("customerId") Long customerId);

    @Query("SELECT inv FROM Invoice inv WHERE inv.sourcePenawaran.id = :sourcePenawaranId AND inv.deletedAt IS NULL")
    List<Invoice> findBySourcePenawaranId(@Param("sourcePenawaranId") Long sourcePenawaranId);

    @Query("SELECT inv FROM Invoice inv WHERE inv.parentSettlementInvoice.id = :parentSettlementInvoiceId AND inv.deletedAt IS NULL")
    List<Invoice> findByParentSettlementInvoiceId(@Param("parentSettlementInvoiceId") Long parentSettlementInvoiceId);

    long countByCustomerId(Long customerId);

    long countByCustomerIdAndDeletedAtIsNull(Long customerId);

    @Query("SELECT DISTINCT inv FROM Invoice inv " +
            "WHERE inv.deletedAt IS NULL " +
            "AND (inv.sourcePenawaran.id IN :penawaranIds " +
            "   OR EXISTS (SELECT 1 FROM InvoiceDetail d WHERE d.invoice = inv AND d.sourcePenawaran.id IN :penawaranIds))")
    List<Invoice> findActiveByAnyPenawaranIdIn(@Param("penawaranIds") Collection<Long> penawaranIds);

    @Query("SELECT inv FROM Invoice inv WHERE inv.previousDpInvoice.id = :dpInvoiceId AND inv.deletedAt IS NULL")
    List<Invoice> findActiveByPreviousDpInvoiceId(@Param("dpInvoiceId") Long dpInvoiceId);

    @Query("SELECT inv FROM Invoice inv WHERE inv.parentSettlementInvoice.id = :settlementInvoiceId AND inv.deletedAt IS NULL")
    List<Invoice> findActiveByParentSettlementInvoiceId(@Param("settlementInvoiceId") Long settlementInvoiceId);

    @Query("SELECT COUNT(inv) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.status != 'CANCELLED' AND inv.date BETWEEN :startDate AND :endDate")
    long countActiveByDateRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(inv) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.customer.id = :customerId AND inv.status != 'CANCELLED' AND inv.date BETWEEN :startDate AND :endDate")
    long countActiveByCustomerIdAndDateRange(@Param("customerId") Long customerId, @Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COALESCE(SUM(inv.totalAmount), 0) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.status != 'CANCELLED' AND inv.date BETWEEN :startDate AND :endDate")
    BigDecimal sumTotalAmountActiveByDateRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COALESCE(SUM(inv.totalAmount), 0) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.customer.id = :customerId AND inv.status != 'CANCELLED' AND inv.date BETWEEN :startDate AND :endDate")
    BigDecimal sumTotalAmountActiveByCustomerIdAndDateRange(@Param("customerId") Long customerId, @Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COALESCE(SUM(inv.totalAmount - inv.paidAmount), 0) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.status != 'CANCELLED' AND inv.paymentStatus != 'PAID' AND inv.date BETWEEN :startDate AND :endDate")
    BigDecimal sumOutstandingActiveByDateRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COALESCE(SUM(inv.totalAmount - inv.paidAmount), 0) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.customer.id = :customerId AND inv.status != 'CANCELLED' AND inv.paymentStatus != 'PAID' AND inv.date BETWEEN :startDate AND :endDate")
    BigDecimal sumOutstandingActiveByCustomerIdAndDateRange(@Param("customerId") Long customerId, @Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(inv) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.status != 'CANCELLED' AND inv.paymentStatus != 'PAID' AND inv.date BETWEEN :startDate AND :endDate")
    long countUnpaidActiveByDateRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(inv) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.customer.id = :customerId AND inv.status != 'CANCELLED' AND inv.paymentStatus != 'PAID' AND inv.date BETWEEN :startDate AND :endDate")
    long countUnpaidActiveByCustomerIdAndDateRange(@Param("customerId") Long customerId, @Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT inv FROM Invoice inv JOIN FETCH inv.customer c WHERE inv.deletedAt IS NULL AND inv.status != 'CANCELLED' AND inv.paymentStatus != 'PAID' ORDER BY inv.dueDate ASC NULLS LAST, inv.date DESC")
    List<Invoice> findRecentUnpaidInvoices(Pageable pageable);

    @Query("SELECT inv FROM Invoice inv JOIN FETCH inv.customer c WHERE inv.deletedAt IS NULL AND inv.customer.id = :customerId AND inv.status != 'CANCELLED' AND inv.paymentStatus != 'PAID' ORDER BY inv.dueDate ASC NULLS LAST, inv.date DESC")
    List<Invoice> findRecentUnpaidInvoicesByCustomerId(@Param("customerId") Long customerId, Pageable pageable);

    @Query("SELECT inv FROM Invoice inv " +
            "JOIN inv.customer c " +
            "WHERE inv.deletedAt IS NULL " +
            "AND (:customerId IS NULL OR inv.customer.id = :customerId) " +
            "AND (:status IS NULL OR inv.status = :status) " +
            "AND (:paymentStatus IS NULL OR inv.paymentStatus = :paymentStatus) " +
            "AND (:startDate IS NULL OR inv.date >= :startDate) " +
            "AND (:endDate IS NULL OR inv.date <= :endDate) " +
            "AND (:searchPattern IS NULL OR (" +
            "   LOWER(inv.number) LIKE :searchPattern OR " +
            "   LOWER(c.name) LIKE :searchPattern OR " +
            "   LOWER(c.code) LIKE :searchPattern OR " +
            "   LOWER(inv.notes) LIKE :searchPattern" +
            "))")
    Page<Invoice> findWithFilters(
            @Param("searchPattern") String searchPattern,
            @Param("customerId") Long customerId,
            @Param("status") InvoiceStatus status,
            @Param("paymentStatus") InvoicePaymentStatus paymentStatus,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable
    );

    @Query("SELECT COUNT(inv) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.sourcePenawaran.id = :penawaranId AND inv.status != 'CANCELLED'")
    long countActiveByPenawaranId(@Param("penawaranId") Long penawaranId);

    @Query("SELECT COALESCE(SUM(inv.totalAmount), 0) FROM Invoice inv WHERE inv.deletedAt IS NULL AND inv.sourcePenawaran.id = :penawaranId AND inv.status != 'CANCELLED'")
    BigDecimal sumTotalAmountActiveByPenawaranId(@Param("penawaranId") Long penawaranId);

    @Query("SELECT inv FROM Invoice inv " +
            "JOIN FETCH inv.customer c " +
            "WHERE inv.deletedAt IS NULL " +
            "AND inv.status != 'CANCELLED' " +
            "AND inv.paymentStatus != 'PAID' " +
            "AND (inv.totalAmount - inv.paidAmount) > 0 " +
            "ORDER BY inv.dueDate ASC NULLS LAST, inv.date ASC")
    List<Invoice> findAllOutstanding();

    @Query("SELECT inv FROM Invoice inv " +
            "JOIN FETCH inv.customer c " +
            "WHERE inv.deletedAt IS NULL " +
            "AND inv.status != 'CANCELLED' " +
            "AND inv.paymentStatus != 'PAID' " +
            "AND (inv.totalAmount - inv.paidAmount) > 0 " +
            "AND inv.customer.id = :customerId " +
            "ORDER BY inv.dueDate ASC NULLS LAST, inv.date ASC")
    List<Invoice> findAllOutstandingByCustomerId(@Param("customerId") Long customerId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT inv FROM Invoice inv WHERE inv.id = :id")
    Optional<Invoice> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT COALESCE(SUM(inv.terminPercentage), 0) FROM Invoice inv " +
            "WHERE inv.deletedAt IS NULL " +
            "AND inv.sourcePenawaran.id = :penawaranId " +
            "AND inv.status != 'CANCELLED' " +
            "AND inv.billingMode = com.andara.erp.entity.BillingMode.PERCENTAGE_TERMIN " +
            "AND (:excludeInvoiceId IS NULL OR inv.id != :excludeInvoiceId)")
    BigDecimal sumBilledTerminPercentageBySourcePenawaranId(
            @Param("penawaranId") Long penawaranId,
            @Param("excludeInvoiceId") Long excludeInvoiceId
    );

    @Query("SELECT inv FROM Invoice inv " +
            "WHERE inv.deletedAt IS NULL " +
            "AND inv.sourcePenawaran.id = :penawaranId " +
            "AND inv.status != 'CANCELLED' " +
            "AND inv.billingMode = com.andara.erp.entity.BillingMode.PERCENTAGE_TERMIN " +
            "ORDER BY inv.date ASC, inv.id ASC")
    List<Invoice> findActiveTerminInvoicesByPenawaranId(@Param("penawaranId") Long penawaranId);

    @Query("SELECT inv FROM Invoice inv " +
            "WHERE inv.deletedAt IS NULL " +
            "AND inv.customer.id = :customerId " +
            "AND (:penawaranId IS NULL OR inv.sourcePenawaran.id = :penawaranId) " +
            "AND inv.status != 'CANCELLED' " +
            "AND (:excludeInvoiceId IS NULL OR inv.id != :excludeInvoiceId) " +
            "ORDER BY inv.date DESC, inv.id DESC")
    List<Invoice> findAvailableDpInvoices(
            @Param("customerId") Long customerId,
            @Param("penawaranId") Long penawaranId,
            @Param("excludeInvoiceId") Long excludeInvoiceId
    );

    @Query("SELECT inv FROM Invoice inv " +
            "JOIN FETCH inv.customer c " +
            "LEFT JOIN FETCH inv.sourcePenawaran p " +
            "LEFT JOIN FETCH inv.parentSettlementInvoice psi " +
            "WHERE inv.deletedAt IS NULL " +
            "AND inv.isRetentionInvoice = true " +
            "AND inv.status != 'CANCELLED' " +
            "ORDER BY inv.retentionDueDate ASC NULLS LAST, inv.date ASC")
    List<Invoice> findActiveRetentionInvoices();

    @Query("SELECT inv FROM Invoice inv " +
            "JOIN FETCH inv.customer c " +
            "LEFT JOIN FETCH inv.sourcePenawaran p " +
            "LEFT JOIN FETCH inv.parentSettlementInvoice psi " +
            "WHERE inv.deletedAt IS NULL " +
            "AND (inv.isRetentionInvoice = true OR inv.retentionAmount > 0) " +
            "AND inv.status != 'CANCELLED' " +
            "ORDER BY inv.retentionDueDate ASC NULLS LAST, inv.date DESC")
    List<Invoice> findAllRetentionRelatedInvoices();
}
