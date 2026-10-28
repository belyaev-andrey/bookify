package org.jetbrains.conf.bookify.payments;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

record ApplicableFineRate(UUID bookId, BigDecimal pricePerDayOverdue, LocalDate effectiveDate) {
}
