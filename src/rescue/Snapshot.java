package rescue;

import java.util.*;

/**
 * An immutable point-in-time copy of all incidents and teams. Worker threads read a snapshot, so
 * searches never see half-applied updates. Active load is always recounted from the incidents.
 */
public record Snapshot(Map<Long, RescueIncident> incidents, Map<String, RescueTeam> teams) {
    public Snapshot {
        incidents = Map.copyOf(incidents);
        teams = Map.copyOf(teams);
    }

    public int load(String teamId) {
        return (int) incidents.values().stream().filter(c ->
                c.status() == IncidentStatus.Assigned && c.teamId().equals(teamId)).count();
    }

    public List<RescueIncident> ordered() {
        return incidents.values().stream().sorted(Comparator.comparingInt(RescueIncident::score)
                .reversed().thenComparingLong(RescueIncident::id)).toList();
    }

    public RescueIncident require(long id) {
        RescueIncident c = incidents.get(id);
        if (c == null) throw new IllegalArgumentException("Unknown incident ID.");
        return c;
    }
}
