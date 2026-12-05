package rescue;

import java.util.Objects;

/**
 * One rescue case. Immutable: assign() and complete() return a new instance, so a published
 * snapshot never changes. The constructor rejects a score that disagrees with the report and a
 * team ID that disagrees with the status (Pending means no team).
 */
public record RescueIncident(long id, ReportInput input, int score, IncidentStatus status, String teamId) {
    public RescueIncident {
        IncidentValidator.validate(input);
        Objects.requireNonNull(status);
        if (id < 1) throw new IllegalArgumentException("Invalid incident ID.");
        if (score != new PriorityCalculator().score(input))
            throw new IllegalArgumentException("Score disagrees with report.");
        if ((status == IncidentStatus.Pending) != teamId.isEmpty())
            throw new IllegalArgumentException("Team ID disagrees with incident status.");
    }

    public RescueIncident(long id, ReportInput input, int score) {
        this(id, input, score, IncidentStatus.Pending, "");
    }

    public Priority priority() { return PriorityCalculator.band(score); }

    public RescueIncident assign(RescueTeam team) {
        if (status != IncidentStatus.Pending) throw new IllegalArgumentException("Case is not pending.");
        return new RescueIncident(id, input, score, IncidentStatus.Assigned, team.id());
    }

    public RescueIncident complete(String actingTeam) {
        if (status != IncidentStatus.Assigned || !teamId.equals(actingTeam))
            throw new IllegalArgumentException("Only the assigned team can complete an active case.");
        return new RescueIncident(id, input, score, IncidentStatus.Completed, teamId);
    }

    public String toRow() {
        return Csv.row(status, id, input.animals().type(), input.location(), priority(), teamId);
    }
}
