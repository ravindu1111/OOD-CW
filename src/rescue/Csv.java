package rescue;

import java.util.*;
import java.util.stream.Collectors;

/** Single-line UTF-8 CSV, including doubled quotes and trailing empty fields. */
final class Csv {
    static String row(Object... values) {
        return Arrays.stream(values).map(Object::toString).map(value ->
                value.contains(",") || value.contains("\"")
                        ? "\"" + value.replace("\"", "\"\"") + "\"" : value)
                .collect(Collectors.joining(","));
    }

    static List<String> parse(String line) {
        var fields = new ArrayList<String>();
        int i = 0;
        while (true) {
            StringBuilder value = new StringBuilder();
            if (i < line.length() && line.charAt(i) == '"') {
                i++;
                while (true) {
                    if (i == line.length()) throw new IllegalArgumentException("Unclosed CSV quote.");
                    char ch = line.charAt(i++);
                    if (ch != '"') value.append(ch);
                    else if (i < line.length() && line.charAt(i) == '"') {
                        value.append('"');
                        i++;
                    } else break;
                }
            } else {
                while (i < line.length() && line.charAt(i) != ',') {
                    if (line.charAt(i) == '"') throw new IllegalArgumentException("Unexpected quote.");
                    value.append(line.charAt(i++));
                }
            }
            fields.add(value.toString().strip());
            if (i == line.length()) return fields;
            if (line.charAt(i++) != ',') throw new IllegalArgumentException("Expected comma.");
        }
    }

    static <T extends Enum<T>> T choice(Class<T> type, String value) {
        for (T item : type.getEnumConstants())
            if (item.toString().equalsIgnoreCase(value.strip())) return item;
        throw new IllegalArgumentException("Invalid " + type.getSimpleName() + ". Choose "
                + Arrays.toString(type.getEnumConstants()));
    }

    static boolean yes(String text) {
        if ("Yes".equalsIgnoreCase(text)) return true;
        if ("No".equalsIgnoreCase(text)) return false;
        throw new IllegalArgumentException("Enter Yes or No.");
    }

    static <T extends Enum<T>> Set<T> set(Class<T> type, String text) {
        var values = EnumSet.noneOf(type);
        if (type.equals(Equipment.class) && text.equalsIgnoreCase("None")) return values;
        for (String value : text.split("\\|", -1)) values.add(choice(type, value));
        return values;
    }

    static String join(Set<?> items) {
        return items.isEmpty() ? "None" : items.stream().map(Object::toString).sorted()
                .collect(Collectors.joining("|"));
    }

    static RescueTeam team(List<String> f) {
        return new RescueTeam(f.get(0), List.of(f.get(1).split("\\|", -1)),
                set(AnimalType.class, f.get(2)), set(Skill.class, f.get(3)), set(Equipment.class, f.get(4)),
                choice(Zone.class, f.get(5)), choice(TeamStatus.class, f.get(6)) != TeamStatus.Unavailable,
                Integer.parseInt(f.get(7)));
    }

    static String encode(RescueTeam t, int load) {
        return row(t.id(), String.join("|", t.members()), join(t.categories()), join(t.skills()),
                join(t.gear()), t.zone(), t.status(load), t.capacity());
    }

    static RescueIncident incident(List<String> f) {
        var animals = new AnimalGroup(choice(AnimalType.class, f.get(1)), choice(Condition.class, f.get(2)),
                Integer.parseInt(f.get(5)));
        var input = new ReportInput(animals, f.get(3), choice(Zone.class, f.get(4)), yes(f.get(6)),
                choice(Risk.class, f.get(7)), set(Equipment.class, f.get(8)), f.get(9));
        var incident = new RescueIncident(Long.parseLong(f.get(0)), input, Integer.parseInt(f.get(10)),
                choice(IncidentStatus.class, f.get(12)), f.get(13));
        if (incident.priority() != choice(Priority.class, f.get(11)))
            throw new IllegalArgumentException("Priority band disagrees with score.");
        return incident;
    }

    static String encode(RescueIncident c) {
        var i = c.input();
        var a = i.animals();
        return row(c.id(), a.type(), a.condition(), i.location(), i.zone(), a.count(),
                i.danger() ? "Yes" : "No", i.risk(), join(i.equipment()), i.contact(),
                c.score(), c.priority(), c.status(), c.teamId());
    }
}
