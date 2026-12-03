package rescue;

import java.util.Objects;

/** The animals in one observation: category, condition and a positive head count. Has no identity of its own. */
public record AnimalGroup(AnimalType type, Condition condition, int count) {
    public AnimalGroup {
        Objects.requireNonNull(type);
        Objects.requireNonNull(condition);
        if (count < 1) throw new IllegalArgumentException("Animal count must be positive.");
    }
}
