package org.jetbrains.conf.bookify.books;

import jakarta.persistence.*;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullUnmarked;
import org.springframework.data.domain.Persistable;

import java.util.UUID;

@Entity
@Table(name = "book")
@NamedStatement(
        name = "Book.rename",
        statement = """
                UPDATE Book b
                SET b.name = :name
                WHERE b.id = :id
                """
)
@NamedNativeStatement(
        name = "Book.renameNative",
        statement = """
                UPDATE book
                SET name = :name
                WHERE id = :id
                """
)
@NullUnmarked
public class Book implements Persistable<@NonNull UUID> {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String isbn;
    private boolean available;

    @Override
    public boolean isNew() {
        return id == null;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getIsbn() {
        return isbn;
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }
}
