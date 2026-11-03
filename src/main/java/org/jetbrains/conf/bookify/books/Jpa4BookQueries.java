package org.jetbrains.conf.bookify.books;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** JPA 4 query APIs implemented by the project's Hibernate 8 provider. */
@Repository
@Transactional(readOnly = true)
class Jpa4BookQueries {

    private final EntityManager entityManager;

    Jpa4BookQueries(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** JPA 4 infers the record constructor from the result class; SELECT NEW is optional. */
    List<BookSummary> findSummaries(String namePattern) {
        return entityManager.createQuery("""
                SELECT b.id, b.name, b.isbn
                FROM Book b
                WHERE b.name LIKE :namePattern
                ORDER BY b.name, b.id
                """, BookSummary.class)
                .setParameter("namePattern", namePattern)
                .getResultList();
    }

    /** JPA 4 types native results and maps columns to a matching record constructor. */
    List<BookSummary> findSummariesNative(String namePattern) {
        return entityManager.createNativeQuery("""
                SELECT b.id, b.name, b.isbn
                FROM book b
                WHERE b.name LIKE ?1
                ORDER BY b.name, b.id
                """, BookSummary.class)
                .setParameter(1, namePattern)
                .getResultList();
    }

    /** JPA 4 converts JPQL into editable Criteria, preserving the original WHERE clause. */
    List<Book> findAvailableBooks(String namePattern) {
        var builder = entityManager.getCriteriaBuilder();
        var query = builder.createQuery(Book.class, """
                SELECT b FROM Book b
                WHERE b.name LIKE :namePattern
                ORDER BY b.name, b.id
                """);
        var book = query.getRootList().getFirst();
        var nameFilter = Objects.requireNonNull(query.getRestriction());
        query.where(builder.and(nameFilter, builder.isTrue(book.get("available"))));

        return entityManager.createQuery(query)
                .setParameter("namePattern", namePattern)
                .getResultList();
    }

    /** JPA 4 batch lookup preserves ID order and fails if a requested book is missing. */
    List<Book> getBooks(List<UUID> ids) {
        return entityManager.getMultiple(Book.class, ids);
    }
}
