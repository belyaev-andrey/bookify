package org.jetbrains.conf.bookify.books;

import java.util.UUID;

record BookSummary(UUID id, String name, String isbn) {
}
