package rescue;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.io.TempDir;

class ConcurrencyTest {
    @TempDir Path folder;

    @RepeatedTest(20)
    void twoThreadsCannotTakeTheLastSlot() throws IOException, InterruptedException {
        Path data = Fixtures.copyData(Files.createTempDirectory(folder, "race"));
        var manager = Fixtures.open(data);
        var start = new CountDownLatch(1);
        var wins = new AtomicInteger();
        var workers = new ArrayList<Thread>();
        for (long id : new long[] {1, 2}) {
            var worker = new Thread(() -> {
                try {
                    start.await();
                    manager.assign(id, "T01");
                    wins.incrementAndGet();
                } catch (IllegalArgumentException full) {
                    // the other thread took the slot
                } catch (IOException | InterruptedException e) {
                    throw new AssertionError(e);
                }
            });
            workers.add(worker);
            worker.start();
        }
        start.countDown();
        for (var worker : workers) worker.join();
        assertEquals(1, wins.get());
        assertEquals(2, manager.snapshot().load("T01"));
    }
}
