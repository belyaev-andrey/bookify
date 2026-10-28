package org.jetbrains.conf.bookify.payments;

import org.jetbrains.conf.bookify.DbConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(DbConfiguration.class)
@ActiveProfiles("test")
@Transactional
class BookFineRateQuerySamplesTest {

    @Autowired
    private BookFineRateRepository fineRateRepository;

    @Test
    void rankedQuerySelectsOneApplicableRatePerBookAndIgnoresFutureRates() {
        UUID firstBook = UUID.randomUUID();
        UUID secondBook = UUID.randomUUID();
        UUID futureOnlyBook = UUID.randomUUID();
        UUID bookWithoutRate = UUID.randomUUID();
        LocalDate asOf = LocalDate.of(2026, 10, 1);
        rate(firstBook, "0.50", asOf.minusMonths(2));
        rate(firstBook, "0.75", asOf);
        rate(firstBook, "1.00", asOf.plusMonths(1));
        rate(secondBook, "2.00", asOf.minusDays(1));
        rate(futureOnlyBook, "3.00", asOf.plusDays(1));
        Set<UUID> sampleBooks = Set.of(firstBook, secondBook, futureOnlyBook, bookWithoutRate);

        assertThat(fineRateRepository.findLatestRatesAsOf(asOf))
                .filteredOn(rate -> sampleBooks.contains(rate.bookId()))
                .containsExactlyInAnyOrder(
                        new ApplicableFineRate(firstBook, new BigDecimal("0.75"), asOf),
                        new ApplicableFineRate(secondBook, new BigDecimal("2.00"), asOf.minusDays(1)));
    }

    @Test
    void rankedQueryBreaksTiesOnEffectiveDateConsistently() {
        UUID bookId = UUID.randomUUID();
        LocalDate asOf = LocalDate.of(2026, 10, 1);
        BookFineRateEntity first = rate(bookId, "0.50", asOf);
        BookFineRateEntity second = rate(bookId, "0.75", asOf);
        // PostgreSQL orders UUIDs by unsigned bytes, matching their canonical string ordering.
        BookFineRateEntity expected = first.getId().toString().compareTo(second.getId().toString()) > 0
                ? first : second;

        assertThat(fineRateRepository.findLatestRatesAsOf(asOf))
                .filteredOn(rate -> rate.bookId().equals(bookId))
                .containsExactly(new ApplicableFineRate(bookId, expected.getPricePerDayOverdue(), asOf));
    }

    private BookFineRateEntity rate(UUID bookId, String amount, LocalDate effectiveDate) {
        return fineRateRepository.save(BookFineRateEntity.create(bookId, new BigDecimal(amount), effectiveDate));
    }
}
