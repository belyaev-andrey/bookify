package org.jetbrains.conf.bookify.members;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.UUID;

record BorrowingSummary(
        UUID id,
        String bookName,
        String memberName,
        @Nullable LocalDateTime borrowDate,
        BorrowingStatus status) {
}
