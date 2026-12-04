package rescue;

/** Group size: 1 animal 0, 2-4 animals 1, 5 or more 2. */
public final class CountRule extends PriorityRule {
    @Override public int points(ReportInput input) {
        return input.animals().count() >= 5 ? 2 : input.animals().count() >= 2 ? 1 : 0;
    }
}
