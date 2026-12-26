package io.github.trysac.hibernate_schema_drift;

/** Categories of differences between entity mappings and the database schema. */
public enum DifferenceKind {
  /** An entity table does not exist in the database. */
  MISSING_TABLE(Severity.ERROR),
  /** A mapped column does not exist in the table. */
  MISSING_COLUMN(Severity.ERROR),
  /** A character column has a different length than the entity mapping. */
  LENGTH_MISMATCH(Severity.ERROR),
  /** The database column nullability differs from the entity mapping. */
  NULLABILITY_MISMATCH(Severity.ERROR),
  /** The database column type differs from the entity mapping. */
  TYPE_MISMATCH(Severity.ERROR),
  /** A database column not mapped by any entity is required and has no default. */
  UNMAPPED_REQUIRED_COLUMN(Severity.ERROR),
  /** A database column not mapped by any entity is optional. */
  UNMAPPED_COLUMN(Severity.WARNING);

  private final Severity severity;

  DifferenceKind(Severity severity) {
    this.severity = severity;
  }

  /**
   * Returns the severity of this difference kind.
   *
   * @return the severity
   */
  public Severity getSeverity() {
    return severity;
  }

  /** Severity levels for differences. */
  public enum Severity {
    /** A difference that fails the drift assertion. */
    ERROR,
    /** A difference that is reported but does not fail the drift assertion. */
    WARNING
  }
}
