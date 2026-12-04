package rescue;

/** Validates free-text report fields (location and contact). Enumerated fields are checked on parsing. */
public final class IncidentValidator {
    public static void validate(ReportInput input) {
        if (input.location().isBlank() || input.location().matches("(?s).*[\r\n].*"))
            throw new IllegalArgumentException("Enter a single-line location.");
        String contact = input.contact();
        if (!contact.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
                && !contact.replaceAll("[ ()-]", "").matches("\\+?[0-9]{7,15}"))
            throw new IllegalArgumentException("Enter an email address or a 7 to 15 digit phone number.");
    }
}
