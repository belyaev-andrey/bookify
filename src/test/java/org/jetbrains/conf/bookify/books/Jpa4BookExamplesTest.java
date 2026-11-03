package org.jetbrains.conf.bookify.books;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.jetbrains.conf.bookify.DbConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.orm.jpa.JpaObjectRetrievalFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(DbConfiguration.class)
@ActiveProfiles("test")
@Transactional
class Jpa4BookExamplesTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Jpa4BookQueries queries;

    @Autowired
    private BookService bookService;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    @AfterEach
    void clearCaches() {
        cacheManager.getCacheNames().forEach(name ->
                Objects.requireNonNull(cacheManager.getCache(name)).clear());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void typedQueriesConstructRecordsAndFilterAndOrderRows(boolean nativeSql) {
        String prefix = UUID.randomUUID().toString();
        Book last = book(prefix + " Z", false);
        Book first = book(prefix + " A", true);
        book("An unrelated book", true);
        flushAndClear();

        List<BookSummary> results = nativeSql
                ? queries.findSummariesNative(prefix + "%")
                : queries.findSummaries(prefix + "%");

        assertThat(results).containsExactly(
                new BookSummary(first.getId(), first.getName(), first.getIsbn()),
                new BookSummary(last.getId(), last.getName(), last.getIsbn()));
        assertThat(nativeSql ? queries.findSummariesNative(prefix + " missing")
                : queries.findSummaries(prefix + " missing")).isEmpty();
    }

    @Test
    void jpqlToCriteriaPreservesOriginalFilterAndAddsAvailability() {
        String prefix = UUID.randomUUID().toString();
        Book last = book(prefix + " Z", true);
        Book first = book(prefix + " A", true);
        book(prefix + " Unavailable", false);
        book("Available but outside the original JPQL filter", true);
        flushAndClear();

        assertThat(queries.findAvailableBooks(prefix + "%"))
                .extracting(Book::getId)
                .containsExactly(first.getId(), last.getId());
    }

    @Test
    void batchLookupPreservesRequestedOrderAndDuplicates() {
        Book first = book("First batch book", true);
        Book second = book("Second batch book", true);
        flushAndClear();

        List<Book> loaded = queries.getBooks(List.of(second.getId(), first.getId(), second.getId()));

        assertThat(loaded).extracting(Book::getId)
                .containsExactly(second.getId(), first.getId(), second.getId());
        assertThat(loaded.getFirst()).isSameAs(loaded.getLast());
        assertThat(queries.getBooks(List.of())).isEmpty();
    }

    @Test
    void batchLookupRejectsAMissingBook() {
        Book existing = book("Existing batch book", true);
        flushAndClear();

        assertThatThrownBy(() -> queries.getBooks(List.of(existing.getId(), UUID.randomUUID())))
                .isInstanceOf(JpaObjectRetrievalFailureException.class)
                .hasCauseInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void namedNativeStatementFlushesPendingChangesAndRefreshesBothCaches() {
        Book original = book("Original native title", true);
        Book other = book("Another native title", true);
        UUID id = original.getId();
        bookService.findById(id);
        bookService.findAll();
        original.setIsbn("pending-isbn-change");

        assertThat(bookService.renameBookNative(id, "Renamed native title")).isEqualTo(1);

        assertThat(entityManager.contains(original)).isFalse();
        Book renamed = bookService.findById(id).orElseThrow();
        assertThat(renamed.getName()).isEqualTo("Renamed native title");
        assertThat(renamed.getIsbn()).isEqualTo("pending-isbn-change");
        assertThat(bookService.findAll()).filteredOn(book -> id.equals(book.getId()))
                .extracting(Book::getName).containsExactly("Renamed native title");
        assertThat(entityManager.get(Book.class, other.getId()).getName()).isEqualTo("Another native title");
        assertThat(bookService.renameBookNative(UUID.randomUUID(), "Missing")).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void statementsUpdateOnlyTheRequestedBookAndRefreshBothCaches(boolean criteria) {
        Book original = book("Statement book", false);
        Book other = book("Other statement book", false);
        UUID id = original.getId();
        bookService.findById(id);
        bookService.findAll();

        int updated = criteria ? bookService.changeAvailabilityWithCriteria(id, true)
                : bookService.changeAvailability(id, true);

        assertThat(updated).isEqualTo(1);
        assertThat(entityManager.contains(original)).isFalse();
        assertThat(bookService.findById(id).orElseThrow().isAvailable()).isTrue();
        assertThat(bookService.findAll()).filteredOn(book -> id.equals(book.getId()))
                .extracting(Book::isAvailable).containsExactly(true);
        assertThat(entityManager.get(Book.class, other.getId()).isAvailable()).isFalse();
        UUID missingId = UUID.randomUUID();
        assertThat(criteria ? bookService.changeAvailabilityWithCriteria(missingId, true)
                : bookService.changeAvailability(missingId, true)).isZero();
    }

    private Book book(String name, boolean available) {
        Book book = new Book();
        book.setName(name);
        book.setIsbn(UUID.randomUUID().toString());
        book.setAvailable(available);
        entityManager.persist(book);
        return book;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
