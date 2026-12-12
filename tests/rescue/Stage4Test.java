package rescue;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.*;

/** Executable test matrix. Each check compares an independently specified expectation
 * with a measured value. All mutations use disposable copies of the seed files. */
public final class Stage4Test {
    private static int total, failures;
    private static String group;
    private static int sequence;
    private static Path dir;
    private static IncidentManager manager;

    interface Probe { Object run() throws Exception; }
    interface Change { void run() throws Exception; }

    static void start(String name) throws IOException {
        group = name;
        sequence = 0;
        fresh();
    }

    static void fresh() throws IOException {
        dir = RescueTest.fixture();
        manager = RescueTest.open(dir);
    }

    static void test(String requirement, String action, Object expected, Probe probe) {
        String id = group + "-" + String.format("%02d", ++sequence);
        total++;
        String actual;
        try {
            actual = String.valueOf(probe.run());
        } catch (Exception e) {
            actual = e.toString();
        }
        boolean passed = String.valueOf(expected).equals(actual);
        if (!passed) failures++;
        System.out.printf("| %s | %s | %s | %s | %s | %s |%n", id, requirement, action,
                expected, actual.replace("|","/").replace("\n"," "), passed ? "Pass" : "FAIL");
    }

    static String rejected(Change change) throws Exception {
        return rejected(IllegalArgumentException.class, change);
    }

    static String rejected(Class<? extends Exception> reason, Change change) throws Exception {
        Snapshot before = manager.snapshot();
        try {
            change.run();
            return "accepted";
        } catch (IllegalArgumentException | IOException e) {
            if (!reason.isInstance(e)) throw e;
            return before.equals(manager.snapshot()) && before.equals(RescueTest.open(dir).snapshot())
                    ? "rejected, unchanged" : "state changed";
        }
    }

    static void intake() throws Exception {
        start("T01");
        String valid = "1\nBird\nTrapped\n1\nTower, north\nEast\nYes\nMedium\nClimbingKit\ncaller@example.invalid\n";
        for (String role : List.of("Public", "Staff")) {
            int id = role.equals("Public") ? 5 : 6;
            test("R01", role + " via shared intake, trapped bird at Tower, north", "saved #" + id, () -> {
                String out = MenuTest.run(dir, valid + "0\n");
                var c = RescueTest.open(dir).snapshot().require(id);
                var expected = new ReportInput(new AnimalGroup(AnimalType.Bird, Condition.Trapped, 1),
                        "Tower, north", Zone.East, true, Risk.Medium, Set.of(Equipment.ClimbingKit),
                        "caller@example.invalid");
                return c.input().equals(expected) && out.contains("Saved incident #" + id)
                        ? "saved #" + c.id() : "field mismatch";
            });
        }
        String[][] invalid = {
            {"Bird","Fish","Invalid AnimalType"}, {"Trapped","Ill","Invalid Condition"},
            {"1","0","Must be positive"}, {"Tower, north","","A value is required"},
            {"East","Outside","Invalid Zone"}, {"Yes","Maybe","Enter Yes or No"},
            {"Medium","Severe","Invalid Risk"}, {"ClimbingKit","Rope","Invalid Equipment"},
            {"caller@example.invalid","","A value is required"}, {"caller@example.invalid","x","Enter an email"}
        };
        for (String[] f : invalid) {
            String part = f[0].split("\n")[0];
            String bad = f[1].split("\n")[0];
            test("R02", "Replace " + part + " with " + (bad.isEmpty() ? "blank" : bad) + ", cancel",
                    "prompt, 6 cases", () -> {
                int offset = valid.indexOf("\n" + f[0] + "\n");
                if (offset < 0) throw new AssertionError("Missing input field " + part);
                String input = valid.substring(0, offset + 1) + bad + "\n/\n0\n";
                String out = MenuTest.run(dir,input);
                return (out.contains(f[2]) && out.contains("Cancelled.") ? "prompt" : "missing prompt")
                        + ", " + RescueTest.open(dir).list(null).size() + " cases";
            });
        }
    }

