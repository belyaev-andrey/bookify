package org.jetbrains.conf.bookify.members;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Repository
@Transactional(readOnly = true)
class Jpa4BorrowingQueries {

    private final EntityManager entityManager;

    Jpa4BorrowingQueries(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** JPA 4 uses a typed graph both as the result type and as the query's load graph. */
    List<Borrowing> findWithDetails(UUID memberId) {
        var graph = entityManager.getEntityGraph(Borrowing.class, "Borrowing.details");
        return entityManager.createQuery("""
                SELECT b FROM Borrowing b
                WHERE b.member.id = :memberId
                ORDER BY b.id
                """, graph)
                .setParameter("memberId", memberId)
                .getResultList();
    }
}
