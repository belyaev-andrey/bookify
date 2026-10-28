package org.jetbrains.conf.bookify.books;

import org.jetbrains.conf.bookify.DbConfiguration;
import org.jetbrains.conf.bookify.events.BookReturnedEvent;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.SimpleKey;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.jetbrains.conf.bookify.books.BookService.ALL_BOOKS_CACHE;
import static org.jetbrains.conf.bookify.books.BookService.BOOKS_CACHE;

@SpringBootTest
@Import(DbConfiguration.class)
@ActiveProfiles("test")
class BookCachingTest {

    private static final UUID SEEDED_BOOK_ID = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a13");

    @Autowired
    private BookService bookService;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private CacheManager cacheManager;

    // Also after each test: its cleanup deletes through the repository, which bypasses eviction
    @BeforeEach
    @AfterEach
    void clearCaches() {
        cacheManager.getCacheNames().forEach(name -> cache(name).clear());
    }

    @Test
    void findByIdIsServedFromCache() {
        Book first = bookService.findById(SEEDED_BOOK_ID).orElseThrow();
        Book second = bookService.findById(SEEDED_BOOK_ID).orElseThrow();

        assertThat(second).isSameAs(first);
        assertThat(cache(BOOKS_CACHE).get(SEEDED_BOOK_ID)).isNotNull();
    }

    @Test
    void findByIdDoesNotCacheMissingBook() {
        UUID missingId = UUID.randomUUID();

        assertThat(bookService.findById(missingId)).isEmpty();
        assertThat(cache(BOOKS_CACHE).get(missingId)).isNull();
    }

    @Test
    void saveBookRefreshesCachedBookAndEvictsList() {
        Book saved = bookService.saveBook(book(null, "Cache Test Book", "9780000000001", true));
        UUID bookId = Objects.requireNonNull(saved.getId());

        try {
            bookService.findById(bookId);
            bookService.findAll();
            assertThat(cache(ALL_BOOKS_CACHE).get(SimpleKey.EMPTY)).isNotNull();

            bookService.saveBook(book(bookId, "Renamed Cache Test Book", "9780000000001", true));

            assertThat(cache(BOOKS_CACHE).get(bookId, Book.class))
                    .isNotNull()
                    .extracting(Book::getName)
                    .isEqualTo("Renamed Cache Test Book");
            assertThat(cache(ALL_BOOKS_CACHE).get(SimpleKey.EMPTY)).isNull();
        } finally {
            bookRepository.deleteById(bookId);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void namedStatementsRenameOnlyTheRequestedBookAndRefreshCaches(boolean nativeSql) {
        Book original = bookRepository.save(book(null, "Original title", "9780000000003", true));
        Book other = bookRepository.save(book(null, "Another book", "9780000000004", true));
        UUID bookId = Objects.requireNonNull(original.getId());
        UUID otherBookId = Objects.requireNonNull(other.getId());

        try {
            assertThat(bookService.findById(bookId).orElseThrow().getName()).isEqualTo("Original title");
            assertThat(bookService.findAll()).extracting(Book::getName).contains("Original title");

            int updatedBooks = nativeSql
                    ? bookService.renameBookNative(bookId, "Updated title")
                    : bookService.renameBook(bookId, "Updated title");
            assertThat(updatedBooks).isEqualTo(1);

            assertThat(bookService.findById(bookId).orElseThrow().getName()).isEqualTo("Updated title");
            assertThat(bookService.findAll())
                    .filteredOn(book -> bookId.equals(book.getId()))
                    .extracting(Book::getName)
                    .containsExactly("Updated title");
            assertThat(bookRepository.findById(otherBookId).orElseThrow().getName()).isEqualTo("Another book");
        } finally {
            bookRepository.deleteById(bookId);
            bookRepository.deleteById(otherBookId);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void namedStatementsReturnZeroForAnUnknownBook(boolean nativeSql) {
        int updatedBooks = nativeSql
                ? bookService.renameBookNative(UUID.randomUUID(), "Missing book")
                : bookService.renameBook(UUID.randomUUID(), "Missing book");
        assertThat(updatedBooks).isZero();
    }

    @Test
    void returnListenerEvictsCachedBook() {
        Book book = bookRepository.save(book(null, "Cache Test Book", "9780000000002", false));
        UUID bookId = Objects.requireNonNull(book.getId());

        try {
            assertThat(bookService.findById(bookId).orElseThrow().isAvailable()).isFalse();

            bookService.handleBookReturnedEvent(new BookReturnedEvent(bookId, UUID.randomUUID()));

            // The listener is @Async; its eviction is the last thing it does, after its transaction commits
            await().atMost(Duration.ofSeconds(5)).until(() -> cache(BOOKS_CACHE).get(bookId) == null);

            assertThat(bookService.findById(bookId).orElseThrow().isAvailable()).isTrue();
        } finally {
            bookRepository.deleteById(bookId);
        }
    }

    private static Book book(@Nullable UUID id, String name, String isbn, boolean available) {
        Book book = new Book();
        book.setId(id);
        book.setName(name);
        book.setIsbn(isbn);
        book.setAvailable(available);
        return book;
    }

    private Cache cache(String name) {
        return Objects.requireNonNull(cacheManager.getCache(name));
    }
}
