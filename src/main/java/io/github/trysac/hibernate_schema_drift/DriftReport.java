package io.github.trysac.hibernate_schema_drift;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Collects schema drift differences and allows asserting that there is no drift. */
public final class DriftReport {
  private final List<Difference> differences = new ArrayList<>();

  /** Creates an empty drift report. */
  public DriftReport() {}

  void add(Difference difference) {
    differences.add(difference);
  }

  /**
   * Returns an unmodifiable view of the recorded differences.
   *
   * @return an unmodifiable view of the recorded differences
   */
  public List<Difference> getDifferences() {
    return Collections.unmodifiableList(differences);
  }

  /**
   * Throws an {@link AssertionError} if any error-level differences exist, sorted by table name
   * (case-insensitive) and column name (case-insensitive, nulls first). Warning-level differences
   * do not cause an exception.
   *
   * @throws AssertionError if drift is detected
   */
  public void assertNoDrift() {
    List<Difference> errors =
        differences.stream()
            .filter(d -> d.getKind().getSeverity() == DifferenceKind.Severity.ERROR)
            .sorted(
                Comparator.comparing(Difference::getTable, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(
                        d -> d.getColumn() == null ? "" : d.getColumn(),
                        String.CASE_INSENSITIVE_ORDER))
            .toList();
    if (!errors.isEmpty()) {
      StringBuilder sb = new StringBuilder("Schema drift detected:\n");
      for (Difference error : errors) {
        sb.append(error.getMessage()).append('\n');
      }
      throw new AssertionError(sb.toString().stripTrailing());
    }
  }
}
