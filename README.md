# hibernate-schema-drift

Entities and migrations drift apart and the first sign is an error in production. This library reads the Hibernate mapping and the JDBC metadata of the real database and lists each difference before the deployment.

## Installation

The library is not yet published to Maven Central. Install it from the repository:

```bash
git clone https://github.com/Trysac/u702-hibernate-schema-drift.git
cd u702-hibernate-schema-drift
mvn install
```

Then add the dependency to your `pom.xml`:

```xml
<dependency>
    <groupId>io.github.trysac</groupId>
    <artifactId>hibernate-schema-drift</artifactId>
    <version>0.1.0</version>
</dependency>
```

The code uses Hibernate ORM `Metadata` and Jakarta Persistence annotations; provide Hibernate ORM on the application classpath.

## Usage

Given a Hibernate `Metadata` and a JDBC `DataSource` for the database to inspect:

```java
import io.github.trysac.hibernate_schema_drift.DriftReport;
import io.github.trysac.hibernate_schema_drift.SchemaDrift;
import org.hibernate.boot.Metadata;
import javax.sql.DataSource;

Metadata metadata = buildHibernateMetadata(); // Hibernate Metadata for the entities
DataSource dataSource = getDataSource();      // DataSource of the real database
DriftReport report = SchemaDrift.compare(metadata, dataSource, "flyway_*");
report.assertNoDrift(); // throws AssertionError if an ERROR-level difference exists
```

### Public API

- `SchemaDrift.compare(Metadata, DataSource)` returns a `DriftReport` and ignores no tables.
- `SchemaDrift.compare(Metadata, DataSource, String...)` and `SchemaDrift.compare(Metadata, DataSource, Collection<String>)` ignore entity tables whose names match any supplied pattern. Matching is case-insensitive and `*` is a wildcard; every literal part of the pattern is quoted and each `*` becomes `.*`, so regex metacharacters such as `(`, `$` and `+` are matched literally.
- `DriftReport.getDifferences()` returns an unmodifiable list of `Difference` objects.
- `DriftReport.assertNoDrift()` throws `AssertionError` when any `ERROR` difference exists. The error text begins with `Schema drift detected:` and contains one line per error, sorted by table name (case-insensitive) and then column name (case-insensitive, nulls first). Warnings do not cause an exception.
- `Difference` exposes `getTable()`, `getColumn()` (null for table-level differences), `getKind()`, and `getMessage()`.
- `DifferenceKind` values: `MISSING_TABLE`, `MISSING_COLUMN`, `LENGTH_MISMATCH`, `NULLABILITY_MISMATCH`, `TYPE_MISMATCH`, `UNMAPPED_REQUIRED_COLUMN`, `UNMAPPED_COLUMN`. All are `ERROR` except `UNMAPPED_COLUMN`, which is `WARNING`.

Errors and limits:

- `assertNoDrift()` throws `AssertionError` for error-level drift.
- `SchemaDrift.compare(...)` throws `IllegalStateException("Failed to read database schema", cause)` when JDBC metadata cannot be read.
- Null `metadata` or `dataSource` causes `NullPointerException`.
- The comparison covers entity tables and their columns only. It does not compare indexes, foreign keys, sequences, triggers, or other constraints.
- Character length comparison uses `@Column(length = ...)`, defaulting to 255 when the annotation is absent.
- If a database column has a different JDBC type from the mapping, `TYPE_MISMATCH` is reported and the length and nullability checks for that column are not run.
- The library has been tested on H2 only.

## How to verify

```bash
mvn test
```

The test class is `src/test/java/io/github/trysac/hibernate_schema_drift/SchemaDriftTest.java`.

## Limitations

- Tested on H2 only.
- Does not compare indexes, foreign keys, or other constraints.
- Reads mapped columns from `@Id`, `@Column`, and `@Transient` on fields or property accessors; embeddables and other advanced mappings are not evaluated.
- Type comparison is based on JDBC type codes; some vendor-specific type differences may not be detected.
- Does not write migrations or alter the database.

## License

MIT

See [docs/SECURITY.md](docs/SECURITY.md) for the threat model.
