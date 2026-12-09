package rescue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvStoreTest {
    @TempDir Path folder;

    private IOException loadFails() {
        return assertThrows(IOException.class, () -> new CsvStore(folder).load());
    }

    @Test
    void loadsTheSampleFiles() throws IOException {
        var snapshot = new CsvStore(Fixtures.copyData(folder)).load();
        assertEquals(3, snapshot.teams().size());
        assertEquals(4, snapshot.incidents().size());
        assertEquals("Park, east gate", snapshot.require(1).input().location());
    }

    @Test
    void reportsFileAndRowForAMalformedLine() throws IOException {
        Fixtures.copyData(folder);
        Files.writeString(folder.resolve("teams.csv"), "T09,too,few\n", StandardOpenOption.APPEND);
        assertTrue(loadFails().getMessage().contains("teams.csv:5"));
    }

    @Test
    void refusesDuplicateIncidentIds() throws IOException {
        Fixtures.copyData(folder);
        Path file = folder.resolve("incidents.csv");
        String first = Files.readAllLines(file).get(1);
        Files.writeString(file, first + "\n", StandardOpenOption.APPEND);
        assertTrue(loadFails().getMessage().contains("Duplicate incident ID"));
    }

    @Test
    void refusesAMissingFile() throws IOException {
        Fixtures.copyData(folder);
        Files.delete(folder.resolve("incidents.csv"));
        loadFails();
    }
}
