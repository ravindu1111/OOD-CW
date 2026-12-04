package rescue;

/** Points for the animal condition: Injured 3, Trapped 2, Abandoned 1, Displaced 0. */
public final class ConditionRule extends PriorityRule {
    @Override public int points(ReportInput input) {
        return switch (input.animals().condition()) {
            case Injured -> 3;
            case Trapped -> 2;
            case Abandoned -> 1;
            case Displaced -> 0;
        };
    }
}
