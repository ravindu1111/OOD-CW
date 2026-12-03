package rescue;

import java.util.*;

/**
 * Everything a reporter supplies for one incident. Immutable; blank-trimmed on construction.
 * Also derives the skills a responding team must have (see {@link #requiredSkills()}).
 */
public record ReportInput(AnimalGroup animals, String location, Zone zone, boolean danger,
                          Risk risk, Set<Equipment> equipment, String contact) {
    public ReportInput {
        Objects.requireNonNull(animals);
        Objects.requireNonNull(zone);
        Objects.requireNonNull(risk);
        location = location.strip();
        contact = contact.strip();
        equipment = Set.copyOf(equipment);
    }

    public Set<Skill> requiredSkills() {
        var skills = EnumSet.of(Skill.Handling);
        if (animals.condition() == Condition.Injured) skills.add(Skill.FirstAid);
        if (animals.condition() == Condition.Trapped) skills.add(Skill.Extraction);
        if (equipment.contains(Equipment.ClimbingKit)) skills.add(Skill.Climbing);
        return skills;
    }
}
