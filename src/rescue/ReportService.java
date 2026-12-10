package rescue;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;

/** Writes the grouped rescue report. Reporter contact details are deliberately never included. */
public final class ReportService {
    /** Publish a complete report only. Existing reports are never overwritten. */
    public void export(List<RescueIncident> cases, Path path) throws IOException {
        Path folder = Files.createDirectories(path.toAbsolutePath().getParent());
        Path temp = Files.createTempFile(folder, "report-", ".tmp");
        try {
            try (var out = Files.newBufferedWriter(temp)) {
                out.write("status,id,type,location,priority,teamId,count");
                out.newLine();
                for (IncidentStatus status : IncidentStatus.values()) {
                    int count = 0;
                    for (var c : cases) {
                        if (c.status() != status) continue;
                        // toRow() has six fields; the trailing comma leaves the "count" column blank on case rows.
                        out.write(c.toRow() + ",");
                        out.newLine();
                        count++;
                    }
                    out.write(Csv.row(status + " total", "", "", "", "", "", count));
                    out.newLine();
                }
                out.write(Csv.row("Total", "", "", "", "", "", cases.size()));
                out.newLine();
            }
            Files.move(temp, path); // no REPLACE_EXISTING: an existing report is never overwritten
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
