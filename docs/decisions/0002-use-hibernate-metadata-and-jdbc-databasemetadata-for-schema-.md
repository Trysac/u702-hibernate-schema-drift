# Use Hibernate Metadata and JDBC DatabaseMetaData for schema drift comparison

Status: accepted (generated, pending human review)

## Context

The library must compare JPA entities with the actual database schema. Entities are defined via JPA annotations and managed by Hibernate. The schema is accessible through a DataSource.

## Decision

Use Hibernate's Metadata object to obtain entity mappings and JDBC's DatabaseMetaData to read the actual schema. This approach is database-agnostic and leverages standard APIs.

## Consequences

Advantages: works with any JPA provider (though tested with Hibernate), no need to parse SQL DDL. Disadvantages: Hibernate-specific Metadata is required, which may limit usage to Hibernate-based projects. Type comparison relies on JDBC type codes, which can miss vendor-specific differences.
