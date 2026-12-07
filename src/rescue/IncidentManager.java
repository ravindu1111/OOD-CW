package rescue;

import java.io.IOException;
import java.util.*;
import java.util.logging.Logger;

/** One manager per running application. All mutations share the same monitor. */
public final class IncidentManager {
    private static final Logger LOG = Logger.getLogger(IncidentManager.class.getName());
    private final CsvStore store;
    private final PriorityCalculator calculator = new PriorityCalculator();
    private final TeamMatcher matcher = new TeamMatcher();
    private volatile Snapshot current;

    public IncidentManager(CsvStore store) throws IOException {
        this.store = store;
        current = store.load();
    }

    /** Current published state. Safe to read from any thread; it is replaced, never modified. */
    public Snapshot snapshot() { return current; }
    public TeamMatcher matcher() { return matcher; }

    public List<RescueIncident> list(String teamId) {
        return current.ordered().stream().filter(c -> teamId == null ||
                (c.status() == IncidentStatus.Assigned && c.teamId().equals(teamId))).toList();
    }

    /** Validates, scores, numbers and saves a new Pending case. Nothing is published if the save fails. */
    public synchronized RescueIncident report(ReportInput input) throws IOException {
        IncidentValidator.validate(input);
        long last = current.incidents().keySet().stream().mapToLong(Long::longValue).max().orElse(0);
        if (last == Long.MAX_VALUE) throw new IllegalStateException("Incident IDs exhausted.");
        var c = new RescueIncident(last + 1, input, calculator.score(input));
        publish(c);
        return c;
    }

    /**
     * Commits a coordinator's choice. Eligibility is rechecked against the current snapshot inside
     * the lock, so a stale recommendation cannot take a slot that has since been used.
     */
    public synchronized void assign(long id, String teamId) throws IOException {
        var c = current.require(id);
        var team = current.teams().get(teamId);
        if (team == null) throw new IllegalArgumentException("Unknown team ID.");
        if (!matcher.findSuitableTeams(c, current).contains(team))
            throw new IllegalArgumentException("Team unavailable, full or missing required capabilities. Search again.");
        publish(c.assign(team));
    }

    /** Marks an Assigned case Completed by its own team; the team's slot is released by recounting. */
    public synchronized void complete(long id, String teamId) throws IOException {
        publish(current.require(id).complete(teamId));
    }

    private void publish(RescueIncident c) throws IOException {
        var cases = new TreeMap<>(current.incidents());
        cases.put(c.id(), c);
        commit(new Snapshot(cases, current.teams()));
        LOG.info("Incident " + c.id() + " saved: " + c.status() + " " + c.teamId());
    }

    synchronized void updateTeams(Map<String, RescueTeam> teams) throws IOException {
        commit(new Snapshot(current.incidents(), teams));
    }

    /** Save first, publish second: memory only changes once the files are safely written. */
    private void commit(Snapshot staged) throws IOException {
        store.save(staged);
        current = staged;
    }
}
