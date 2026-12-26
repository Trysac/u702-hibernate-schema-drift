# Architecture

## Overview

The library compares JPA entity mappings represented by Hibernate `Metadata` with the live database schema read through JDBC `DatabaseMetaData`. It returns a `DriftReport` containing `Difference` objects. The entry point is `SchemaDrift.compare`.

## Components

- `SchemaDrift`: orchestrates the comparison. It reads Hibernate entity bindings and JDBC metadata, applies ignored-table patterns, and records differences.
- `DriftReport`: collects differences, exposes an unmodifiable view, and provides `assertNoDrift()`, which throws on error-level differences sorted by table and column.
- `Difference`: immutable value object holding table, optional column, `DifferenceKind`, and message.
- `DifferenceKind`: enum of difference categories, each with a `Severity` of `ERROR` or `WARNING`.

## Comparison algorithm

1. Open a JDBC connection from the supplied `DataSource` and read all table names from `DatabaseMetaData.getTables(null, null, "%", null)`, keyed case-insensitively.
2. For each Hibernate entity binding:
   - Read the mapped table name and skip it when it matches an ignored pattern (case-insensitive, `*` wildcard).
   - If the table is absent, report `MISSING_TABLE`.
   - Otherwise read actual columns from `DatabaseMetaData.getColumns` and extract mapped columns from the entity class.
3. Mapped columns are extracted from fields when any field has `@Id`, `@Column`, or `@Transient`; otherwise from public zero-argument getters annotated with `@Column` or `@Id`. Static, transient, synthetic fields and `@Transient` members are skipped.
4. For each mapped column:
   - Absent in the database -> `MISSING_COLUMN`.
   - JDBC type differs (DECIMAL and NUMERIC are treated as equal) -> `TYPE_MISMATCH`.
   - Character types with different non-zero lengths -> `LENGTH_MISMATCH`.
   - Entity requires non-null but database column is nullable -> `NULLABILITY_MISMATCH`.
5. For each database column not mapped by the entity:
   - `NOT NULL` and no column default -> `UNMAPPED_REQUIRED_COLUMN` (`ERROR`).
   - Otherwise -> `UNMAPPED_COLUMN` (`WARNING`).
6. `assertNoDrift()` filters `ERROR` differences, sorts by table and column case-insensitively, and throws `AssertionError` with one message line per error.

## Decisions

- Use Hibernate `Metadata` as the source of entity mappings.
- Use JDBC `DatabaseMetaData` for the actual schema.
- Compare table and column names case-insensitively.
- Treat unmapped columns as warnings unless they are `NOT NULL` without a default, which is an error.
- Report a type mismatch before length and nullability checks; a `TYPE_MISMATCH` column does not also receive length or nullability checks.

## Testing

- `SchemaDriftTest` uses H2 in-memory databases and Hibernate metadata built from annotated entities.
- Tests cover all difference kinds, ignored table patterns, property access, case-insensitive names, and sorted `assertNoDrift()` errors.
