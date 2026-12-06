package rescue;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import static java.nio.file.StandardCopyOption.*;

/**
 * CSV persistence for incidents and teams. Each save writes a complete pair of files into the
 * inactive slot (A or B) and then switches the CURRENT pointer, so a failed write leaves the
 * previous valid pair untouched. Load validates both files together and reports file and row.
 */
public final class CsvStore {
    private static final String TEAMS = "teamId,members,categories,skills,equipment,zone,status,capacity";
    private static final String CASES = "id,type,condition,location,zone,count,danger,risk,equipment,contact,score,priority,status,teamId";
    private final Path data;
    private final Path runtime;
    private final Path pointer;
    private String active;

    public CsvStore(Path data) {
        this.data = data;
        runtime = data.resolve("runtime");
        pointer = runtime.resolve("CURRENT");
    }

    private void read(Path file, String header, Consumer<List<String>> accept) throws IOException {
        try (var reader = Files.newBufferedReader(file)) {
            if (!header.equals(reader.readLine())) throw new IOException(file + ":1 invalid header.");
            int width = header.split(",").length;
            int line = 1;
            String row;
            while ((row = reader.readLine()) != null) {
                line++;
                try {
                    var fields = Csv.parse(row);
                    if (fields.size() != width) throw new IllegalArgumentException("Expected " + width + " fields.");
                    accept.accept(fields);
                } catch (IllegalArgumentException ex) {
                    throw new IOException(file + ":" + line + " " + ex.getMessage(), ex);
                }
            }
        }
    }

    public Snapshot load() throws IOException {
        active = null;
        String slot = Files.notExists(runtime) ? "" : Files.readString(pointer).strip();
        if (!slot.equals("A") && !slot.equals("B") && !(slot.isEmpty() && Files.notExists(runtime)))
            throw new IOException("Invalid runtime/CURRENT. Check the saved data.");
        Path dir = slot.isEmpty() ? data : runtime.resolve(slot);
        var teams = new LinkedHashMap<String, RescueTeam>();
        var statuses = new HashMap<String, TeamStatus>();
        var cases = new TreeMap<Long, RescueIncident>();
        read(dir.resolve("teams.csv"), TEAMS, fields -> {
            var team = Csv.team(fields);
            if (teams.putIfAbsent(team.id(), team) != null) throw new IllegalArgumentException("Duplicate team ID.");
            statuses.put(team.id(), Csv.choice(TeamStatus.class, fields.get(6)));
        });
        read(dir.resolve("incidents.csv"), CASES, fields -> {
            var c = Csv.incident(fields);
            if (!c.teamId().isEmpty() && !teams.containsKey(c.teamId()))
                throw new IllegalArgumentException("Unknown team ID.");
            if (c.status() == IncidentStatus.Assigned && !teams.get(c.teamId()).supports(c))
                throw new IllegalArgumentException("Assigned team lacks required category, skills or equipment.");
            if (cases.putIfAbsent(c.id(), c) != null) throw new IllegalArgumentException("Duplicate incident ID.");
        });
        Snapshot snapshot = new Snapshot(cases, teams);
        int teamRow = 1;
        for (var team : teams.values()) {
            int load = snapshot.load(team.id());
            String source = dir.resolve("teams.csv") + ":" + (++teamRow) + " " + team.id();
            if (load > team.capacity()) throw new IOException(source + " capacity below workload.");
            if (team.status(load) != statuses.get(team.id()))
                throw new IOException(source + " status disagrees with workload.");
        }
        active = slot;
        return snapshot;
    }

    public void validate(Snapshot s) throws IOException {
        for (var c : s.incidents().values()) {
            if (!c.teamId().isEmpty() && !s.teams().containsKey(c.teamId()))
                throw new IOException("Unknown team for incident " + c.id());
            if (c.status() == IncidentStatus.Assigned && !s.teams().get(c.teamId()).supports(c))
                throw new IOException("Incompatible team for incident " + c.id());
        }
        for (var t : s.teams().values())
            if (s.load(t.id()) > t.capacity()) throw new IOException("Capacity exceeded for " + t.id());
    }

    // Write the inactive pair first. Switching one pointer commits both CSV files together.
    public void save(Snapshot s) throws IOException {
        if (active == null) throw new IOException("Load data before saving.");
        validate(s);
        String next = active.equals("A") ? "B" : "A";
        Path root = active.isEmpty() ? Files.createTempDirectory(data, "initial-") : runtime;
        Path dir = Files.createDirectories(root.resolve(next));
        try (var writer = Files.newBufferedWriter(dir.resolve("teams.csv"))) {
            writer.write(TEAMS);
            writer.newLine();
            for (var t : new TreeMap<>(s.teams()).values()) {
                writer.write(Csv.encode(t, s.load(t.id())));
                writer.newLine();
            }
        }
        try (var writer = Files.newBufferedWriter(dir.resolve("incidents.csv"))) {
            writer.write(CASES);
            writer.newLine();
            for (var c : new TreeMap<>(s.incidents()).values()) {
                writer.write(Csv.encode(c));
                writer.newLine();
            }
        }
        if (active.isEmpty()) {
            Files.writeString(root.resolve("CURRENT"), next);
            publish(root, runtime, ATOMIC_MOVE);
        } else {
            Path temp = Files.writeString(root.resolve("NEXT"), next);
            publish(temp, pointer, ATOMIC_MOVE, REPLACE_EXISTING);
        }
        active = next;
    }

    // A newly closed file or directory can remain briefly locked on Windows.
    // Keep the atomic move and cap the total retry delay at 310 ms.
    private static void publish(Path from, Path to, CopyOption... options) throws IOException {
        for (int attempt = 0; ; attempt++) {
            try {
                Files.move(from, to, options);
                return;
            } catch (AccessDeniedException e) {
                if (attempt == 5) throw e;
                try {
                    Thread.sleep(10L << attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("Save interrupted before publication.");
                }
            }
        }
    }
}