    static void priority() throws Exception {
        start("T02");
        // Hand-set weights use enum order from the model, not the production rule classes.
        int[] conditions = {3,2,1,0}, counts = {1,2,4,5}, sizes = {0,1,1,2};
        int[] risks = {0,2,4};
        Set<Integer> seen = new TreeSet<>();
        for (Condition c : Condition.values()) {
            test("R05", c + " x 3 risks x 4 counts x 2 danger values", "24 correct", () -> {
                int ok = 0;
                for (Risk risk : Risk.values()) for (int i=0; i<4; i++) for (int d=0; d<2; d++) {
                    int expected = conditions[c.ordinal()] + risks[risk.ordinal()] + sizes[i] + d*8;
                    int actual = new PriorityCalculator().score(RescueTest.input(c,d==1,counts[i],risk));
                    if (expected == actual) ok++;
                    seen.add(actual);
                }
                return ok + " correct";
            });
        }
        test("R05", "Distinct reachable scores", 18, seen::size);
        String[] bands = "Low Low Low Medium Medium Medium High High Critical Critical Critical Critical Critical Critical Critical Critical Critical Critical".split(" ");
        for (int i=0; i<bands.length; i++) {
            int score = i;
            test("R05", "Score " + i, bands[i], () -> PriorityCalculator.band(score));
        }
        test("R06", "Two score-12 cases plus Low", "[2, 5, 1]", () -> {
            manager.report(RescueTest.input(Condition.Trapped,true,1,Risk.Medium));
            return manager.list(null).stream().filter(c -> c.status()==IncidentStatus.Pending)
                    .map(RescueIncident::id).toList();
        });
        test("R06", "T01 view after another team receives case 1", "[3]", () -> {
            manager.assign(1,"T02");
            return manager.list("T01").stream().map(RescueIncident::id).toList();
        });
    }

    static RescueTeam profile(String id, String animals, String skills, String gear,
                              String zone, boolean on, int capacity) {
        return new RescueTeam(id, List.of("Lee"), Csv.set(AnimalType.class,animals),
                Csv.set(Skill.class,skills), Csv.set(Equipment.class,gear), Zone.valueOf(zone), on, capacity);
    }

    static String ranked(long id) {
        var s = manager.snapshot();
        return manager.matcher().findSuitableTeams(s.require(id),s).stream().map(RescueTeam::id).toList().toString();
    }

    static void teams() throws Exception {
        start("T03");
        var reg = new TeamRegistry(manager);
        var bird = profile("T04","Bird","Handling","Carrier","East",true,1);
        test("R03","Register local T04, reload, search case 1","[T04, T01, T02]", () -> {
            reg.save(bird,false);
            manager = RescueTest.open(dir);
            return ranked(1);
        });
        var registry = new TeamRegistry(manager);
        test("R04","Duplicate T04","rejected, unchanged", () -> rejected(() -> registry.save(bird,false)));
        test("R04","Update absent team","rejected, unchanged", () -> rejected(() ->
                registry.save(profile("T99","Bird","Handling","None","West",true,1),true)));
        test("R04","Capacity zero","rejected, unchanged", () -> rejected(() ->
                registry.save(profile("T04","Bird","Handling","Carrier","East",true,0),true)));
        manager.assign(2,"T01");
        test("R04","Capacity 1 with two active cases","rejected, unchanged", () -> rejected(() ->
                registry.save(profile("T01","Bird","Handling|Climbing|Extraction","ClimbingKit","East",true,1),true)));
        test("R04","Remove active case 2 climbing kit","rejected, unchanged", () -> rejected(() ->
                registry.save(profile("T01","Bird","Handling|Climbing|Extraction","None","East",true,2),true)));
        test("R04","Remove active case 2 extraction skill","rejected, unchanged", () -> rejected(() ->
                registry.save(profile("T01","Bird","Handling|Climbing","ClimbingKit","East",true,2),true)));
        test("R04","Remove active bird category","rejected, unchanged", () -> rejected(() ->
                registry.save(profile("T01","Mammal","Handling|Climbing|Extraction","ClimbingKit","East",true,2),true)));
        test("R03","Change category after completed mammal case 4","Completed", () -> {
            registry.save(profile("T02","Bird","Handling","None","West",false,1),true);
            return RescueTest.open(dir).snapshot().require(4).status();
        });
    }

