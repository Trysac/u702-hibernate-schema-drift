# Testing

## Running

```sh
mvn test
```

## Policy

- The suite contains JUnit 5 tests executed by Maven.
- Tests build real Hibernate `Metadata` with `MetadataSources` from annotated entity classes and use an H2 in-memory database through `JdbcDataSource`.
- Tests assert returned `DriftReport` contents, `Difference` kinds and messages, and thrown `AssertionError` behavior.
- Tests use no network and no remote service.
- Each test creates its own H2 in-memory database name.
- No jqwik property tests or `@Tag("conformance")` tests are present in `src/test`.

## Tiers

All tests are in one local JUnit 5 tier; there is no separate CI conformance tier in the test code.

## Layout

The only test class is `src/test/java/io/github/trysac/hibernate_schema_drift/SchemaDriftTest.java`. It contains:

- `missingTableReportsMissingTable`: missing entity table reports `MISSING_TABLE` with `table 'orders' does not exist`.
- `missingColumnReportsMissingColumn`: missing mapped columns report `MISSING_COLUMN` for `orders.code` and `orders.total`.
- `lengthMismatchReportsLengthMismatch`: `VARCHAR(50)` against a length-100 mapping reports `LENGTH_MISMATCH`.
- `nullabilityMismatchReportsNullabilityMismatch`: a nullable column against `nullable = false` reports `NULLABILITY_MISMATCH`.
- `typeMismatchReportsTypeMismatch`: an integer column against a string mapping reports `TYPE_MISMATCH`.
- `unmappedRequiredColumnReportsError`: an unmapped `NOT NULL` column without a default reports `UNMAPPED_REQUIRED_COLUMN`.
- `unmappedNullableColumnReportsWarning`: an unmapped nullable column reports `UNMAPPED_COLUMN` with `WARNING` severity and does not fail `assertNoDrift()`.
- `ignoredTablePatternIsRespected`: the pattern `flyway_*` skips the `flyway_test` entity table.
- `schemaCreatedByHibernateHasNoDifferences` (display name `a Hibernate schema gives no differences`): a table created with SQL matching the entity gives zero differences.
- `propertyAccessEntityIsSupported`: an entity mapped through getter annotations is compared.
- `assertNoDriftThrowsWithSortedErrors`: `assertNoDrift()` throws `AssertionError` with errors sorted by table and column.
- `tableAndColumnNamesAreCaseInsensitive`: an uppercase table and columns compare equal to the lowercase mapping.
