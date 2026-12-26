package io.github.trysac.hibernate_schema_drift;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Transient;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.hibernate.boot.Metadata;
import org.hibernate.mapping.PersistentClass;
import org.hibernate.mapping.Table;

/**
 * Compares Hibernate ORM {@link Metadata} against the actual database schema reached through a
 * {@link DataSource} using JDBC metadata.
 */
public final class SchemaDrift {
  private static final Map<Class<?>, Integer> JAVA_SQL_TYPES =
      Map.ofEntries(
          Map.entry(String.class, Types.VARCHAR),
          Map.entry(Long.class, Types.BIGINT),
          Map.entry(long.class, Types.BIGINT),
          Map.entry(Integer.class, Types.INTEGER),
          Map.entry(int.class, Types.INTEGER),
          Map.entry(Short.class, Types.SMALLINT),
          Map.entry(short.class, Types.SMALLINT),
          Map.entry(Byte.class, Types.TINYINT),
          Map.entry(byte.class, Types.TINYINT),
          Map.entry(Boolean.class, Types.BOOLEAN),
          Map.entry(boolean.class, Types.BOOLEAN),
          Map.entry(BigDecimal.class, Types.DECIMAL),
          Map.entry(BigInteger.class, Types.NUMERIC),
          Map.entry(Double.class, Types.DOUBLE),
          Map.entry(double.class, Types.DOUBLE),
          Map.entry(Float.class, Types.REAL),
          Map.entry(float.class, Types.REAL),
          Map.entry(byte[].class, Types.VARBINARY),
          Map.entry(LocalDate.class, Types.DATE),
          Map.entry(LocalDateTime.class, Types.TIMESTAMP),
          Map.entry(LocalTime.class, Types.TIME),
          Map.entry(java.sql.Date.class, Types.DATE),
          Map.entry(Timestamp.class, Types.TIMESTAMP));

  private static final Map<Integer, String> JDBC_TYPE_NAMES =
      Map.ofEntries(
          Map.entry(Types.INTEGER, "INTEGER"),
          Map.entry(Types.VARCHAR, "VARCHAR"),
          Map.entry(Types.BIGINT, "BIGINT"),
          Map.entry(Types.DECIMAL, "DECIMAL"),
          Map.entry(Types.BOOLEAN, "BOOLEAN"),
          Map.entry(Types.TIMESTAMP, "TIMESTAMP"),
          Map.entry(Types.DATE, "DATE"),
          Map.entry(Types.TIME, "TIME"),
          Map.entry(Types.CHAR, "CHAR"),
          Map.entry(Types.LONGVARCHAR, "LONGVARCHAR"),
          Map.entry(Types.NUMERIC, "NUMERIC"),
          Map.entry(Types.SMALLINT, "SMALLINT"),
          Map.entry(Types.TINYINT, "TINYINT"),
          Map.entry(Types.DOUBLE, "DOUBLE"),
          Map.entry(Types.FLOAT, "FLOAT"),
          Map.entry(Types.REAL, "REAL"),
          Map.entry(Types.BINARY, "BINARY"),
          Map.entry(Types.VARBINARY, "VARBINARY"),
          Map.entry(Types.LONGVARBINARY, "LONGVARBINARY"),
          Map.entry(Types.CLOB, "CLOB"),
          Map.entry(Types.BLOB, "BLOB"),
          Map.entry(Types.NCHAR, "NCHAR"),
          Map.entry(Types.NVARCHAR, "NVARCHAR"),
          Map.entry(Types.LONGNVARCHAR, "LONGNVARCHAR"));

  private final List<String> ignoredTablePatterns;

  private SchemaDrift(List<String> ignoredTablePatterns) {
    this.ignoredTablePatterns = List.copyOf(ignoredTablePatterns);
  }

  /**
   * Compares the given Hibernate metadata with the database schema from the data source. No tables
   * are ignored.
   *
   * @param metadata the Hibernate metadata to compare
   * @param dataSource the data source of the real database
   * @return the drift report
   */
  public static DriftReport compare(Metadata metadata, DataSource dataSource) {
    return compare(metadata, dataSource, new String[0]);
  }

