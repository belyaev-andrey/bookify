package org.jetbrains.conf.bookify.books;

import org.jetbrains.conf.bookify.DbConfiguration;
import org.jetbrains.conf.bookify.events.BookReturnedEvent;
import org.jspecify.annotations.NullUnmarked;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@Import(DbConfiguration.class)
@ActiveProfiles("test")
@NullUnmarked
class BookEventPublicationTest {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void committedEventUpdatesBookAndRecordsCompletion() {
        Book book = bookRepository.save(unavailableBook());
        UUID bookId = Objects.requireNonNull(book.getId());

        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                    eventPublisher.publishEvent(new BookReturnedEvent(bookId, UUID.randomUUID())));

            await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
                assertThat(bookRepository.findById(bookId).orElseThrow().isAvailable()).isTrue();
                assertThat(publications(bookId, "AND status = 'COMPLETED' AND completion_date IS NOT NULL"))
                        .isEqualTo(1);
            });
        } finally {
            jdbcClient.sql("DELETE FROM event_publication WHERE serialized_event LIKE :bookId")
                    .param("bookId", "%" + bookId + "%")
                    .update();
            bookRepository.deleteById(bookId);
        }
    }

    @Test
    void rolledBackTransactionPersistsNeitherBookNorEvent() {
        Book book = unavailableBook();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            bookRepository.save(book);
            eventPublisher.publishEvent(new BookReturnedEvent(book.getId(), UUID.randomUUID()));
            assertThat(publications(book.getId(), "")).isEqualTo(1);
            status.setRollbackOnly();
        });

        UUID bookId = Objects.requireNonNull(book.getId());
        assertThat(bookRepository.findById(bookId)).isEmpty();
        assertThat(publications(bookId, "")).isZero();
    }

    private long publications(UUID bookId, String condition) {
        return jdbcClient.sql("SELECT count(*) FROM event_publication "
                        + "WHERE event_type = :eventType AND serialized_event LIKE :bookId " + condition)
                .param("eventType", BookReturnedEvent.class.getName())
                .param("bookId", "%" + bookId + "%")
                .query(Long.class)
                .single();
    }

    private static Book unavailableBook() {
        Book book = new Book();
        book.setName("Event publication test");
        book.setIsbn("9780000000003");
        book.setAvailable(false);
        return book;
    }
}
