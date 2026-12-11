package rescue;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;

/**
 * Console user interface. It only reads input, calls the domain classes and prints results; all
 * rules live elsewhere. "/" cancels the current prompt sequence and 0 exits.
 */
public final class Main {
    private final Scanner in;
    private final PrintStream out;
    private final IncidentManager manager;
    private final Path data;

    private Main(Scanner in, PrintStream out, Path data) throws IOException {
        this.in = in;
        this.out = out;
        this.data = data;
        manager = new IncidentManager(new CsvStore(data));
    }

    public static void main(String[] args) {
        run(new Scanner(System.in), System.out, args.length == 0 ? Path.of("data") : Path.of(args[0]));
    }

    static void run(Scanner input, PrintStream output, Path data) {
        output.println("Urban Wildlife Rescue Coordination System");
        try {
            new Main(input, output, data).menu();
        } catch (IOException e) {
            output.println("Startup blocked. Check the CSV files and restart. " + e.getMessage());
        } catch (NoSuchElementException e) {
            output.println("Input closed.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            output.println("Search interrupted. No assignments changed.");
        }
    }

    private void menu() throws InterruptedException {
        while (true) {
            out.println("""

                    Reporter      1 Report incident (public or staff)
                    Coordinator   2 View incidents     3 Manage teams
                                  4 Find / assign      5 Search all pending
                                  6 Export report
                    Rescue team   7 View / complete assigned rescue
                    0 Exit        / Cancel current operation""");
            out.print("Choose an option: ");
            try {
                switch (in.nextLine().strip()) {
                    case "1" -> report();
                    case "2" -> view();
                    case "3" -> teams();
                    case "4" -> assign();
                    case "5" -> batch();
                    case "6" -> export();
                    case "7" -> complete();
                    case "0" -> { out.println("Goodbye."); return; }
                    default -> out.println("Invalid option. Choose 0 to 7.");
                }
            } catch (IllegalArgumentException | IllegalStateException ex) {
                out.println(ex.getMessage());
            } catch (IOException ex) {
                out.println("File operation failed. No change committed. Check path and permissions: " + ex);
            }
        }
    }

    /** Prompts until a non-blank answer is given; "/" throws to cancel the whole operation. */
    private String ask(String prompt) {
        while (true) {
            out.print(prompt + ": ");
            String answer = in.nextLine().strip();
            if (answer.equals("/")) throw new IllegalArgumentException("Cancelled.");
            if (!answer.isEmpty()) return answer;
            out.println("A value is required.");
        }
    }

    /** Re-prompts with the validation message until the parser accepts the answer. */
    private <T> T read(String prompt, Function<String,T> parse) {
        while (true) {
            String text = ask(prompt);
            try {
                return parse.apply(text);
            } catch (NumberFormatException ex) {
                out.println("Enter a valid whole number.");
            } catch (IllegalArgumentException ex) {
                out.println(ex.getMessage());
            }
        }
    }

    private int positive(String label) {
        return read(label, s -> {
            int n = Integer.parseInt(s);
            if (n < 1) throw new IllegalArgumentException("Must be positive.");
            return n;
        });
    }

    private <E extends Enum<E>> E choose(Class<E> type) {
        return read(type.getSimpleName() + " " + Arrays.toString(type.getEnumConstants()),
                s -> Csv.choice(type, s));
    }

    private <E extends Enum<E>> Set<E> multiple(Class<E> type) {
        return read(type.getSimpleName() + " " + Arrays.toString(type.getEnumConstants())
                + " (separate with |" + (type == Equipment.class ? " or enter None" : "") + ")",
                s -> Csv.set(type, s));
    }

    private void report() throws IOException {
        var group = new AnimalGroup(choose(AnimalType.class), choose(Condition.class), positive("Animal count"));
        String location = ask("Approximate location");
        Zone zone = choose(Zone.class);
        boolean danger = read("Immediate danger (Yes/No)", Csv::yes);
        Risk risk = choose(Risk.class);
        var gear = multiple(Equipment.class);
        ReportInput input = read("Reporter email or phone", contact -> {
            var details = new ReportInput(group, location, zone, danger, risk, gear, contact);
            IncidentValidator.validate(details);
            return details;
        });
        var c = manager.report(input);
        out.printf("Saved incident #%d | %s (%d) | %s%n", c.id(), c.priority(), c.score(), c.status());
    }

    private void show(RescueIncident c) {
        var i = c.input();
        out.printf("#%d | %s (%d) | %s %s | %d %s, %s | %s, %s | danger %s | risk %s | gear %s%n",
                c.id(), c.priority(), c.score(), c.status(), c.teamId(), i.animals().count(),
                i.animals().type(), i.animals().condition(), i.location(), i.zone(), i.danger(),
                i.risk(), Csv.join(i.equipment()));
    }

    private void view() {
        var cases = manager.list(null);
        for (var status : IncidentStatus.values()) {
            out.println(status);
            var group = cases.stream().filter(c -> c.status() == status).toList();
            if (group.isEmpty()) out.println("No incidents.");
            group.forEach(this::show);
        }
        if (!cases.isEmpty()) {
            long id = read("Incident ID for contact or 0 to return", Long::parseLong);
            if (id != 0) out.println("Reporter: " + manager.snapshot().require(id).input().contact());
        }
    }

    private String teamId() { return ask("Team ID").toUpperCase(Locale.ROOT); }

    private void teams() throws IOException {
        var s = manager.snapshot();
        for (var t : new TreeMap<>(s.teams()).values()) {
            out.printf("%s %s | %s | %d/%d | %s | %s | %s | %s%n", t.id(), t.members(),
                    t.status(s.load(t.id())), s.load(t.id()), t.capacity(), t.zone(),
                    t.categories(), t.skills(), t.gear());
        }
        String action = ask("1 Register, 2 Replace profile, 0 Return");
        if (action.equals("0")) return;
        if (!Set.of("1","2").contains(action)) throw new IllegalArgumentException("Invalid action.");
        boolean edit = action.equals("2");
        String id = teamId();
        if (edit != s.teams().containsKey(id))
            throw new IllegalArgumentException(edit ? "Unknown team ID." : "Duplicate team ID.");
        var team = new RescueTeam(id, List.of(ask("Members separated by |").split("\\|", -1)),
                multiple(AnimalType.class), multiple(Skill.class), multiple(Equipment.class),
                choose(Zone.class), read("Enabled for new rescues (Yes/No)", Csv::yes),
                positive("Maximum simultaneous rescues"));
        if (read("Save " + team + " (Yes/No)", Csv::yes)) {
            new TeamRegistry(manager).save(team, edit);
            out.println("Team saved.");
        }
    }

    private void candidates(RescueIncident c, Snapshot s, List<RescueTeam> teams) {
        show(c);
        out.println("Required skills: " + c.input().requiredSkills());
        if (teams.isEmpty()) out.println("No suitable team. Pending Assignment. Retry later.");
        for (var t : teams)
            out.printf("%s | %s (%s) | %d/%d active | %s | skills %s | gear %s%n",
                    t.id(), t.zone(), t.zone() == c.input().zone() ? "local" : "other zone",
                    s.load(t.id()), t.capacity(), t.categories(), t.skills(), t.gear());
    }

    private void assign() throws IOException {
        var s = manager.snapshot();
        var pending = s.ordered().stream().filter(c -> c.status() == IncidentStatus.Pending).toList();
        if (pending.isEmpty()) { out.println("No pending incidents."); return; }
        pending.forEach(this::show);
        var c = s.require(read("Pending incident ID", Long::parseLong));
        var options = manager.matcher().findSuitableTeams(c, s);
        candidates(c, s, options);
        if (options.isEmpty()) return;
        out.println("Enter a listed team ID to confirm assignment, or / to return.");
        String id = teamId();
        manager.assign(c.id(), id);
        out.println("Assigned #" + c.id() + " to " + id);
    }

    private void batch() throws InterruptedException {
        var s = manager.snapshot();
        var results = manager.matcher().searchPending(s);
        if (results.isEmpty()) out.println("No pending incidents.");
        results.forEach((id, teams) -> candidates(s.require(id), s, teams));
        out.println("No slots reserved. Use option 4 to assign.");
    }

    private void complete() throws IOException {
        String team = teamId();
        if (!manager.snapshot().teams().containsKey(team)) throw new IllegalArgumentException("Unknown team ID.");
        var cases = manager.list(team);
        if (cases.isEmpty()) { out.println("No active assignments."); return; }
        cases.forEach(this::show);
        long id = read("Incident ID to complete or 0 to return", Long::parseLong);
        if (id == 0) return;
        if (read("Confirm completion (Yes/No)", Csv::yes)) {
            manager.complete(id, team);
            out.println("Completed #" + id);
        }
    }

    private void export() throws IOException {
        String name = ask("New report name (letters, digits, _ or -)");
        if (!name.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Invalid report name.");
        Path path = data.resolve("reports").resolve(name + ".csv");
        new ReportService().export(manager.list(null), path);
        out.println("Report saved: " + path.toAbsolutePath());
    }
}
