package rescue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/** Shared test data: a private copy of the sample CSV files and a short report builder. */
final class Fixtures {
    private Fixtures() { }

    static Path copyData(Path folder) throws IOException {
        for (String name : new String[] {"teams.csv", "incidents.csv"})
            Files.copy(Path.of("data", name), folder.resolve(name));
        return folder;
    }

    static IncidentManager open(Path folder) throws IOException {
        return new IncidentManager(new CsvStore(folder));
    }

    static ReportInput report(Condition condition, int count, boolean danger, Risk risk) {
        return new ReportInput(new AnimalGroup(AnimalType.Bird, condition, count),
                "Town park", Zone.East, danger, risk, Set.of(), "guest@example.invalid");
    }
}
