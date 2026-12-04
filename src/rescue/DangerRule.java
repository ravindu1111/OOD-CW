package rescue;

/** Immediate danger adds 8 points, which alone guarantees the Critical band. */
public final class DangerRule extends PriorityRule {
    @Override public int points(ReportInput input) {
        return input.danger() ? 8 : 0;
    }
}
