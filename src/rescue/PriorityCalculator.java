package rescue;

import java.util.List;

/** Sums the four rules and maps the total to a band: Low 0-2, Medium 3-5, High 6-7, Critical 8-17. */
public final class PriorityCalculator {
    private final List<PriorityRule> rules = List.of(
            new ConditionRule(), new DangerRule(), new CountRule(), new RiskRule());

    public int score(ReportInput input) {
        int total = 0;
        for (PriorityRule rule : rules) total += rule.points(input);
        return total;
    }

    public static Priority band(int score) {
        if (score < 0 || score > 17) throw new IllegalArgumentException("Invalid score.");
        if (score >= 8) return Priority.Critical;
        if (score >= 6) return Priority.High;
        if (score >= 3) return Priority.Medium;
        return Priority.Low;
    }
}
