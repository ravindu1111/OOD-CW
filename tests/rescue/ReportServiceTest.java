package rescue;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportServiceTest {
    @TempDir Path folder;

    @Test
    void groupsByStatusHidesContactsAndNeverOverwrites() throws IOException {
        var cases = Fixtures.open(Fixtures.copyData(folder)).list(null);
        Path report = folder.resolve("reports").resolve("summary.csv");
        new ReportService().export(cases, report);
        String text = Files.readString(report);
        assertTrue(text.contains("Pending Assignment total,,,,,,2"));
        assertTrue(text.contains("Total,,,,,,4"));
        assertFalse(text.contains("@"));
        assertThrows(IOException.class, () -> new ReportService().export(cases, report));
    }
}
