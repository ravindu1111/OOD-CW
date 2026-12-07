package rescue;

import java.io.IOException;
import java.util.TreeMap;

/** Validates and saves team profiles through the manager so they share its update lock. */
public final class TeamRegistry {
    private final IncidentManager manager;

    public TeamRegistry(IncidentManager manager) { this.manager = manager; }

    public void validate(RescueTeam team) {
        Snapshot snapshot = manager.snapshot();
        if (team.capacity() < snapshot.load(team.id()))
            throw new IllegalArgumentException("Capacity cannot be below the active workload.");
        for (var c : snapshot.incidents().values()) {
            if (c.status() == IncidentStatus.Assigned && c.teamId().equals(team.id()) && !team.supports(c))
                throw new IllegalArgumentException("Keep the category, skills and equipment needed for active case #" + c.id());
        }
    }

    public void save(RescueTeam team, boolean edit) throws IOException {
        synchronized (manager) {
            validate(team);
            var teams = new TreeMap<>(manager.snapshot().teams());
            if (edit != teams.containsKey(team.id()))
                throw new IllegalArgumentException(edit ? "Unknown team ID." : "Duplicate team ID.");
            teams.put(team.id(), team);
            manager.updateTeams(teams);
        }
    }
}
