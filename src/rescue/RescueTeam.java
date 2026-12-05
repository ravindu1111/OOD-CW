package rescue;

import java.util.*;

/**
 * A rescue team profile. Status is not stored: it is derived from {@code enabled} and the current
 * active load, so it cannot drift out of step with the incidents.
 */
public record RescueTeam(String id, List<String> members, Set<AnimalType> categories,
                         Set<Skill> skills, Set<Equipment> gear, Zone zone,
                         boolean enabled, int capacity) {
    public RescueTeam {
        id = id.strip().toUpperCase(Locale.ROOT);
        if (!id.matches("[A-Z0-9][A-Z0-9_-]*")) throw new IllegalArgumentException("Invalid team ID.");
        members = members.stream().map(String::strip).toList();
        if (members.isEmpty() || members.stream().anyMatch(m -> m.isBlank() || m.contains("|")
                || m.contains("\n") || m.contains("\r")))
            throw new IllegalArgumentException("Enter valid member names.");
        categories = Set.copyOf(categories);
        skills = Set.copyOf(skills);
        gear = Set.copyOf(gear);
        Objects.requireNonNull(zone);
        if (categories.isEmpty() || skills.isEmpty() || capacity < 1)
            throw new IllegalArgumentException("Categories, skills and positive capacity required.");
    }

    public TeamStatus status(int load) {
        if (!enabled) return TeamStatus.Unavailable;
        return load == 0 ? TeamStatus.Available : TeamStatus.Assigned;
    }

    public boolean canHandle(RescueIncident incident, int load) {
        return enabled && load < capacity && supports(incident);
    }

    // A team may stop accepting work while still responsible for an active rescue.
    public boolean supports(RescueIncident incident) {
        ReportInput input = incident.input();
        return categories.contains(input.animals().type())
                && skills.containsAll(input.requiredSkills()) && gear.containsAll(input.equipment());
    }
}