    static void matching() throws Exception {
        start("T04");
        var c = manager.snapshot().require(2);
        String[][] cases = {
            {"Mammal","Handling|Extraction|Climbing","ClimbingKit","type"},
            {"Bird","Handling|Climbing","ClimbingKit","Extraction"},
            {"Bird","Handling|Extraction","ClimbingKit","Climbing"},
            {"Bird","Extraction|Climbing","ClimbingKit","Handling"},
            {"Bird","Handling|Extraction|Climbing","Carrier","gear"},
            {"Bird","Handling|Extraction|Climbing","ClimbingKit","disabled"},
            {"Bird","Handling|Extraction|Climbing","ClimbingKit","full"}
        };
        for (var row : cases)
            test("R07","Case 2 exclusion by " + row[3],false, () ->
                    profile("X",row[0],row[1],row[2],"East",!row[3].equals("disabled"),1)
                            .canHandle(c,row[3].equals("full") ? 1 : 0));
        test("R07","Injured animal without FirstAid",false, () ->
                profile("X","Bird","Handling","None","East",true,1).canHandle(
                        new RescueIncident(15,RescueTest.input(Condition.Injured,false,1,Risk.Low),3),0));
        test("R07","Same zone before lower load elsewhere","[T01, T02]", () -> ranked(1));
        test("R07","Two idle local teams, tie by ID before loaded local","[A, B, T01, T02]", () -> {
            for (String id : List.of("B","A"))
                new TeamRegistry(manager).save(profile(id,"Bird","Handling","Carrier","East",true,1),false);
            return ranked(1);
        });
    }

    static void assignment() throws Exception {
        start("T05");
        test("R09","Select T02 without climbing equipment","rejected, unchanged", () ->
                rejected(() -> manager.assign(2,"T02")));
        test("R09","Disable only match after search","rejected, unchanged", () -> {
            if (!ranked(2).equals("[T01]")) return "initial search failed";
            new TeamRegistry(manager).save(profile("T01","Bird","Handling|Extraction|Climbing",
                    "ClimbingKit|Carrier","East",false,2),true);
            return rejected(() -> manager.assign(2,"T01"));
        });
        test("R09","No match after reload","[] Pending Assignment", () -> {
            manager = RescueTest.open(dir);
            return ranked(2) + " " + manager.snapshot().require(2).status();
        });
        test("R09","Enable T01 and retry case 2","Assigned", () -> {
            new TeamRegistry(manager).save(profile("T01","Bird","Handling|Extraction|Climbing",
                    "ClimbingKit|Carrier","East",true,2),true);
            manager.assign(2,"T01");
            return RescueTest.open(dir).snapshot().require(2).status();
        });
        fresh();
        test("R08","Select second eligible team T02 for case 1","T02 1/1", () -> {
            manager.assign(1,"T02");
            var s = RescueTest.open(dir).snapshot();
            return s.require(1).teamId() + " " + s.load("T01") + "/" + s.load("T02");
        });
        test("R08","Double assignment","rejected, unchanged", () -> rejected(() -> manager.assign(1,"T01")));
        test("R08","Cancel selection after search", "Pending Assignment", () -> {
            MenuTest.run(dir,"4\n2\n/\n0\n");
            return RescueTest.open(dir).snapshot().require(2).status();
        });
    }

    static void lifecycle() throws Exception {
        start("T06");
        test("R10","Complete pending case","rejected, unchanged", () -> rejected(() -> manager.complete(1,"T01")));
        test("R10","Wrong team completes case 3","rejected, unchanged", () -> rejected(() -> manager.complete(3,"T02")));
        test("R13","Export seeds, check totals, four distinct IDs, no contacts","2/1/1/4 IDs=4", () -> {
            Path file = dir.resolve("summary.csv");
            new ReportService().export(manager.list(null),file);
            var totals = new ArrayList<String>();
            var ids = new TreeSet<String>();
            for (String line : Files.readAllLines(file).subList(1,9)) {
                var f = Csv.parse(line);
                if (line.contains("@")) return "contact leaked";
                if (f.get(1).isEmpty()) totals.add(f.get(6));
                else ids.add(f.get(1));
            }
            return String.join("/",totals)+" IDs="+ids.size();
        });
        test("R13","Export empty list","Total,,,,,,0", () -> {
            Path report = dir.resolve("zero.csv");
            new ReportService().export(List.of(),report);
            return Files.readAllLines(report).get(4);
        });
        test("R10","Finish last case while disabled","Completed, T01, 0, Unavailable", () -> {
            new TeamRegistry(manager).save(profile("T01","Bird","Handling","None","East",false,2),true);
            manager.complete(3,"T01");
            var s = RescueTest.open(dir).snapshot();
            return s.require(3).status()+", "+s.require(3).teamId()+", "+s.load("T01")+", "+s.teams().get("T01").status(0);
        });
        test("R10","Repeat completion","rejected, unchanged", () -> rejected(() -> manager.complete(3,"T01")));
    }