  /**
   * Compares the given Hibernate metadata with the database schema from the data source, ignoring
   * tables whose names match any of the supplied patterns. Patterns are case-insensitive and
   * support {@code *} as a wildcard.
   *
   * @param metadata the Hibernate metadata to compare
   * @param dataSource the data source of the real database
   * @param ignoredTablePatterns table name patterns to ignore
   * @return the drift report
   */
  public static DriftReport compare(
      Metadata metadata, DataSource dataSource, String... ignoredTablePatterns) {
    return new SchemaDrift(Arrays.asList(ignoredTablePatterns)).doCompare(metadata, dataSource);
  }

  /**
   * Compares the given Hibernate metadata with the database schema from the data source, ignoring
   * tables whose names match any of the supplied patterns. Patterns are case-insensitive and
   * support {@code *} as a wildcard.
   *
   * @param metadata the Hibernate metadata to compare
   * @param dataSource the data source of the real database
   * @param ignoredTablePatterns table name patterns to ignore
   * @return the drift report
   */
  public static DriftReport compare(
      Metadata metadata, DataSource dataSource, Collection<String> ignoredTablePatterns) {
    return new SchemaDrift(new ArrayList<>(ignoredTablePatterns)).doCompare(metadata, dataSource);
  }

  private DriftReport doCompare(Metadata metadata, DataSource dataSource) {
    Objects.requireNonNull(metadata, "metadata");
    Objects.requireNonNull(dataSource, "dataSource");
    DriftReport report = new DriftReport();
    try (Connection connection = dataSource.getConnection()) {
      DatabaseMetaData dbMeta = connection.getMetaData();
      Map<String, String> dbTables = readDatabaseTables(dbMeta);
      for (PersistentClass persistentClass : metadata.getEntityBindings()) {
        Table table = persistentClass.getTable();
        String tableName = table.getName();
        if (isIgnored(tableName)) {
          continue;
        }
        String actualTableName = dbTables.get(tableName.toLowerCase(Locale.ROOT));
        if (actualTableName == null) {
          report.add(
              new Difference(
                  tableName,
                  null,
                  DifferenceKind.MISSING_TABLE,
                  "table '" + tableName + "' does not exist"));
          continue;
        }
        compareColumns(tableName, actualTableName, persistentClass, dbMeta, report);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Failed to read database schema", e);
    }
    return report;
  }

  private boolean isIgnored(String tableName) {
    String lower = tableName.toLowerCase(Locale.ROOT);
    for (String pattern : ignoredTablePatterns) {
      if (matchesPattern(lower, pattern.toLowerCase(Locale.ROOT))) {
        return true;
      }
    }
    return false;
  }

  private boolean matchesPattern(String value, String pattern) {
    String regex =
        Arrays.stream(pattern.split("\\*", -1))
            .map(Pattern::quote)
            .collect(Collectors.joining(".*"));
    return value.matches(regex);
  }

  private static String escapeSearch(DatabaseMetaData dbMeta, String name) throws SQLException {
    String escape = dbMeta.getSearchStringEscape();
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < name.length(); i++) {
      char c = name.charAt(i);
      if (c == '_' || c == '%' || String.valueOf(c).equals(escape)) {
        sb.append(escape);
      }
      sb.append(c);
    }
    return sb.toString();
  }

  private Map<String, String> readDatabaseTables(DatabaseMetaData dbMeta) throws SQLException {
    Map<String, String> tables = new HashMap<>();
    try (ResultSet rs = dbMeta.getTables(null, null, "%", null)) {
      while (rs.next()) {
        String name = rs.getString("TABLE_NAME");
        if (name != null) {
          tables.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
        }
      }
    }
    return tables;
  }

