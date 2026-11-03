package org.jetbrains.conf.bookify.members;

import jakarta.persistence.EntityManager;
import org.jetbrains.conf.bookify.DbConfiguration;
import org.jetbrains.conf.bookify.books.Book;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(DbConfiguration.class)
@ActiveProfiles("test")
@Transactional
class BorrowingQuerySamplesTest {

    private static final LocalDateTime CUTOFF = LocalDateTime.of(2026, 10, 1, 12, 0);

    @Autowired
    private BorrowingRepository borrowingRepository;

    @Autowired
    private Jpa4BorrowingQueries jpa4Queries;

    @Autowired
    private EntityManager entityManager;

    @Test
    void overdueQueryFiltersStatusCutoffMemberStateAndEmailDomain() {
        Member reader = member("Reader", "reader@SCREENSHOT.invalid", true);
        Member disabled = member("Disabled reader", "disabled@screenshot.invalid", false);
        Member otherDomain = member("Other reader", "reader@outside.invalid", true);
        Book book = book("HQL queries");
        Borrowing oldest = borrowing(reader, book, BorrowingStatus.APPROVED, CUTOFF.minusDays(5), null);
        Borrowing newer = borrowing(reader, book, BorrowingStatus.APPROVED, CUTOFF.minusDays(2), null);
        borrowing(reader, book, BorrowingStatus.APPROVED, CUTOFF, null);
        borrowing(reader, book, BorrowingStatus.APPROVED, CUTOFF.plusDays(1), null);
        borrowing(reader, book, BorrowingStatus.RETURNED, CUTOFF.minusDays(5), CUTOFF.minusDays(1));
        borrowing(reader, book, BorrowingStatus.PENDING, CUTOFF.minusDays(5), null);
        borrowing(reader, book, BorrowingStatus.REJECTED, CUTOFF.minusDays(5), null);
        borrowing(disabled, book, BorrowingStatus.APPROVED, CUTOFF.minusDays(5), null);
        borrowing(otherDomain, book, BorrowingStatus.APPROVED, CUTOFF.minusDays(5), null);
        flushAndClear();

        assertThat(borrowingRepository.findOverdueBorrowings(CUTOFF, "Screenshot.invalid"))
                .extracting(Borrowing::getId)
                .containsExactly(oldest.getId(), newer.getId());
    }

    @Test
    void recordProjectionReturnsOnlyTheRequestedMembersLoans() {
        Member reader = member("Projection reader", "projection@screenshot.invalid", true);
        Member other = member("Other reader", "other@screenshot.invalid", true);
        Book book = book("Record projections");
        Borrowing active = borrowing(reader, book, BorrowingStatus.APPROVED, CUTOFF.minusDays(1), null);
        Borrowing returned = borrowing(reader, book, BorrowingStatus.RETURNED,
                CUTOFF.minusDays(5), CUTOFF.minusDays(3));
        borrowing(reader, book, BorrowingStatus.PENDING, CUTOFF, null);
        borrowing(other, book, BorrowingStatus.APPROVED, CUTOFF, null);
        flushAndClear();

        assertThat(borrowingRepository.findSummariesByMemberId(reader.getId())).containsExactly(
                new BorrowingSummary(active.getId(), "Record projections", "Projection reader",
                        CUTOFF.minusDays(1), BorrowingStatus.APPROVED),
                new BorrowingSummary(returned.getId(), "Record projections", "Projection reader",
                        CUTOFF.minusDays(5), BorrowingStatus.RETURNED));
        assertThat(borrowingRepository.findSummariesByMemberId(UUID.randomUUID())).isEmpty();
    }

    @Test
    void namedEntityGraphLoadsBookRequestedBookAndMemberForDetachedUse() {
        Member reader = member("Graph reader", "graph@screenshot.invalid", true);
        Book book = book("The borrowed edition");
        Book requestedBook = book("The requested edition");
        Borrowing borrowing = new Borrowing(null, book, requestedBook, reader,
                CUTOFF.minusDays(1), null, BorrowingStatus.APPROVED);
        entityManager.persist(borrowing);
        flushAndClear();

        Borrowing loaded = borrowingRepository.findById(borrowing.getId()).orElseThrow();
        entityManager.clear();

        assertThat(loaded.getBook().getName()).isEqualTo("The borrowed edition");
        assertThat(loaded.getRequestedBook().getName()).isEqualTo("The requested edition");
        assertThat(loaded.getMember().getName()).isEqualTo("Graph reader");
    }

    @Test
    void typedGraphQueryFiltersByMemberAndLoadsDetailsForDetachedUse() {
        Member reader = member("JPA 4 reader", "jpa4@screenshot.invalid", true);
        Member other = member("Other JPA 4 reader", "other-jpa4@screenshot.invalid", true);
        Book book = book("JPA 4 borrowed edition");
        Book requestedBook = book("JPA 4 requested edition");
        Borrowing expected = new Borrowing(null, book, requestedBook, reader,
                CUTOFF, null, BorrowingStatus.APPROVED);
        entityManager.persist(expected);
        borrowing(other, book, BorrowingStatus.APPROVED, CUTOFF, null);
        flushAndClear();

        var results = jpa4Queries.findWithDetails(reader.getId());
        entityManager.clear();

        assertThat(results).extracting(Borrowing::getId).containsExactly(expected.getId());
        Borrowing loaded = results.getFirst();
        assertThat(loaded.getBook().getName()).isEqualTo("JPA 4 borrowed edition");
        assertThat(loaded.getRequestedBook().getName()).isEqualTo("JPA 4 requested edition");
        assertThat(loaded.getMember().getName()).isEqualTo("JPA 4 reader");
        assertThat(jpa4Queries.findWithDetails(UUID.randomUUID())).isEmpty();
    }

    private Member member(String name, String email, boolean enabled) {
        Member member = new Member();
        member.setName(name);
        member.setEmail(email);
        member.setPassword("sample-password");
        member.setEnabled(enabled);
        entityManager.persist(member);
        return member;
    }

    private Book book(String name) {
        Book book = new Book();
        book.setName(name);
        book.setIsbn(UUID.randomUUID().toString());
        book.setAvailable(false);
        entityManager.persist(book);
        return book;
    }

    private Borrowing borrowing(Member member, Book book, BorrowingStatus status,
                                LocalDateTime borrowDate, @Nullable LocalDateTime returnDate) {
        Book heldBook = status == BorrowingStatus.PENDING || status == BorrowingStatus.REJECTED ? null : book;
        Borrowing borrowing = new Borrowing(null, heldBook, book, member, borrowDate, returnDate, status);
        entityManager.persist(borrowing);
        return borrowing;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
