# Stack

## Used

| Tool | Why |
|---|---|
| Java 21 | The code uses records, pattern matching for `instanceof`, and `Stream.toList()`. |
| Maven | Build and dependency coordinates; tests run with `mvn test`. |
| Hibernate ORM (`org.hibernate.orm:hibernate-core`) | `Metadata`, `PersistentClass`, and `Table` are the entity mapping source. |
| Jakarta Persistence (`jakarta.persistence:jakarta.persistence-api`) | `@Id`, `@Column`, and `@Transient` annotations are read from entities. |
| JDBC (`java.sql`, `javax.sql`) | `DataSource` and `DatabaseMetaData` provide the actual database schema. |
| H2 (`com.h2database:h2`) | In-memory database used by the tests. |
| JUnit 5 | Test framework used by `SchemaDriftTest`. |

## Discarded

No discarded tools are recorded in the repository.
