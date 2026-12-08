package rescue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IncidentManagerTest {
    @TempDir Path folder;
    private IncidentManager manager;

    @BeforeEach
    void loadSampleData() throws IOException {
        manager = Fixtures.open(Fixtures.copyData(folder));
    }

    @Test
    void reportGetsNextIdAndIsPending() throws IOException {
        var saved = manager.report(Fixtures.report(Condition.Trapped, 1, true, Risk.Low));
        assertEquals(5, saved.id());
        assertEquals(IncidentStatus.Pending, saved.status());
        assertEquals(Priority.Critical, saved.priority());
    }

    @Test
    void listPutsTheMostUrgentFirst() {
        assertEquals(2, manager.list(null).get(0).id());
    }

    @Test
    void matcherRanksEligibleTeams() {
        var snapshot = manager.snapshot();
        var teams = manager.matcher().findSuitableTeams(snapshot.require(1), snapshot);
        assertEquals(List.of("T01", "T02"), teams.stream().map(RescueTeam::id).toList());
    }

    @Test
    void assignmentFillsOneSlotAndSurvivesReload() throws IOException {
        manager.assign(2, "T01");
        var reloaded = Fixtures.open(folder).snapshot();
        assertEquals(IncidentStatus.Assigned, reloaded.require(2).status());
        assertEquals(2, reloaded.load("T01"));
    }

    @Test
    void unsuitableOrUnavailableTeamIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> manager.assign(2, "T02"));
        assertThrows(IllegalArgumentException.class, () -> manager.assign(2, "T03"));
        assertEquals(IncidentStatus.Pending, manager.snapshot().require(2).status());
    }

    @Test
    void onlyTheAssignedTeamCanCompleteAndOnlyOnce() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> manager.complete(3, "T02"));
        manager.complete(3, "T01");
        assertEquals(0, manager.snapshot().load("T01"));
        assertThrows(IllegalArgumentException.class, () -> manager.complete(3, "T01"));
    }

    @Test
    void batchSearchCoversEveryPendingIncident() throws InterruptedException {
        var results = manager.matcher().searchPending(manager.snapshot());
        assertEquals(List.of(2L, 1L), List.copyOf(results.keySet()));
        assertTrue(results.values().stream().noneMatch(List::isEmpty));
    }
}
