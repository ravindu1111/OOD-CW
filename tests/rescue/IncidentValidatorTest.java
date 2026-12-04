package rescue;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IncidentValidatorTest {
    private static ReportInput with(String location, String contact) {
        return new ReportInput(new AnimalGroup(AnimalType.Bird, Condition.Trapped, 1),
                location, Zone.East, false, Risk.Low, Set.of(), contact);
    }

    @ParameterizedTest
    @ValueSource(strings = {"person@example.invalid", "077 123 4567", "+94771234567"})
    void acceptsEmailAndPhone(String contact) {
        assertDoesNotThrow(() -> IncidentValidator.validate(with("Roof", contact)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bad", "123456", "a@b"})
    void rejectsBadContact(String contact) {
        assertThrows(IllegalArgumentException.class, () -> IncidentValidator.validate(with("Roof", contact)));
    }

    @Test
    void rejectsMissingLocation() {
        assertThrows(IllegalArgumentException.class,
                () -> IncidentValidator.validate(with("   ", "person@example.invalid")));
    }

    @Test
    void rejectsZeroAnimals() {
        assertThrows(IllegalArgumentException.class,
                () -> new AnimalGroup(AnimalType.Bird, Condition.Injured, 0));
    }
}
