package rescue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TeamRegistryTest {
    @TempDir Path folder;

    private static RescueTeam birdTeam(String id, AnimalType category) {
        return new RescueTeam(id, List.of("Rae"), Set.of(category), Set.of(Skill.Handling),
                Set.of(), Zone.North, true, 2);
    }

    @Test
    void savesNewTeamAndRejectsDuplicateId() throws IOException {
        var manager = Fixtures.open(Fixtures.copyData(folder));
        var registry = new TeamRegistry(manager);
        registry.save(birdTeam("t04", AnimalType.Bird), false);
        assertEquals(4, manager.snapshot().teams().size());
        assertThrows(IllegalArgumentException.class,
                () -> registry.save(birdTeam("T04", AnimalType.Bird), false));
    }

    @Test
    void keepsWhatAnActiveRescueNeeds() throws IOException {
        var manager = Fixtures.open(Fixtures.copyData(folder));
        var before = manager.snapshot().teams().get("T01");
        assertThrows(IllegalArgumentException.class,
                () -> new TeamRegistry(manager).save(birdTeam("T01", AnimalType.Mammal), true));
        assertEquals(before, manager.snapshot().teams().get("T01"));
    }
}
