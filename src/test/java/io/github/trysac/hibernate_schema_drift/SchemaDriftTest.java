package io.github.trysac.hibernate_schema_drift;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import javax.sql.DataSource;
import org.h2.jdbcx.JdbcDataSource;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests for {@link SchemaDrift} using H2 in-memory database and Hibernate mappings. */
class SchemaDriftTest {

  @Test
  void missingTableReportsMissingTable() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m1");
    // No table created
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertEquals(1, report.getDifferences().size());
    Difference diff = report.getDifferences().get(0);
    assertEquals(DifferenceKind.MISSING_TABLE, diff.getKind());
    assertEquals("table 'orders' does not exist", diff.getMessage());
  }

  @Test
  void missingColumnReportsMissingColumn() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m2");
    execute(dataSource, "CREATE TABLE orders (id BIGINT PRIMARY KEY)");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertTrue(
        report.getDifferences().stream()
            .anyMatch(
                d ->
                    d.getKind() == DifferenceKind.MISSING_COLUMN
                        && d.getMessage().equals("column 'orders.code' does not exist")));
    assertTrue(
        report.getDifferences().stream()
            .anyMatch(
                d ->
                    d.getKind() == DifferenceKind.MISSING_COLUMN
                        && d.getMessage().equals("column 'orders.total' does not exist")));
  }

  @Test
  void lengthMismatchReportsLengthMismatch() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m3");
    execute(
        dataSource,
        "CREATE TABLE orders (id BIGINT PRIMARY KEY, code VARCHAR(50), total DECIMAL(10,2))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertTrue(
        report.getDifferences().stream()
            .anyMatch(
                d ->
                    d.getKind() == DifferenceKind.LENGTH_MISMATCH
                        && d.getMessage()
                            .equals("column 'orders.code' has length 50, entity expects 100")));
  }

  @Test
  void nullabilityMismatchReportsNullabilityMismatch() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m4");
    execute(
        dataSource,
        "CREATE TABLE orders (id BIGINT PRIMARY KEY, code VARCHAR(100) NULL, total DECIMAL(10,2))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertTrue(
        report.getDifferences().stream()
            .anyMatch(
                d ->
                    d.getKind() == DifferenceKind.NULLABILITY_MISMATCH
                        && d.getMessage()
                            .equals(
                                "column 'orders.code' is nullable in database but entity expects non-null")));
  }

  @Test
  void typeMismatchReportsTypeMismatch() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m5");
    execute(
        dataSource,
        "CREATE TABLE orders (id BIGINT PRIMARY KEY, code INTEGER, total DECIMAL(10,2))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertTrue(
        report.getDifferences().stream()
            .anyMatch(
                d ->
                    d.getKind() == DifferenceKind.TYPE_MISMATCH
                        && d.getMessage().contains("type INTEGER, entity expects VARCHAR")));
  }

  @Test
  void unmappedRequiredColumnReportsError() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m6");
    execute(
        dataSource,
        "CREATE TABLE orders (id BIGINT PRIMARY KEY, code VARCHAR(100) NOT NULL, total DECIMAL(10,2), required_col INT NOT NULL)");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertTrue(
        report.getDifferences().stream()
            .anyMatch(
                d ->
                    d.getKind() == DifferenceKind.UNMAPPED_REQUIRED_COLUMN
                        && d.getMessage()
                            .equals(
                                "column 'orders.required_col' is not mapped but is NOT NULL without a default")));
  }

  @Test
  void unmappedNullableColumnReportsWarning() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m7");
    execute(
        dataSource,
        "CREATE TABLE orders (id BIGINT PRIMARY KEY, code VARCHAR(100) NOT NULL, total DECIMAL(10,2), extra_col VARCHAR(50))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    Difference warning =
        report.getDifferences().stream()
            .filter(d -> d.getKind() == DifferenceKind.UNMAPPED_COLUMN)
            .findFirst()
            .orElseThrow();
    assertEquals("column 'orders.extra_col' is not mapped", warning.getMessage());
    assertEquals(DifferenceKind.Severity.WARNING, warning.getKind().getSeverity());
    assertEquals("WARNING", warning.getKind().getSeverity().name());
    // Warning only, no error
    report.assertNoDrift(); // should not throw
  }

  @Test
  void ignoredTablePatternIsRespected() throws Exception {
    Metadata metadata = buildMetadata(IgnoredEntity.class);
    DataSource dataSource = createDataSource("m8");
    execute(dataSource, "CREATE TABLE flyway_test (id BIGINT PRIMARY KEY, wrong_col VARCHAR(10))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource, "flyway_*"); // wildcard
    assertEquals(0, report.getDifferences().size());
  }

  @Test
  @DisplayName("a Hibernate schema gives no differences")
  void schemaCreatedByHibernateHasNoDifferences() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m9");
    // Create table exactly matching the entity
    execute(
        dataSource,
        "CREATE TABLE orders (id BIGINT NOT NULL, code VARCHAR(100) NOT NULL, total DECIMAL(10,2))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertEquals(0, report.getDifferences().size());
  }

  @Test
  void propertyAccessEntityIsSupported() throws Exception {
    Metadata metadata = buildMetadata(PropertyAccessEntity.class);
    DataSource dataSource = createDataSource("m9b");
    execute(
        dataSource, "CREATE TABLE prop_entity (id BIGINT NOT NULL, label VARCHAR(20) NOT NULL)");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertEquals(0, report.getDifferences().size());
  }

  @Test
  void assertNoDriftThrowsWithSortedErrors() throws Exception {
    Metadata metadata = buildMetadata(Order.class, AnotherEntity.class);
    DataSource dataSource = createDataSource("m10");
    // Missing table for AnotherEntity, missing column in orders, and length mismatch
    execute(dataSource, "CREATE TABLE orders (id BIGINT PRIMARY KEY, total DECIMAL(10,2))");
    // AnotherEntity table not created
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertThrows(AssertionError.class, report::assertNoDrift);
    // Sort order: another_entity (table name) < orders, so another_entity first.
    AssertionError error = assertThrows(AssertionError.class, report::assertNoDrift);
    String message = error.getMessage();
    assertTrue(message.contains("table 'another_entity' does not exist"));
    assertTrue(message.contains("column 'orders.code' does not exist"));
    assertTrue(message.indexOf("another_entity") < message.indexOf("orders"));
  }

  @Test
  void tableAndColumnNamesAreCaseInsensitive() throws Exception {
    Metadata metadata = buildMetadata(Order.class);
    DataSource dataSource = createDataSource("m11");
    // Create table with uppercase names
    execute(
        dataSource,
        "CREATE TABLE ORDERS (ID BIGINT PRIMARY KEY, CODE VARCHAR(100) NOT NULL, TOTAL DECIMAL(10,2))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertEquals(0, report.getDifferences().size());
  }

  @Test
  void javaTypeWithoutJdbcMappingIsNotReportedAsTypeMismatch() throws Exception {
    Metadata metadata = buildMetadata(Token.class);
    DataSource dataSource = createDataSource("m12");
    execute(dataSource, "CREATE TABLE token (id BIGINT PRIMARY KEY, ref VARCHAR(36))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertTrue(
        report.getDifferences().stream()
            .noneMatch(d -> d.getKind() == DifferenceKind.TYPE_MISMATCH),
        () -> "unexpected TYPE_MISMATCH: " + report.getDifferences());
  }

  @Test
  void underscoreInTableNameDoesNotMatchOtherTables() throws Exception {
    Metadata metadata = buildMetadata(OrderItem.class);
    DataSource dataSource = createDataSource("m13");
    execute(dataSource, "CREATE TABLE order_item (id BIGINT PRIMARY KEY)");
    // 'orderXitem' would match LIKE 'order_item' if '_' were not escaped
    execute(dataSource, "CREATE TABLE orderXitem (id BIGINT PRIMARY KEY, code VARCHAR(10))");
    DriftReport report = SchemaDrift.compare(metadata, dataSource);
    assertEquals(0, report.getDifferences().size(), () -> "" + report.getDifferences());
  }

  @Test
  void regexMetacharactersInIgnorePatternAreLiteral() throws Exception {
    Metadata metadata = buildMetadata(IgnoredEntity.class);
    DataSource dataSource = createDataSource("m14");
    // Unbalanced '(' would be an invalid regex; it must be matched literally, so 'flyway_test'
    // is not ignored and its absence is reported.
    DriftReport report = SchemaDrift.compare(metadata, dataSource, "(flyway_*");
    assertTrue(
        report.getDifferences().stream()
            .anyMatch(d -> d.getKind() == DifferenceKind.MISSING_TABLE));
  }

  // Helper methods

  private Metadata buildMetadata(Class<?>... entities) {
    StandardServiceRegistry registry =
        new StandardServiceRegistryBuilder()
            .applySetting("hibernate.dialect", "org.hibernate.dialect.H2Dialect")
            .build();
    MetadataSources sources = new MetadataSources(registry);
    for (Class<?> entity : entities) {
      sources.addAnnotatedClass(entity);
    }
    return sources.buildMetadata();
  }

  private DataSource createDataSource(String dbName) {
    JdbcDataSource ds = new JdbcDataSource();
    ds.setURL("jdbc:h2:mem:" + dbName + ";DB_CLOSE_DELAY=-1");
    ds.setUser("sa");
    ds.setPassword("");
    return ds;
  }

  private void execute(DataSource dataSource, String sql) throws SQLException {
    try (Connection conn = dataSource.getConnection();
        Statement stmt = conn.createStatement()) {
      stmt.execute(sql);
    }
  }

  // Entity classes

  @Entity
  @Table(name = "orders")
  public static class Order {
    @Id private Long id;

    @Column(length = 100, nullable = false)
    private String code;

    @Column(precision = 10, scale = 2)
    private BigDecimal total;

    public Long getId() {
      return id;
    }

    public String getCode() {
      return code;
    }

    public BigDecimal getTotal() {
      return total;
    }
  }

  @Entity
  @Table(name = "another_entity")
  public static class AnotherEntity {
    @Id private Long id;

    @Column private String name;

    public Long getId() {
      return id;
    }

    public String getName() {
      return name;
    }
  }

  @Entity
  @Table(name = "flyway_test")
  public static class IgnoredEntity {
    @Id private Long id;

    public Long getId() {
      return id;
    }
  }

  @Entity
  @Table(name = "token")
  public static class Token {
    @Id private Long id;

    @Column(length = 36)
    private UUID ref;

    public Long getId() {
      return id;
    }

    public UUID getRef() {
      return ref;
    }
  }

  @Entity
  @Table(name = "order_item")
  public static class OrderItem {
    @Id private Long id;

    public Long getId() {
      return id;
    }
  }

  @Entity
  @Table(name = "prop_entity")
  public static class PropertyAccessEntity {
    private Long id;
    private String label;

    @Id
    public Long getId() {
      return id;
    }

    @Column(length = 20, nullable = false)
    public String getLabel() {
      return label;
    }
  }
}
