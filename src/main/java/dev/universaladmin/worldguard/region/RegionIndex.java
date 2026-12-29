package dev.universaladmin.worldguard.region;

import dev.universaladmin.scheduler.TaskScheduler;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * The ids of the regions of each world, sorted. A server can have many thousands of regions, and WorldGuard copies all
 * of them to answer which there are - so this asks at most every few seconds and off the main thread, and paging,
 * searching and tab completion work on what it answered last.
 */
public final class RegionIndex {

    /** How old the list may be when somebody opens a page. */
    static final Duration FRESH = Duration.ofSeconds(3);
    /** Tab completion takes what is there and has it renewed for the next key. */
    static final Duration FRESH_ENOUGH_TO_COMPLETE = Duration.ofSeconds(15);

    private final Regions regions;
    private final TaskScheduler scheduler;
    private final LongSupplier nanos;
    private final Map<String, Entry> worlds = new ConcurrentHashMap<>();

    public RegionIndex(Regions regions, TaskScheduler scheduler) {
        this(regions, scheduler, System::nanoTime);
    }

    RegionIndex(Regions regions, TaskScheduler scheduler, LongSupplier nanos) {
        this.regions = regions;
        this.scheduler = scheduler;
        this.nanos = nanos;
    }

    /** Every id of a world in alphabetical order. */
    public CompletableFuture<List<String>> ids(String world) {
        return entry(world, FRESH).ids;
    }

    /** The ids of a world that contain {@code query}, those that begin with it first. */
    public CompletableFuture<List<String>> search(String world, String query) {
        String wanted = query.trim().toLowerCase(Locale.ROOT);
        return ids(world).thenApply(ids -> {
            if (wanted.isEmpty()) {
                return ids;
            }
            List<String> beginning = new ArrayList<>();
            List<String> containing = new ArrayList<>();
            for (String id : ids) {
                int at = id.indexOf(wanted);
                if (at == 0) {
                    beginning.add(id);
                } else if (at > 0) {
                    containing.add(id);
                }
            }
            beginning.addAll(containing);
            return List.copyOf(beginning);
        });
    }

    /**
     * Up to {@code limit} ids that begin with {@code typed}, at once: from the list as it was read last. Empty as long
     * as it is read for the first time.
     */
    public List<String> complete(String world, String typed, int limit) {
        List<String> ids = entry(world, FRESH_ENOUGH_TO_COMPLETE).known;
        String prefix = typed.toLowerCase(Locale.ROOT);
        int from = firstFrom(ids, prefix);
        List<String> found = new ArrayList<>();
        for (int i = from; i < ids.size() && found.size() < limit && ids.get(i).startsWith(prefix); i++) {
            found.add(ids.get(i));
        }
        return found;
    }

    /** After a region was deleted here: the next question asks WorldGuard again. */
    public void forget(String world) {
        worlds.computeIfPresent(world, (name, entry) -> new Entry(entry.ids, entry.known, Long.MIN_VALUE, true));
    }

    private Entry entry(String world, Duration maximumAge) {
        long now = nanos.getAsLong();
        return worlds.compute(world, (name, entry) -> {
            if (entry != null && !entry.ids.isDone()) {
                return entry; // being read right now
            }
            boolean readFailed = entry != null && entry.ids.isCompletedExceptionally();
            if (entry != null && !readFailed && !entry.outdated && now - entry.readAt <= maximumAge.toNanos()) {
                return entry;
            }
            List<String> known = entry == null ? List.of() : entry.latest();
            return new Entry(scheduler.supplyAsync(() -> sorted(regions.ids(world))), known, now, false);
        }).current();
    }

    private static List<String> sorted(List<String> ids) {
        return ids.stream().sorted().toList();
    }

    /** Where {@code prefix} would stand in the sorted list. */
    private static int firstFrom(List<String> ids, String prefix) {
        int low = 0;
        int high = ids.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (ids.get(middle).compareTo(prefix) < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /**
     * @param known the list before this one, for whoever cannot wait
     */
    private record Entry(CompletableFuture<List<String>> ids, List<String> known, long readAt, boolean outdated) {

        List<String> latest() {
            return ids.isDone() && !ids.isCompletedExceptionally() ? ids.join() : known;
        }

        Entry current() {
            return new Entry(ids, latest(), readAt, outdated);
        }
    }
}
