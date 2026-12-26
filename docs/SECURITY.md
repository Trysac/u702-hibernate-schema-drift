# Security notes

## Threat model

`io.github.trysac:hibernate-schema-drift` is a library that reads Hibernate `Metadata` and JDBC `DatabaseMetaData` through a caller-supplied `DataSource`. It does not execute DDL or DML SQL statements itself.

Defended:

- The library only calls `DataSource.getConnection()` and JDBC metadata methods (`getTables`, `getColumns`, `getMetaData`); it does not issue `CREATE`, `ALTER`, `INSERT`, `UPDATE`, or `DELETE` statements.
- JDBC `SQLException` failures are wrapped in `IllegalStateException` with the message `Failed to read database schema`; the original exception is kept as the cause.
- No deserialization, shell execution, or network client is implemented in the library.
- Entity classes are resolved by reflection from the Hibernate `PersistentClass` and mapped fields/accessors are read through annotations; the library does not load arbitrary serialized data.

Not defended:

- Authentication and authorization are delegated to the supplied `DataSource` and JDBC driver; the library does not restrict the database permissions of that `DataSource`.
- Credentials, connection strings, and driver configuration are owned by the caller and are not stored or validated by the library.
- A malicious or defective JDBC driver, `DataSource`, Hibernate `Metadata`, or entity class is trusted code. Entity class loading is performed with `Class.forName` when the Hibernate API returns a class name.
- Ignored-table patterns are converted to regular expressions by escaping `.` and replacing `*` with `.*`; other regular-expression metacharacters are not escaped, and pattern execution can consume CPU on pathological input.
- The library inspects only entity tables and columns. It does not inspect migrations, indexes, foreign keys, triggers, or other database objects.
- Error messages include table and column names taken from the mapping and JDBC metadata; callers should avoid sensitive names in diagnostics they expose.
- The library does not guarantee that a called JDBC driver limits database work to metadata reads.

## Publishing

Releases are git tags; publishing to Maven Central needs a namespace account and a signing key, which are never stored in the repository.

Report vulnerabilities through the repository issue tracker.
