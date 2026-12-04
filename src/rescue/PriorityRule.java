package rescue;

/**
 * Abstraction for one scoring factor. Subclasses supply points(); PriorityCalculator calls the
 * same method on each rule (runtime polymorphism) and sums the results.
 */
public abstract class PriorityRule {
    public abstract int points(ReportInput input);
}
