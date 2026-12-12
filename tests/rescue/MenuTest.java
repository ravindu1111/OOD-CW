package rescue;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Scanner;

public final class MenuTest {
    static String run(Path data, String text) {
        var bytes = new ByteArrayOutputStream();
        try (var scanner = new Scanner(text);
             var output = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            Main.run(scanner, output, data);
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }

    private static void expect(String output, String... fragments) {
        int position = 0;
        for (String part : fragments) {
            int found = output.indexOf(part, position);
            if (found < 0) throw new AssertionError("Missing " + part + "\n" + output);
            position = found + part.length();
        }
    }

    public static void main(String[] args) throws IOException {
        Path data = RescueTest.fixture();
        expect(run(data, "bad\n\n 0 \n"), "Invalid option", "Invalid option", "Goodbye.");
        expect(run(data, ""), "Input closed.");
        expect(run(data, "1\n/\n0\n"), "Cancelled.", "Goodbye.");
        expect(run(data, "1\nFish\nBird\nDisplaced\n0\n1\n\nPark, east\nEast\nYes\nLow\nNone\nbad\nperson@example.invalid\n"
                + "2\n5\n5\n4\n5\nT02\n0\n"),
                "Invalid AnimalType", "Must be positive", "A value is required", "Enter an email",
                "Saved incident #5 | Critical (8)", "person@example.invalid", "No slots reserved", "Assigned #5 to T02");
        String teamView = run(data, "7\nT02\n5\nYes\n6\nsummary\n0\n");
        expect(teamView, "#5", "Completed #5", "Report saved", "Goodbye.");
        if (teamView.contains("@")) throw new AssertionError("Contact leaked into team view.");
        expect(run(data, "3\n1\nT04\nRae|Pat\nBird|Mammal\nHandling|FirstAid\nCarrier\nNorth\nYes\n2\nYes\n"
                + "3\n2\nT04\nRae\nBird\nHandling\nNone\nNorth\nNo\n1\nYes\n3\n0\n0\n"),
                "Team saved.", "Team saved.", "T04 [Rae] | Unavailable");
        String report = Files.readString(data.resolve("reports/summary.csv"));
        expect(report, "Pending Assignment total,,,,,,2", "Assigned total,,,,,,1",
                "Completed total,,,,,,2", "Total,,,,,,5");
        if (report.contains("@")) throw new AssertionError("Contact leaked into report.");
        System.out.println("PASS menu recovery, reporting, assignment, restart, completion, export and team edits");
    }
}