    static void corrupt(String req, String name, int index, String oldText, String newText, String label) {
        test(req,label,"blocked with row, unchanged", () -> {
            Path data = RescueTest.fixture();
            Path file = data.resolve(name+".csv");
            var lines = Files.readAllLines(file);
            if (!lines.get(index).contains(oldText)) throw new AssertionError("Bad fixture: "+label);
            lines.set(index,lines.get(index).replace(oldText,newText));
            Files.write(file,lines);
            String message = MenuTest.run(data,"0\n");
            if (!message.contains("Startup blocked")) return "accepted";
            if (!message.contains(name+".csv:"+(index+1))) return "missing row";
            return lines.equals(Files.readAllLines(file)) && Files.notExists(data.resolve("runtime"))
                    ? "blocked with row, unchanged" : "modified";
        });
    }

    static void storage() throws Exception {
        start("T07");
        test("R11","Unicode, embedded quotes and comma, intake/assign/complete across reloads",
                "5, Assigned, Completed, 6", () -> {
            var input = new ReportInput(new AnimalGroup(AnimalType.Bird,Condition.Displaced,1),
                    "Café, \"北\"",Zone.East,false,Risk.Low,Set.of(),"+94 771234567");
            var c = manager.report(input);
            manager = RescueTest.open(dir);
            if (!manager.snapshot().require(5).equals(c)) return "field mismatch";
            manager.assign(5,"T01");
            var next = RescueTest.open(dir);
            var status = next.snapshot().require(5).status();
            next.complete(5,"T01");
            var last = RescueTest.open(dir);
            return c.id()+", "+status+", "+last.snapshot().require(5).status()+", "+last.report(input).id();
        });
        corrupt("R04","teams",1,"Alex|Sam","","Missing members");
        corrupt("R04","teams",1,"Handling","Magic","Unknown skill");
        corrupt("R04","teams",1,"Assigned","Busy","Invalid status");
        corrupt("R04","teams",1,"Assigned","Available","Status conflicts with active load");
        corrupt("R04","teams",2,"T02","T01","Duplicate team ID");
        corrupt("R12","incidents",3,"Bird","Mammal","Active rescue incompatible with T01");
        corrupt("R12","incidents",2,"2,Bird","1,Bird","Duplicate incident ID");
        corrupt("R12","incidents",3,"T01","T99","Missing team link");
        corrupt("R12","incidents",1,"Park","Park\"","Broken quotes");
        corrupt("R12","incidents",1,",0,Low",",0,High","Wrong priority band");
        corrupt("R05","incidents",2,",12,",",18,","Invalid score");
        corrupt("R12","incidents",1,"Carrier,","", "Missing field");
        corrupt("R12","incidents",0,"id,type","id,kind","Wrong CSV header");
        test("R12","Missing teams.csv",true, () -> {
            Path empty = Files.createTempDirectory("missing-teams-");
            return MenuTest.run(empty,"").contains("teams.csv");
        });
        test("R12","Second CSV write blocked after staging team file","rejected, unchanged", () -> {
            fresh();
            manager.assign(2,"T01");
            Files.createDirectories(dir.resolve("runtime/B/incidents.csv"));
            return rejected(IOException.class, () -> manager.complete(2,"T01"));
        });
        test("R12","Existing report path","preserved", () -> {
            Path p = Files.writeString(dir.resolve("existing.csv"),"original");
            try { new ReportService().export(manager.list(null),p); }
            catch (FileAlreadyExistsException e) { return Files.readString(p).equals("original") ? "preserved" : "changed"; }
            return "overwritten";
        });
    }

