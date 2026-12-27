# Project record

## Objective

Compare JPA entities with the real database schema through JDBC metadata and report missing, extra and mismatched columns before deployment.

## Scope

In scope:

- The public API `SchemaDrift`, `DriftReport`, and `Difference` in package `io.github.trysac.hibernate_schema_drift`.
- Comparing Hibernate `Metadata` with a JDBC `DataSource` through `DatabaseMetaData`.
- Reporting `MISSING_TABLE`, `MISSING_COLUMN`, `LENGTH_MISMATCH`, `NULLABILITY_MISMATCH`, `TYPE_MISMATCH`, `UNMAPPED_REQUIRED_COLUMN`, and `UNMAPPED_COLUMN`.
- Case-insensitive table and column comparison, and ignoring entity tables by case-insensitive patterns with `*` as a wildcard.
- Asserting no error-level drift with `DriftReport.assertNoDrift()`.
- Tests using Hibernate mappings and an H2 in-memory database.

Out of scope:

- Writing migrations or changing the database.
- Comparing indexes, foreign keys, sequences, triggers, or other constraints.
- Supporting JPA providers other than Hibernate ORM.
- Databases other than H2 in the test suite.

## Timeline

| Date | Event                                                 |
| ---- | ----------------------------------------------------- |
| 2026 | Repository created from the factory utility template. |

## Effort metrics

Measured values are recorded; unmeasured values remain "pending measurement".

| Metric                  | Value               |
| ----------------------- | ------------------- |
| Tokens (input / output) | 1394894 / 96464     |
| Hours (human)           | pending measurement |
| Cost (USD)              | 0.1394              |