  private void compareColumns(
      String tableName,
      String actualTableName,
      PersistentClass persistentClass,
      DatabaseMetaData dbMeta,
      DriftReport report)
      throws SQLException {
    Map<String, ColumnInfo> actualColumns = readActualColumns(dbMeta, actualTableName);
    Map<String, MappedColumn> mappedColumns = extractMappedColumns(persistentClass);

    for (Map.Entry<String, MappedColumn> entry : mappedColumns.entrySet()) {
      String columnKey = entry.getKey();
      MappedColumn mapped = entry.getValue();
      if (!actualColumns.containsKey(columnKey)) {
        report.add(
            new Difference(
                tableName,
                mapped.originalName(),
                DifferenceKind.MISSING_COLUMN,
                "column '" + tableName + "." + mapped.originalName() + "' does not exist"));
        continue;
      }
      ColumnInfo actual = actualColumns.get(columnKey);
      compareColumnDetails(tableName, mapped, actual, report);
    }

    for (Map.Entry<String, ColumnInfo> entry : actualColumns.entrySet()) {
      String columnKey = entry.getKey();
      if (!mappedColumns.containsKey(columnKey)) {
        ColumnInfo actual = entry.getValue();
        String displayName = actual.originalName().toLowerCase(Locale.ROOT);
        if (!actual.nullable() && !actual.hasDefault()) {
          report.add(
              new Difference(
                  tableName,
                  displayName,
                  DifferenceKind.UNMAPPED_REQUIRED_COLUMN,
                  "column '"
                      + tableName
                      + "."
                      + displayName
                      + "' is not mapped but is NOT NULL without a default"));
        } else {
          report.add(
              new Difference(
                  tableName,
                  displayName,
                  DifferenceKind.UNMAPPED_COLUMN,
                  "column '" + tableName + "." + displayName + "' is not mapped"));
        }
      }
    }
  }

  private Map<String, ColumnInfo> readActualColumns(DatabaseMetaData dbMeta, String tableName)
      throws SQLException {
    Map<String, ColumnInfo> columns = new HashMap<>();
    try (ResultSet rs = dbMeta.getColumns(null, null, escapeSearch(dbMeta, tableName), "%")) {
      while (rs.next()) {
        String originalName = rs.getString("COLUMN_NAME");
        String key = originalName.toLowerCase(Locale.ROOT);
        int dataType = rs.getInt("DATA_TYPE");
        int size = rs.getInt("COLUMN_SIZE");
        boolean nullable = rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable;
        String columnDef = rs.getString("COLUMN_DEF");
        boolean hasDefault = columnDef != null && !columnDef.isEmpty();
        columns.put(key, new ColumnInfo(originalName, dataType, size, nullable, hasDefault));
      }
    }
    return columns;
  }

  private Map<String, MappedColumn> extractMappedColumns(PersistentClass persistentClass) {
    Map<String, MappedColumn> mapped = new HashMap<>();
    Class<?> entityClass = resolveEntityClass(persistentClass);
    if (entityClass == null) {
      return mapped;
    }
    List<Field> fields = collectFields(entityClass);
    boolean fieldAccess = fields.stream().anyMatch(SchemaDrift::hasMappingAnnotation);
    if (fieldAccess) {
      for (Field field : fields) {
        addMappedField(field, mapped);
      }
    } else {
      for (Method method : entityClass.getMethods()) {
        addMappedGetter(method, mapped);
      }
    }
    return mapped;
  }

  private Class<?> resolveEntityClass(PersistentClass persistentClass) {
    for (String accessor : List.of("getMappedClass", "getMappedPojoClass", "getClassName")) {
      try {
        Object value = PersistentClass.class.getMethod(accessor).invoke(persistentClass);
        if (value instanceof Class<?> type) {
          return type;
        }
        if (value instanceof String name) {
          return Class.forName(name);
        }
      } catch (ReflectiveOperationException ignored) {
        // Try the next accessor name.
      }
    }
    return null;
  }

  private List<Field> collectFields(Class<?> entityClass) {
    List<Field> fields = new ArrayList<>();
    for (Class<?> current = entityClass;
        current != null && current != Object.class;
        current = current.getSuperclass()) {
      fields.addAll(List.of(current.getDeclaredFields()));
    }
    return fields;
  }

  private static boolean hasMappingAnnotation(Field field) {
    return field.isAnnotationPresent(Id.class)
        || field.isAnnotationPresent(Column.class)
        || field.isAnnotationPresent(Transient.class);
  }

  private void addMappedField(Field field, Map<String, MappedColumn> mapped) {
    if (Modifier.isStatic(field.getModifiers())
        || Modifier.isTransient(field.getModifiers())
        || field.isSynthetic()
        || field.isAnnotationPresent(Transient.class)) {
      return;
    }
    Column column = field.getAnnotation(Column.class);
    boolean id = field.isAnnotationPresent(Id.class);
    String name = column != null && !column.name().isEmpty() ? column.name() : field.getName();
    addMappedColumn(mapped, name, field.getType(), column, id);
  }

