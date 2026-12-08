package rescue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PriorityCalculatorTest {
    private final PriorityCalculator calculator = new PriorityCalculator();

    @DisplayName("Condition, count, danger and risk add up to the score and band")
    @ParameterizedTest
    @CsvSource({
            "Displaced, 1, false, Low,    0,  Low",
            "Abandoned, 4, false, Low,    2,  Low",
            "Injured,   1, false, Low,    3,  Medium",
            "Injured,   5, false, Low,    5,  Medium",
            "Injured,   2, false, Medium, 6,  High",
            "Injured,   1, false, High,   7,  High",
            "Displaced, 1, true,  Low,    8,  Critical",
            "Injured,   5, true,  High,   17, Critical"})
    void scoresAndBands(Condition condition, int count, boolean danger, Risk risk, int score, Priority band) {
        assertEquals(score, calculator.score(Fixtures.report(condition, count, danger, risk)));
        assertEquals(band, PriorityCalculator.band(score));
    }

    @DisplayName("Impossible scores are rejected")
    @ParameterizedTest
    @ValueSource(ints = {-1, 18})
    void rejectsScoreOutsideRange(int score) {
        assertThrows(IllegalArgumentException.class, () -> PriorityCalculator.band(score));
    }
}
