package io.github.trysac.hibernate_schema_drift;

import java.util.Objects;

/** A single difference between an entity mapping and the database schema. */
public final class Difference {
  private final String table;
  private final String column; // nullable
  private final DifferenceKind kind;
  private final String message;

  /**
   * Creates a new difference.
   *
   * @param table the table name, never null
   * @param column the column name, may be null for table-level differences
   * @param kind the kind of difference
   * @param message a human-readable description
   */
  public Difference(String table, String column, DifferenceKind kind, String message) {
    this.table = Objects.requireNonNull(table, "table");
    this.column = column;
    this.kind = Objects.requireNonNull(kind, "kind");
    this.message = Objects.requireNonNull(message, "message");
  }

  /**
   * Returns the table name.
   *
   * @return the table name
   */
  public String getTable() {
    return table;
  }

  /**
   * Returns the column name, or {@code null} for a table-level difference.
   *
   * @return the column name, or {@code null}
   */
  public String getColumn() {
    return column;
  }

  /**
   * Returns the kind of difference.
   *
   * @return the kind of difference
   */
  public DifferenceKind getKind() {
    return kind;
  }

  /**
   * Returns the human-readable message.
   *
   * @return the message
   */
  public String getMessage() {
    return message;
  }

  /**
   * Compares this difference with another object.
   *
   * @param o the other object
   * @return whether the two objects are equal
   */
  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof Difference difference)) return false;
    return table.equals(difference.table)
        && Objects.equals(column, difference.column)
        && kind == difference.kind
        && message.equals(difference.message);
  }

  /**
   * Returns a hash code for this difference.
   *
   * @return the hash code
   */
  @Override
  public int hashCode() {
    return Objects.hash(table, column, kind, message);
  }

  /**
   * Returns the message as the string representation.
   *
   * @return the message
   */
  @Override
  public String toString() {
    return message;
  }
}