    static void concurrent() throws Exception {
        start("T08");
        test("R14","25 pending cases over seven batches, compare with serial search", "25 identical in priority order", () -> {
            for (int i=0; i<23; i++) manager.report(RescueTest.input(Condition.Displaced,i%2==0,1,Risk.Low));
            var s = manager.snapshot();
            var results = manager.matcher().searchPending(s);
            var ids = new ArrayList<Long>();
            for (var c : s.ordered()) if (c.status()==IncidentStatus.Pending) {
                ids.add(c.id());
                if (!manager.matcher().findSuitableTeams(c,s).equals(results.get(c.id()))) return "mismatch";
            }
            return ids.equals(new ArrayList<>(results.keySet())) ? ids.size()+" identical in priority order" : "wrong order";
        });
        test("R14","50 barrier races for one T01 slot, alternate submission order and reload after each",
                "50 safe", () -> {
            fresh();
            new TeamRegistry(manager).save(profile("T02","Bird","Handling","Carrier","West",false,1),true);
            var pool = Executors.newFixedThreadPool(2);
            var winners = new HashSet<Long>();
            int safe = 0;
            try {
                for (int i=0; i<50; i++) {
                    long a = manager.report(RescueTest.input(Condition.Displaced,false,1,Risk.Low)).id();
                    long b = manager.report(RescueTest.input(Condition.Displaced,true,1,Risk.Low)).id();
                    var recommendations = manager.matcher().searchPending(manager.snapshot());
                    if (!recommendations.get(a).equals(recommendations.get(b)) ||
                            recommendations.get(a).size()!=1) return "incorrect search";
                    var gate = new CyclicBarrier(2);
                    var attempts = new ArrayList<Future<Long>>();
                    for (long id : (i%2==0 ? List.of(a,b) : List.of(b,a))) {
                        attempts.add(pool.submit(() -> {
                            gate.await(5,TimeUnit.SECONDS);
                            try { manager.assign(id,"T01"); return id; }
                            catch (IllegalArgumentException e) { return 0L; }
                        }));
                    }
                    long first = attempts.get(0).get(10,TimeUnit.SECONDS);
                    long second = attempts.get(1).get(10,TimeUnit.SECONDS);
                    if ((first==0)==(second==0)) return "incorrect winner count";
                    long winner = first+second;
                    winners.add(winner==a ? 1L : 2L);
                    manager = RescueTest.open(dir);
                    var s = manager.snapshot();
                    if (s.load("T01")!=2 || s.require(winner).status()!=IncidentStatus.Assigned ||
                            s.require(a+b-winner).status()!=IncidentStatus.Pending) return "bad restart";
                    safe++;
                    manager.complete(winner,"T01");
                    manager.assign(a+b-winner,"T01");
                    manager.complete(a+b-winner,"T01");
                }
            } finally { pool.shutdownNow(); }
            System.err.println("Distinct winning roles observed: "+winners.size());
            return safe+" safe";
        });
        test("R14","12 simultaneous reports and restart", "12 unique, 16 total", () -> {
            fresh();
            var pool = Executors.newFixedThreadPool(12);
            var gate = new CyclicBarrier(12);
            var ids = new TreeSet<Long>();
            try {
                var tasks = new ArrayList<Future<Long>>();
                for (int i=0; i<12; i++) tasks.add(pool.submit(() -> {
                    gate.await(10,TimeUnit.SECONDS);
                    return manager.report(RescueTest.input(Condition.Injured,false,1,Risk.High)).id();
                }));
                for (var task : tasks) ids.add(task.get(15,TimeUnit.SECONDS));
            } finally { pool.shutdownNow(); }
            return ids.size()+" unique, "+RescueTest.open(dir).list(null).size()+" total";
        });
    }

    public static void main(String[] args) throws Exception {
        Logger.getLogger("rescue").setLevel(Level.WARNING);
        System.out.println("# Stage 4 automated results\n");
        System.out.println("Run from WildlifeRescue with the supplied fictional fixture pair. Each group starts from a new copy. Within a group the steps run in order. See Stage4Test.java for exact inputs and resets.\n");
        System.out.println("| ID | Requirement | Input or action | Expected | Observed | Result |");
        System.out.println("| --- | --- | --- | --- | --- | --- |");
        intake();
        priority();
        teams();
        matching();
        assignment();
        lifecycle();
        storage();
        concurrent();
        System.out.printf("%n%d checks, %d passed, %d failed.%n",total,total-failures,failures);
        if (failures>0) throw new AssertionError(failures+" failed checks");
    }
}
