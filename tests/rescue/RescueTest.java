package rescue;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class RescueTest {
    static Path fixture() throws IOException {
        Path dir = Files.createTempDirectory("wildlife-test-");
        for (String name : List.of("incidents.csv", "teams.csv"))
            Files.copy(Path.of("data", name), dir.resolve(name));
        return dir;
    }

    interface Action { void run() throws Exception; }

    private static void rejects(Class<? extends Exception> type, Action action) throws Exception {
        try { action.run(); }
        catch (Exception e) {
            if (type.isInstance(e)) return;
            throw e;
        }
        throw new AssertionError("Expected " + type.getSimpleName());
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError();
    }

    static IncidentManager open(Path dir) throws IOException {
        return new IncidentManager(new CsvStore(dir));
    }

    static ReportInput input(Condition condition, boolean danger, int count, Risk risk) {
        return new ReportInput(new AnimalGroup(AnimalType.Bird, condition, count),
                "Park, \"Gate 2\"", Zone.East, danger, risk, Set.of(), "guest@example.invalid");
    }

    static void priority() throws Exception {
        int[] expected = {0,2,3,5,6,7,8,8,17};
        var samples = List.of(input(Condition.Displaced,false,1,Risk.Low),
                input(Condition.Trapped,false,1,Risk.Low), input(Condition.Injured,false,1,Risk.Low),
                input(Condition.Injured,false,1,Risk.Medium), input(Condition.Injured,false,2,Risk.Medium),
                input(Condition.Injured,false,5,Risk.Medium), input(Condition.Displaced,true,1,Risk.Low),
                input(Condition.Trapped,false,5,Risk.High), input(Condition.Injured,true,5,Risk.High));
        var calculator = new PriorityCalculator();
        for (int i = 0; i < expected.length; i++) {
            int score = calculator.score(samples.get(i));
            check(score == expected[i]);
            check(PriorityCalculator.band(score).ordinal() == Math.min(i / 2, 3));
        }
        check(calculator.score(input(Condition.Abandoned,false,4,Risk.Low)) == 2);
        rejects(IllegalArgumentException.class, () -> PriorityCalculator.band(18));
        rejects(IllegalArgumentException.class, () -> input(Condition.Trapped,true,0,Risk.High));
        System.out.println("PASS priority boundaries, danger, counts and invalid scores");
    }

    static void lifeCycle() throws Exception {
        Path dir = fixture();
        var m = open(dir);
        check(m.list(null).get(0).id() == 2);
        var s = m.snapshot();
        var candidates = m.matcher().findSuitableTeams(s.require(1), s);
        check(candidates.stream().map(RescueTeam::id).toList().equals(List.of("T01","T02")));
        rejects(IllegalArgumentException.class, () -> m.assign(2,"T02"));
        rejects(IllegalArgumentException.class, () -> m.assign(2,"T03"));
        rejects(IllegalArgumentException.class, () -> m.complete(1,"T01"));
        rejects(IllegalArgumentException.class, () -> m.complete(3,"T02"));
        var registry = new TeamRegistry(m);
        rejects(IllegalArgumentException.class, () -> registry.save(s.teams().get("T01"),false));
        m.assign(2,"T01");
        check(open(dir).snapshot().load("T01") == 2);
        rejects(IllegalArgumentException.class, () -> m.assign(2,"T01"));
        check(m.matcher().findSuitableTeams(m.snapshot().require(1), m.snapshot()).size() == 1);
        m.complete(2,"T01");
        rejects(IllegalArgumentException.class, () -> m.complete(2,"T01"));
        check(open(dir).snapshot().load("T01") == 1);
        var c = m.report(input(Condition.Displaced,true,1,Risk.High));
        var restarted = open(dir);
        check(c.id() == 5 && restarted.snapshot().require(5).equals(c));
        check(restarted.report(c.input()).id() == 6);
        check(restarted.list(null).get(0).id() == 2);
        System.out.println("PASS ranking, rejection, workload, completion, quoted CSV, ID continuity and ties");
    }

    static void files() throws Exception {
        for (String bad : List.of("duplicate", "fish", "quote", "score", "link", "blank", "band")) {
            Path dir = fixture();
            var file = dir.resolve("incidents.csv");
            var lines = Files.readAllLines(file);
            String row = lines.get(1);
            switch (bad) {
                case "duplicate" -> lines.add(row);
                case "fish" -> lines.set(1,row.replace("Bird","Fish"));
                case "quote" -> lines.set(1,row + "\"broken");
                case "score" -> lines.set(1,row.replace(",0,Low",",8,Low"));
                case "link" -> lines.set(3,lines.get(3).replace("T01","T99"));
                case "blank" -> lines.set(1,row.replace("\"Park, east gate\"",""));
                case "band" -> lines.set(1,row.replace(",0,Low",",0,High"));
            }
            Files.write(file,lines);
            rejects(IOException.class, () -> open(dir));
            check(MenuTest.run(dir,"").contains("incidents.csv:"));
        }
        Path dir = fixture();
        var m = open(dir);
        m.assign(2,"T01");
        Files.createDirectory(dir.resolve("runtime/B"));
        Files.createDirectory(dir.resolve("runtime/B/incidents.csv"));
        rejects(IOException.class, () -> m.complete(2,"T01"));
        check(m.snapshot().equals(open(dir).snapshot()) && m.snapshot().load("T01") == 2);
        Path empty = Files.createTempDirectory("empty-rescue-");
        rejects(IOException.class, () -> open(empty));
        Path output = empty.resolve("empty.csv");
        new ReportService().export(List.of(), output);
        rejects(IOException.class, () -> new ReportService().export(m.list(null), output));
        check(Files.readString(output).contains("Total,,,,,,0"));
        System.out.println("PASS malformed/duplicate/missing data, failed-save rollback and safe report export");
    }

    static void race() throws Exception {
        Path dir = fixture();
        var m = open(dir);
        var registry = new TeamRegistry(m);
        var t = m.snapshot().teams().get("T02");
        registry.save(new RescueTeam(t.id(), t.members(), t.categories(), t.skills(),
                t.gear(), t.zone(), false, t.capacity()),true);
        var result = m.matcher().searchPending(m.snapshot());
        check(new ArrayList<>(result.keySet()).equals(List.of(2L,1L)));
        check(result.values().stream().allMatch(v -> v.size() == 1 && v.get(0).id().equals("T01")));
        var gate = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (long id : result.keySet()) {
                futures.add(pool.submit(() -> {
                    gate.await(5,TimeUnit.SECONDS);
                    try { m.assign(id,"T01"); return true; }
                    catch (IllegalArgumentException rejected) { return false; }
                }));
            }
            check(futures.get(0).get() != futures.get(1).get());
        } finally { pool.shutdownNow(); }
        var saved = open(dir).snapshot();
        check(saved.load("T01") == 2);
        var remaining = saved.ordered().stream().filter(c -> c.status() == IncidentStatus.Pending).toList();
        check(remaining.size() == 1 && m.matcher().findSuitableTeams(remaining.get(0),saved).isEmpty());
        long winner = saved.require(1).status() == IncidentStatus.Assigned ? 1 : 2;
        m.complete(winner, "T01");
        m.assign(remaining.get(0).id(), "T01");
        check(open(dir).snapshot().load("T01") == 2);
        System.out.println("PASS concurrent final slot, no match, retry and reload");
    }

    public static void main(String[] args) throws Exception {
        priority();
        lifeCycle();
        files();
        race();
    }
}
