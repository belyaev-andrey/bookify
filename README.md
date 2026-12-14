# Bookify Application with Spring Modulith

This project demonstrates the use of Spring Modulith to create a modular application structure for a book management system.

## Runtime stack

- Java 21 or later
- Spring Boot 4.2.0, including Spring Framework 7.1.0 and Spring Data JPA 4.2.0
- Hibernate ORM 8.0.0.CR3 and Jakarta Persistence 4.0.0-M8
- Spring Modulith 2.2.0

Hibernate ORM and Jakarta Persistence are still preview releases. The Hibernate and Jakarta Persistence versions explicitly override Spring Boot's defaults. Spring Data JPA 4.2 supplies compatibility adapters for the JPA 4.0 APIs.

Spring Modulith persists its event publication log through its JDBC starter because its JPA event store still calls query methods removed in JPA 4.0. Application entities and repositories use Hibernate and Spring Data JPA. The JDBC store uses the existing event publication tables managed by Liquibase; automatic JDBC schema initialization is disabled.

Run the test suite with Java 21 and Docker available for PostgreSQL Testcontainers:

```shell
./mvnw clean verify
```

The event publication integration tests cover successful asynchronous processing and completion, and rollback of both an entity and its publication in the same transaction.

## Hibernate screenshot samples

All examples are executable against PostgreSQL through the integration tests, using Hibernate **8.0.0.CR3** and Jakarta Persistence **4.0.0-M8**.

### Hibernate 8 / JPA 4 API samples

These samples use APIs or behavior added to the JPA 4 standard. Some, including implicit record construction and JPQL-to-Criteria conversion, were Hibernate extensions in earlier releases; their inclusion here demonstrates JPA 4 standardization rather than a capability exclusive to Hibernate 8.

| Sample | Start here | What to show in the editor |
| --- | --- | --- |
| Named JPQL statement | `BookService.renameBook` → `Book` / `@NamedStatement(name = "Book.rename")` | Navigate from the string in `createNamedStatement("Book.rename")` to the JPQL text block. |
| Named native SQL statement | `BookService.renameBookNative` → `Book` / `@NamedNativeStatement(name = "Book.renameNative")` | Navigate to the SQL declaration; compare the `book` table and column names with the JPQL entity properties. |
| Ad hoc mutation statement | `BookService.changeAvailability` | Show `createStatement(…)`, parameter binding, and `Statement.execute()` returning the affected-row count. |
| Criteria mutation statement | `BookService.changeAvailabilityWithCriteria` | Show a `CriteriaUpdate`, now a `CriteriaStatement`, passed to `createStatement(update).execute()`. The Criteria update builder itself predates JPA 4. |
| JPQL-to-Criteria conversion | `Jpa4BookQueries.findAvailableBooks` | Show `CriteriaBuilder.createQuery(Book.class, jpql)`, `getRootList()`, and an additional availability predicate combined with the original name filter. |
| Implicit JPQL record construction | `Jpa4BookQueries.findSummaries` → `BookSummary` | Show a multi-column `SELECT` without `SELECT new`, with `BookSummary.class` supplying the constructor result type. |
| Typed native record result | `Jpa4BookQueries.findSummariesNative` → `BookSummary` | Show `createNativeQuery(sql, BookSummary.class)` returning typed records without `@SqlResultSetMapping` or casts. Column order and types match the record constructor. |
| Typed entity graph query | `Jpa4BorrowingQueries.findWithDetails` → `Borrowing` | Show `getEntityGraph(Borrowing.class, "Borrowing.details")` and `createQuery(jpql, graph)`; the graph supplies both the result type and load plan. |
| Batch entity lookup | `Jpa4BookQueries.getBooks` | Show `EntityManager.getMultiple(Book.class, ids)`. Results preserve requested ID order, including duplicates; a missing ID fails instead of producing a null entry. |

Mutations flush pending entity changes, clear stale managed state, and evict the affected book and catalogue caches. The examples have no additional HTTP endpoints; run them through `Jpa4BookExamplesTest` and `BorrowingQuerySamplesTest`.

