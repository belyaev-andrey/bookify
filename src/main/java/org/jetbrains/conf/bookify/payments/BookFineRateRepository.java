package org.jetbrains.conf.bookify.payments;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BookFineRateRepository extends ListCrudRepository<BookFineRateEntity, UUID> {

    @Query("""
            SELECT r FROM BookFineRateEntity r
            WHERE r.bookId = :bookId AND r.effectiveDate <= :date
            ORDER BY r.effectiveDate DESC
            LIMIT 1
            """)
    Optional<BookFineRateEntity> findApplicableRate(@Param("bookId") UUID bookId, @Param("date") LocalDate date);

    @Query("""
            WITH rankedRates AS (
                SELECT r.bookId AS bookId,
                       r.pricePerDayOverdue AS pricePerDayOverdue,
                       r.effectiveDate AS effectiveDate,
                       row_number() OVER (
                           PARTITION BY r.bookId
                           ORDER BY r.effectiveDate DESC, r.id DESC
                       ) AS rateRank
                FROM BookFineRateEntity r
                WHERE r.effectiveDate <= :date
            )
            SELECT new org.jetbrains.conf.bookify.payments.ApplicableFineRate(
                r.bookId, r.pricePerDayOverdue, r.effectiveDate
            )
            FROM rankedRates r
            WHERE r.rateRank = 1
            ORDER BY r.bookId
            """)
    List<ApplicableFineRate> findLatestRatesAsOf(@Param("date") LocalDate date);
}