  private void addMappedGetter(Method method, Map<String, MappedColumn> mapped) {
    if (method.getParameterCount() != 0
        || Modifier.isStatic(method.getModifiers())
        || method.getDeclaringClass() == Object.class
        || method.isAnnotationPresent(Transient.class)) {
      return;
    }
    if (!method.isAnnotationPresent(Column.class) && !method.isAnnotationPresent(Id.class)) {
      return;
    }
    Column column = method.getAnnotation(Column.class);
    boolean id = method.isAnnotationPresent(Id.class);
    String name = column != null && !column.name().isEmpty() ? column.name() : propertyName(method);
    addMappedColumn(mapped, name, method.getReturnType(), column, id);
  }

  private String propertyName(Method method) {
    String name = method.getName();
    if (name.startsWith("get") && name.length() > 3) {
      return decapitalize(name.substring(3));
    }
    if (name.startsWith("is") && name.length() > 2) {
      return decapitalize(name.substring(2));
    }
    return name;
  }

  private String decapitalize(String value) {
    return Character.toLowerCase(value.charAt(0)) + value.substring(1);
  }

  private void addMappedColumn(
      Map<String, MappedColumn> mapped, String name, Class<?> javaType, Column column, boolean id) {
    int jdbcType = jdbcType(javaType);
    int length = isCharacterType(jdbcType) ? (column != null ? column.length() : 255) : 0;
    boolean nullable = column != null ? column.nullable() : !id;
    mapped.put(name.toLowerCase(Locale.ROOT), new MappedColumn(name, jdbcType, length, nullable));
  }

  private static int jdbcType(Class<?> javaType) {
    Integer jdbcType = JAVA_SQL_TYPES.get(javaType);
    if (jdbcType != null) {
      return jdbcType;
    }
    return Types.OTHER;
  }

  private void compareColumnDetails(
      String tableName, MappedColumn mapped, ColumnInfo actual, DriftReport report) {
    // Java types without a JDBC mapping (UUID, Instant, enums, ...) cannot be compared: skip them
    // instead of reporting a false TYPE_MISMATCH.
    if (mapped.jdbcType() != Types.OTHER && !typesMatch(mapped.jdbcType(), actual.dataType())) {
      report.add(
          new Difference(
              tableName,
              mapped.originalName(),
              DifferenceKind.TYPE_MISMATCH,
              "column '"
                  + tableName
                  + "."
                  + mapped.originalName()
                  + "' has type "
                  + jdbcTypeName(actual.dataType())
                  + ", entity expects "
                  + jdbcTypeName(mapped.jdbcType())));
      return;
    }
    if (isCharacterType(mapped.jdbcType())
        && isCharacterType(actual.dataType())
        && mapped.length() > 0
        && actual.size() > 0
        && mapped.length() != actual.size()) {
      report.add(
          new Difference(
              tableName,
              mapped.originalName(),
              DifferenceKind.LENGTH_MISMATCH,
              "column '"
                  + tableName
                  + "."
                  + mapped.originalName()
                  + "' has length "
                  + actual.size()
                  + ", entity expects "
                  + mapped.length()));
    }
    if (!mapped.nullable() && actual.nullable()) {
      report.add(
          new Difference(
              tableName,
              mapped.originalName(),
              DifferenceKind.NULLABILITY_MISMATCH,
              "column '"
                  + tableName
                  + "."
                  + mapped.originalName()
                  + "' is nullable in database but entity expects non-null"));
    }
  }

  private static boolean typesMatch(int mappedJdbcType, int actualJdbcType) {
    if (mappedJdbcType == actualJdbcType) {
      return true;
    }
    return isDecimalType(mappedJdbcType) && isDecimalType(actualJdbcType);
  }

  private static boolean isDecimalType(int jdbcType) {
    return jdbcType == Types.DECIMAL || jdbcType == Types.NUMERIC;
  }

  private static boolean isCharacterType(int jdbcType) {
    return jdbcType == Types.CHAR
        || jdbcType == Types.VARCHAR
        || jdbcType == Types.LONGVARCHAR
        || jdbcType == Types.NCHAR
        || jdbcType == Types.NVARCHAR
        || jdbcType == Types.LONGNVARCHAR;
  }

  private static String jdbcTypeName(int jdbcType) {
    return JDBC_TYPE_NAMES.getOrDefault(jdbcType, "UNKNOWN");
  }

  private record ColumnInfo(
      String originalName, int dataType, int size, boolean nullable, boolean hasDefault) {}

  private record MappedColumn(String originalName, int jdbcType, int length, boolean nullable) {}
}
