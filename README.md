# Urban Wildlife Rescue Coordination System

CM2601 individual coursework · Java console application · Stage 4

## Run

From the WildlifeRescue directory, use a JDK 17 or newer. No external libraries are required. With the locally built JAR, run `java -jar out/WildlifeRescue.jar`. To build from source in PowerShell or a terminal with the JDK on PATH, run

```sh
javac --release 17 -encoding UTF-8 -d out/app src/rescue/*.java
jar --create --file out/WildlifeRescue.jar --main-class rescue.Main -C out/app rescue
java -jar out/WildlifeRescue.jar
```

Alternatively, run `java -cp out/app rescue.Main` after compilation. In an IDE, mark src as the source folder, select rescue.Main and set the working directory to WildlifeRescue. Only run one instance against a data directory at a time. An optional first command-line argument selects a different folder containing both CSV files.

## Try the workflow

Use the supplied fictional data for this example. Type / at a prompt to cancel. Menu 0 exits.

1. Choose 1. Enter Bird, Trapped, 1, Tower north, East, Yes, Medium, ClimbingKit and demo@example.invalid, one answer per prompt. Expect case 5 at Critical (12) on fresh data.
2. Choose 2 to inspect the queue. Cases 2 and 5 precede case 1. Enter 0 to return. Choose 5 to search the queue concurrently. Recommendations do not reserve capacity.
3. Choose 4, enter 5 and confirm T01. Its active load reaches 2/2. Exit and restart. Search again to see why case 2 must wait.
4. Choose 7, T01, 5 and Yes. Capacity returns to 1/2. Choose 6 and a new report name such as demo. Inspect data/reports/demo.csv for two pending, one assigned and two completed cases.
5. Choose 3 to register or edit a full team profile. Separate members, categories, skills or equipment with |. Enter None for no equipment. The system derives Assigned from active cases. Disabling a team prevents new assignments. Keep the skills, categories and equipment required for its active cases.

The public and staff reporter roles use the same intake screen. Staff enter the original caller's contact. Menu choices simulate roles without authentication. Use fictional data. The proposed triage weights are coursework assumptions.

## Data and recovery

The seed files [incidents.csv](data/incidents.csv) and [teams.csv](data/teams.csv) define the required UTF-8 headers. One row per record. Quote fields containing commas and double embedded quotation marks. Team IDs link the files. Only a pending incident has a blank team ID.

On first save, the application publishes a working copy in data/runtime. CURRENT identifies the active A or B folder. Each save writes both files to the other slot, closes them, then atomically switches CURRENT. The previous pair remains readable if writing fails. Use a local filesystem supporting atomic moves. If startup fails, check the reported file and row, back up the directory and correct the active pair before retrying. For a fresh demo copy only the two seed files to a new directory and pass its path at launch. Logs go to the console. Reports omit contacts and existing report names are protected.

## Tests

```sh
javac --release 17 -Xlint:all -encoding UTF-8 -d out src/rescue/*.java tests/rescue/*.java
java -cp out rescue.RescueTest
java -cp out rescue.MenuTest
java -cp out rescue.Stage4Test
```

The suites use temporary fixture copies. Stage4Test prints the Markdown test matrix and fails if any expected value differs. Build output and operational data stay outside Git. Rebuild after cloning. For appendix evidence use `git log --date=iso-strict --pretty=format:"%h %ad %s"` and capture authentic timestamped screenshots.

## JUnit tests

The JUnit 5 tests are in `tests/rescue` (52 tests in 7 classes, names ending in `Test` with `@Test` methods). With Maven and an internet connection for the first run:

```
mvn test
```

In IntelliJ IDEA or Eclipse, open the folder as a Maven project and run the `rescue` test package. `RescueTest`, `MenuTest` and `Stage4Test` are the earlier plain Java suites and are still run through their `main` methods.
