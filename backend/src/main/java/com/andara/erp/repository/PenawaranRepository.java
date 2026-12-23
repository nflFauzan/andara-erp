package com.andara.erp.repository;

import com.andara.erp.entity.Penawaran;
import com.andara.erp.entity.PenawaranStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PenawaranRepository extends JpaRepository<Penawaran, Long> {

    Optional<Penawaran> findByNumber(String number);

    Optional<Penawaran> findByIdAndDeletedAtIsNull(Long id);

    // Safe JOIN FETCH: only fetch penawaran.details in one query.
    // sphKegiatan on each detail is lazy-loaded within the same @Transactional context.
    // Avoids MultipleBagFetchException from fetching kegiatanList + details simultaneously.
    @Query("SELECT p FROM Penawaran p " +
            "LEFT JOIN FETCH p.details d " +
            "WHERE p.id = :id AND p.deletedAt IS NULL")
    Optional<Penawaran> findByIdWithAllDetails(@Param("id") Long id);

    boolean existsByNumber(String number);

    @Query("SELECT DISTINCT p FROM Penawaran p " +
            "WHERE p.deletedAt IS NULL " +
            "AND (EXISTS (SELECT 1 FROM SphKegiatan sk WHERE sk.penawaran = p AND sk.kegiatan.id = :kegiatanId) " +
            "   OR EXISTS (SELECT 1 FROM PenawaranDetail d WHERE d.penawaran = p AND (d.kegiatan.id = :kegiatanId OR (d.sphKegiatan IS NOT NULL AND d.sphKegiatan.kegiatan.id = :kegiatanId)))) " +
            "ORDER BY p.date DESC")
    List<Penawaran> findPenawaranByKegiatanId(@Param("kegiatanId") Long kegiatanId);

    @Query("SELECT p FROM Penawaran p WHERE p.customer.id = :customerId AND p.deletedAt IS NULL ORDER BY p.date DESC")
    List<Penawaran> findByCustomerIdOrderByDateDesc(@Param("customerId") Long customerId);

    @Query("SELECT p FROM Penawaran p WHERE p.parentPenawaran.id = :parentPenawaranId AND p.deletedAt IS NULL ORDER BY p.addendumNumberIndex ASC")
    List<Penawaran> findByParentPenawaranIdOrderByAddendumNumberIndexAsc(@Param("parentPenawaranId") Long parentPenawaranId);

    List<Penawaran> findByParentPenawaranIdAndDeletedAtIsNullOrderByAddendumNumberIndexAsc(Long parentPenawaranId);

    @Query("SELECT p FROM Penawaran p WHERE p.parentPenawaran.id = :parentPenawaranId AND p.status = :status AND p.deletedAt IS NULL ORDER BY p.addendumNumberIndex ASC")
    List<Penawaran> findByParentPenawaranIdAndStatusOrderByAddendumNumberIndexAsc(@Param("parentPenawaranId") Long parentPenawaranId, @Param("status") PenawaranStatus status);

    @Query("SELECT COUNT(p) FROM Penawaran p WHERE p.parentPenawaran.id = :parentPenawaranId AND p.deletedAt IS NULL")
    long countByParentPenawaranId(@Param("parentPenawaranId") Long parentPenawaranId);

    long countByParentPenawaranIdAndDeletedAtIsNull(Long parentPenawaranId);

    long countByCustomerId(Long customerId);

    long countByCustomerIdAndDeletedAtIsNull(Long customerId);

    @Query("SELECT COUNT(p) FROM Penawaran p WHERE p.deletedAt IS NULL AND p.status != 'CANCELLED' AND p.date BETWEEN :startDate AND :endDate")
    long countActiveByDateRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(p) FROM Penawaran p WHERE p.deletedAt IS NULL AND p.customer.id = :customerId AND p.status != 'CANCELLED' AND p.date BETWEEN :startDate AND :endDate")
    long countActiveByCustomerIdAndDateRange(@Param("customerId") Long customerId, @Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COALESCE(SUM(p.totalAmount), 0) FROM Penawaran p WHERE p.deletedAt IS NULL AND p.status != 'CANCELLED' AND p.date BETWEEN :startDate AND :endDate")
    BigDecimal sumTotalAmountActiveByDateRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COALESCE(SUM(p.totalAmount), 0) FROM Penawaran p WHERE p.deletedAt IS NULL AND p.customer.id = :customerId AND p.status != 'CANCELLED' AND p.date BETWEEN :startDate AND :endDate")
    BigDecimal sumTotalAmountActiveByCustomerIdAndDateRange(@Param("customerId") Long customerId, @Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(p) FROM Penawaran p " +
            "WHERE p.deletedAt IS NULL " +
            "AND p.status = :status " +
            "AND p.date BETWEEN :startDate AND :endDate")
    long countByStatusAndDateRange(
            @Param("status") PenawaranStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("SELECT COUNT(p) FROM Penawaran p " +
            "WHERE p.deletedAt IS NULL " +
            "AND p.status = :status " +
            "AND p.customer.id = :customerId " +
            "AND p.date BETWEEN :startDate AND :endDate")
    long countByStatusAndCustomerIdAndDateRange(
            @Param("status") PenawaranStatus status,
            @Param("customerId") Long customerId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("SELECT COALESCE(SUM(p.totalAmount), 0) FROM Penawaran p " +
            "WHERE p.deletedAt IS NULL " +
            "AND p.status = :status " +
            "AND p.date BETWEEN :startDate AND :endDate")
    BigDecimal sumTotalAmountByStatusAndDateRange(
            @Param("status") PenawaranStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("SELECT COALESCE(SUM(p.totalAmount), 0) FROM Penawaran p " +
            "WHERE p.deletedAt IS NULL " +
            "AND p.status = :status " +
            "AND p.customer.id = :customerId " +
            "AND p.date BETWEEN :startDate AND :endDate")
    BigDecimal sumTotalAmountByStatusAndCustomerIdAndDateRange(
            @Param("status") PenawaranStatus status,
            @Param("customerId") Long customerId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("SELECT p FROM Penawaran p " +
            "JOIN p.customer c " +
            "WHERE p.deletedAt IS NULL " +
            "AND (:customerId IS NULL OR p.customer.id = :customerId) " +
            "AND (:status IS NULL OR p.status = :status) " +
            "AND (:isAddendum IS NULL OR p.isAddendum = :isAddendum) " +
            "AND p.date BETWEEN :startDate AND :endDate " +
            "AND (:searchPattern IS NULL OR (" +
            "   LOWER(p.number) LIKE :searchPattern OR " +
            "   LOWER(c.name) LIKE :searchPattern OR " +
            "   LOWER(c.code) LIKE :searchPattern OR " +
            "   LOWER(p.notes) LIKE :searchPattern" +
            "))")
    Page<Penawaran> findWithFilters(
            @Param("searchPattern") String searchPattern,
            @Param("customerId") Long customerId,
            @Param("status") PenawaranStatus status,
            @Param("isAddendum") Boolean isAddendum,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable
    );

    default Page<Penawaran> findWithFilters(
            String searchPattern,
            Long customerId,
            PenawaranStatus status,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        return findWithFilters(searchPattern, customerId, status, null, startDate, endDate, pageable);
    }
}
