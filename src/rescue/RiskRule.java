package rescue;

/** Environmental risk of the location: Low 0, Medium 2, High 4. */
public final class RiskRule extends PriorityRule {
    @Override public int points(ReportInput input) {
        return switch (input.risk()) {
            case Low -> 0;
            case Medium -> 2;
            case High -> 4;
        };
    }
}
