package rescue;

public enum IncidentStatus {
    Pending, Assigned, Completed;

    @Override public String toString() {
        return this == Pending ? "Pending Assignment" : name();
    }
}