The [JPA 4 revision history](https://github.com/jakartaee/persistence/blob/main/spec/src/main/asciidoc/appA-revision-history.adoc) describes the API and query-result changes. This project remains pinned to milestone APIs; later JPA 4 drafts may differ.

### Other Hibernate capabilities

These examples also work with earlier Hibernate releases and do not demonstrate a Hibernate 8 or JPA 4 addition.

| Sample | Start here | What to show in the editor |
| --- | --- | --- |
| HQL completion and validation | `BorrowingRepository.findOverdueBorrowings` | Invoke completion after `b.member.` to show `email`, `enabled`, and other mapped properties; navigate between `:borrowedBefore` / `:emailDomain` and their `@Param` declarations. |
| Record projection | `BorrowingRepository.findSummariesByMemberId` → `BorrowingSummary` | Show the `SELECT new` constructor expression beside the record; navigate from the query to its constructor or from property paths to entity fields. |
| Named entity graph | `BorrowingRepository.findById` → `Borrowing` / `@NamedEntityGraph(name = "Borrowing.details")` | Navigate from the graph name to its declaration and show completion or navigation for the `book`, `requestedBook`, and `member` attribute names. |
| CTE and window function | `BookFineRateRepository.findLatestRatesAsOf` → `ApplicableFineRate` | Show `WITH rankedRates`, `row_number() OVER (PARTITION BY … ORDER BY …)`, and the record projection that returns the latest applicable rate for each book. |

On the default macOS keymap, use **⌘B** for Go to Declaration, **⌥Space** for Quick Definition, and **⌃Space** for completion. Screenshot navigation, completion, and highlighting depend on the installed IntelliJ IDEA version and enabled persistence support.

For an inspection screenshot, temporarily change `b.member.email` to `b.member.emali` in the overdue query, or change `:borrowedBefore` to a name that does not match `@Param`. Capture the diagnostic, then undo the edit before running the application: Spring Data validates these queries at startup.

`Jpa4BookExamplesTest` covers typed JPQL/native record results, Criteria filtering, ordered batch loading, missing IDs, mutation row counts, persistence-context refresh, and cache eviction. `BookCachingTest` covers the original JPQL mutation and cache behavior. `BorrowingQuerySamplesTest` covers overdue filtering, record results, and graph associations loaded through both the repository and the JPA 4 graph query API. `BookFineRateQuerySamplesTest` covers historical rates, future-rate exclusion, per-book ranking, and deterministic ordering when effective dates tie.

## Application Architecture

### Spring Data Repositories AOT implementation

To run the application with AOT enabled, do the following:
* In the `spring.properties` file set `spring.aot.enabled=false`
* Build the application with the `aot` Maven profile active (this is what actually triggers AOT processing)
```shell
./mvnw clean verify -Paot
```
* Set `spring.aot.enabled` to `true`
* Run the application
```shell
set SPRING_PROFILES_ACTIVE=aot
./mvnw spring-boot:run     
```
The application should display in the console:
```shell
Starting AOT-processed BookifyApplication using Java 26...
```
⚠️ Spring Boot Docker Compose integration DOES NOT WORK in AOT mode


### Modules

The application is organized into the following modules:

1. **Books Module** (`org.jetbrains.conf.bookify.books`)
   - Responsible for managing books in the system
   - Provides functionality for adding, removing, and searching for books
   - Defined with `@ApplicationModule` annotation in `package-info.java`

2. **Members Module** (`org.jetbrains.conf.bookify.members`)
   - Responsible for managing members of the service
   - Handles member registration, profile management, and authentication
   - Defined with `@ApplicationModule` annotation in `package-info.java`
   - Has an allowed dependency on the Books module

3. **Payments Module** (`org.jetbrains.conf.bookify.payments`)
   - Manages overdue-fine rates for books and processes fines when a book is returned late
   - Listens for `AssignFineEvent`; exposes `PaymentsAPI` for setting and reading fine rates
   - Defined with `@ApplicationModule` annotation in `package-info.java`
   - Has an allowed dependency on the Events module

### Module Structure

Each module follows these Spring Modulith best practices:

1. **Clear Module Boundaries**
   - Each module is contained in its own package
   - Module boundaries are explicitly defined using `package-info.java` files
   - Dependencies between modules are explicitly declared

2. **Internal Structure**
   - Each module has a clear internal structure with appropriate classes
   - Entity classes (e.g., `Book`, `Member`) define the domain model
   - Repository classes handle data access
   - Service classes implement business logic
   - Controller classes expose REST APIs

### Data Models

#### Books Module
- **Book Entity**
  - `id` (UUID): Primary key
  - `name` (String): Name of the book
  - `isbn` (String): ISBN of the book

#### Members Module
- **Member Entity**
  - `id` (UUID): Primary key
  - `name` (String): Name of the member
  - `email` (String): Email address of the member
  - `password` (String): Password for authentication
  - `enabled` (boolean): Whether the member account is active

#### Payments Module
- **BookFineRateEntity**
  - `id` (UUID): Primary key
  - `bookId` (UUID): The book this rate applies to
  - `pricePerDayOverdue` (BigDecimal): Fine charged per day overdue
  - `effectiveDate` (LocalDate): Date from which this rate applies

### REST API Endpoints

#### Books Module
- `GET /api/books`: Get all books in the catalogue
- `POST /api/books`: Add a book to the catalogue
- `DELETE /api/books/{id}`: Remove a book from the catalogue
- `GET /api/books/search?name={name}`: Search for books by name

#### Members Module
- `GET /api/members`: Get all members
- `GET /api/members/active`: Get all active members
- `POST /api/members`: Add a new member
- `PUT /api/members/{id}/disable`: Disable a member
- `GET /api/members/search?name={name}&email={email}`: Search for members by name or email
- `GET /api/members/{id}`: Get a member by id

### Database Structure

The application uses a PostgreSQL database with the following tables:

1. **book**
   - `id` (UUID, primary key)
   - `name` (varchar)
   - `isbn` (varchar)

2. **member**
   - `id` (UUID, primary key)
   - `name` (varchar)
   - `email` (varchar)
   - `password` (varchar)
   - `enabled` (boolean, default true)

3. **book_fine_rate**
   - `id` (UUID, primary key)
   - `book_id` (UUID)
   - `price_per_day_overdue` (numeric(10,2))
   - `effective_date` (date)

Database migrations are managed using Liquibase, with XML changelogs in the `src/main/resources/db/changelog` directory.

### Docker Setup

The application includes a Docker Compose configuration for running the PostgreSQL database:

```yaml
services:
  postgres:
    image: 'postgres:17-alpine'
    environment:
      - 'POSTGRES_DB=bookify'
      - 'POSTGRES_PASSWORD=secret'
      - 'POSTGRES_USER=bookify'
    ports:
      - '5432'
```
Spring Boot Docker Compose integration DOES NOT WORK in AOT mode

## Testing with Spring Modulith

The project includes the following tests:

1. **Application Structure Tests** (`ModulithTests.java`)
   - Verifies that the overall application structure follows Spring Modulith conventions
   - Generates documentation of the application's modular structure

2. **Module-Specific Tests**
   - `BooksModuleTests.java` - Verifies the structure and functionality of the Books module
   - `MembersModuleTests.java` - Verifies the structure of the Members module
   - `BookControllerTest.java` - Tests the REST API for the Books module
   - `MemberControllerTest.java` - Tests the REST API for the Members module

## Benefits of Spring Modulith

Using Spring Modulith in this application provides several benefits:

1. **Improved Maintainability**
   - Clear module boundaries make the codebase easier to understand and maintain
   - Changes to one module have minimal impact on other modules

2. **Better Testability**
   - Modules can be tested in isolation
   - Integration tests can focus on specific module interactions

3. **Enhanced Documentation**
   - Spring Modulith automatically generates documentation of the application's structure
   - Module boundaries and dependencies are explicitly documented

4. **Evolutionary Architecture**
   - Modules can evolve independently
   - The application can be refactored or extended more easily

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
