package dev.universaladmin.worldguard.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.worldguard.FakeRegions;
import dev.universaladmin.worldguard.TestScheduler;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RegionIndexTest {

    private final TestScheduler scheduler = new TestScheduler();
    private final FakeRegions regions = new FakeRegions(scheduler);
    private final AtomicLong nanos = new AtomicLong();
    private final RegionIndex index = new RegionIndex(regions, scheduler, nanos::get);

    private void after(Duration time) {
        nanos.addAndGet(time.toNanos());
    }

    @Test
    void manyClicksAskWorldGuardOnce() {
        regions.region("world", "spawn", 0, null);
        regions.region("world", "arena", 0, null);

        assertEquals(List.of("arena", "spawn"), index.ids("world").join());
        index.ids("world").join();
        index.search("world", "sp").join();
        assertEquals(1, regions.reads);

        regions.region("world", "market", 0, null);
        after(RegionIndex.FRESH.plusMillis(1));
        assertEquals(List.of("arena", "market", "spawn"), index.ids("world").join());
        assertEquals(2, regions.reads);
    }

    @Test
    void everyWorldHasItsOwnList() {
        regions.region("world", "spawn", 0, null);
        regions.region("world_nether", "hub", 0, null);

        assertEquals(List.of("spawn"), index.ids("world").join());
        assertEquals(List.of("hub"), index.ids("world_nether").join());
    }

    @Test
    void whatBeginsWithTheSearchComesFirst() {
        for (String id : List.of("big_plot", "plot_2", "plot_1", "spawn")) {
            regions.region("world", id, 0, null);
        }

        assertEquals(List.of("plot_1", "plot_2", "big_plot"), index.search("world", " PLOT ").join());
        assertEquals(4, index.search("world", "").join().size());
        assertEquals(List.of(), index.search("world", "castle").join());
    }

    @Test
    void completionNeverWaits() {
        regions.region("world", "spawn", 0, null);
        scheduler.holdBack = true;

        assertEquals(List.of(), index.complete("world", "s", 10)); // nothing is known yet
        scheduler.finish();
        assertEquals(List.of("spawn"), index.complete("world", "S", 10));

        // Out of date: still answered from the old list, while the new one is read.
        regions.region("world", "stable", 0, null);
        after(RegionIndex.FRESH_ENOUGH_TO_COMPLETE.plusSeconds(1));
        assertEquals(List.of("spawn"), index.complete("world", "s", 10));
        scheduler.finish();
        assertEquals(List.of("spawn", "stable"), index.complete("world", "s", 10));
        assertEquals(2, regions.reads);
    }

    @Test
    void aDeletedRegionIsNotOfferedAgain() {
        RegionKey spawn = regions.region("world", "spawn", 0, null);
        regions.region("world", "arena", 0, null);
        index.ids("world").join();

        scheduler.supplyAsync(() -> {
            regions.delete(spawn);
            return null;
        });
        index.forget("world");
        assertEquals(List.of("arena"), index.ids("world").join());
    }

    @Test
    void aFailedReadIsTriedAgain() {
        scheduler.holdBack = true;
        Regions broken = (Regions) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Regions.class},
                (proxy, method, args) -> {
                    regions.reads++;
                    throw new IllegalStateException("The regions are being loaded");
                });
        RegionIndex failing = new RegionIndex(broken, scheduler, nanos::get);

        var first = failing.ids("world");
        scheduler.finish();
        assertTrue(first.isCompletedExceptionally());
        failing.ids("world");
        scheduler.finish();
        assertEquals(2, regions.reads);
    }

    @Test
    void completionStaysFastWithManyRegions() {
        for (int i = 0; i < 20_000; i++) {
            regions.region("world", "plot_%05d".formatted(i), 0, null);
        }
        index.ids("world").join();

        long start = System.nanoTime();
        for (int i = 0; i < 1_000; i++) {
            assertEquals(60, index.complete("world", "plot_1", 60).size());
        }
        long micros = (System.nanoTime() - start) / 1_000 / 1_000;
        assertTrue(micros < 1_000, "One completion took " + micros + " microseconds");
        assertEquals(List.of("plot_19999"), index.complete("world", "plot_19999", 60));
        assertEquals(List.of(), index.complete("world", "zoo", 60));
    }
}
