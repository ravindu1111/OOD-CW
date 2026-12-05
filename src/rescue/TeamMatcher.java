package rescue;

import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;

/**
 * Finds and ranks eligible teams. Eligibility: category, all skills, all equipment, enabled and
 * below capacity. Ranking: same zone first, then lowest load ratio, then team ID.
 */
public final class TeamMatcher {
    private static final Logger LOG = Logger.getLogger(TeamMatcher.class.getName());

    public List<RescueTeam> findSuitableTeams(RescueIncident c, Snapshot s) {
        if (c.status() != IncidentStatus.Pending) throw new IllegalArgumentException("Select a pending incident.");
        // Ranking: other-zone teams sort after same-zone (false < true), then lower load ratio, then ID.
        var ranking = Comparator.comparing((RescueTeam t) -> t.zone() != c.input().zone())
                .thenComparingDouble(t -> (double) s.load(t.id()) / t.capacity())
                .thenComparing(RescueTeam::id);
        return s.teams().values().stream().filter(t -> t.canHandle(c, s.load(t.id())))
                .sorted(ranking).toList();
    }

    /** Limit the number of live threads even for large queues. Results retain priority order. */
    public Map<Long, List<RescueTeam>> searchPending(Snapshot s) throws InterruptedException {
        var pending = s.ordered().stream().filter(c -> c.status() == IncidentStatus.Pending).toList();
        var results = new LinkedHashMap<Long, List<RescueTeam>>();
        for (int i = 0; i < pending.size(); i += 4) {
            var workers = new ArrayList<Thread>();
            var tasks = new LinkedHashMap<Long, FutureTask<List<RescueTeam>>>();
            for (var c : pending.subList(i, Math.min(i + 4, pending.size()))) {
                var task = new FutureTask<List<RescueTeam>>(() -> {
                    LOG.info(Thread.currentThread().getName() + " searching incident " + c.id());
                    return findSuitableTeams(c, s);
                });
                tasks.put(c.id(), task);
                workers.add(new Thread(task, "matcher-" + c.id()));
            }
            // Start every worker before joining any, so the searches really run side by side.
            workers.forEach(Thread::start);
            for (var worker : workers) worker.join();
            try {
                for (var entry : tasks.entrySet()) results.put(entry.getKey(), entry.getValue().get());
            } catch (ExecutionException e) {
                throw new IllegalStateException("Search failed. No assignments changed.", e.getCause());
            }
        }
        return Collections.unmodifiableMap(results);
    }
}
