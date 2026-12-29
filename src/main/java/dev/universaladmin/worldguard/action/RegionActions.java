package dev.universaladmin.worldguard.action;

import dev.universaladmin.action.Action;
import dev.universaladmin.action.ActionContext;
import dev.universaladmin.action.ActionId;
import dev.universaladmin.action.ActionResult;
import dev.universaladmin.action.ActionResult.FailureReason;
import dev.universaladmin.localization.MessageKey;
import dev.universaladmin.scheduler.TaskScheduler;
import dev.universaladmin.worldguard.region.Change;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.InvalidFlagValueException;
import dev.universaladmin.worldguard.region.People;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionIndex;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Regions;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What staff can change about a region. The changes happen on the main thread, where WorldGuard's own commands make
 * them, too; WorldGuard saves them on its own. Every action looks the region up again: it may be gone since the page
 * was drawn.
 */
public final class RegionActions {

    private RegionActions() {
    }

    static <R> ActionResult<R> gone(RegionKey region) {
        return ActionResult.failure(FailureReason.NOT_FOUND, MessageKey.of("worldguard.error.no-region"), region.id(), region.world());
    }

    /** Runs {@code change} on the main thread with the region as it is by then. */
    private static <R> CompletableFuture<ActionResult<R>> change(
            Regions regions, TaskScheduler scheduler, RegionKey key, Function<Region, ActionResult<R>> change) {
        return scheduler.supplyOnMainThread(() -> regions.find(key).map(change).orElseGet(() -> gone(key)));
    }

    /** Sets a flag, or takes it off the region. */
    public static final class SetFlag implements Action<SetFlagInput, Change> {

        private final Regions regions;
        private final TaskScheduler scheduler;

        public SetFlag(Regions regions, TaskScheduler scheduler) {
            this.regions = regions;
            this.scheduler = scheduler;
        }

        @Override
        public ActionId id() {
            return RegionActionIds.SET_FLAG;
        }

        @Override
        public CompletableFuture<ActionResult<Change>> execute(ActionContext context, SetFlagInput input) {
            return change(regions, scheduler, input.region(), region -> {
                Optional<FlagInfo> flag = regions.flag(input.flag());
                if (flag.isEmpty()) {
                    return ActionResult.failure(FailureReason.NOT_FOUND, MessageKey.of("worldguard.error.no-flag"), input.flag());
                }
                if (flag.get().type() == FlagInfo.Type.ORPHANED) {
                    return ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.orphaned-flag"), input.flag());
                }
                Change change;
                try {
                    change = regions.setFlag(input.region(), input.flag(), input.value(), input.group(), context.actor().playerId());
                } catch (InvalidFlagValueException e) {
                    return e.elsewhere()
                            ? ActionResult.failure(FailureReason.VALIDATION, MessageKey.of("worldguard.error.place-elsewhere"),
                                    input.flag(), input.region().world())
                            : ActionResult.failure(FailureReason.VALIDATION, MessageKey.of("worldguard.error.flag-value"),
                                    input.value(), input.flag(), e.getMessage());
                }
                return change.after() == null
                        ? ActionResult.success(change, MessageKey.of("worldguard.result.flag-removed"), input.flag(), region.key().id())
                        : ActionResult.success(change, MessageKey.of("worldguard.result.flag-set"),
                                input.flag(), region.key().id(), change.after());
            });
        }
    }

    public static final class SetPriority implements Action<SetPriorityInput, Change> {

        private final Regions regions;
        private final TaskScheduler scheduler;

        public SetPriority(Regions regions, TaskScheduler scheduler) {
            this.regions = regions;
            this.scheduler = scheduler;
        }

        @Override
        public ActionId id() {
            return RegionActionIds.SET_PRIORITY;
        }

        @Override
        public CompletableFuture<ActionResult<Change>> execute(ActionContext context, SetPriorityInput input) {
            return change(regions, scheduler, input.region(), region -> input.region().global()
                    // It counts below every other region, whatever its number says.
                    ? ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.global-priority"))
                    : ActionResult.success(regions.setPriority(input.region(), input.priority()),
                            MessageKey.of("worldguard.result.priority-set"), region.key().id(), Integer.toString(input.priority())));
        }
    }

    /** Puts a player or a permission group on the list of owners or members, or takes one off it. */
    public static final class ChangePeople implements Action<PersonInput, Void> {

        private final Regions regions;
        private final TaskScheduler scheduler;
        private final boolean add;

        public ChangePeople(Regions regions, TaskScheduler scheduler, boolean add) {
            this.regions = regions;
            this.scheduler = scheduler;
            this.add = add;
        }

        @Override
        public ActionId id() {
            return add ? RegionActionIds.ADD_PERSON : RegionActionIds.REMOVE_PERSON;
        }

        @Override
        public CompletableFuture<ActionResult<Void>> execute(ActionContext context, PersonInput input) {
            return change(regions, scheduler, input.region(), region -> {
                People people = region.people(input.role());
                if (people.has(input.person()) == add) {
                    return ActionResult.failure(FailureReason.CONFLICT,
                            MessageKey.of((add ? "worldguard.error.already-" : "worldguard.error.not-") + input.role().key()),
                            input.name(), region.key().id());
                }
                if (add) {
                    regions.add(input.region(), input.role(), input.person());
                } else {
                    regions.remove(input.region(), input.role(), input.person());
                }
                return ActionResult.success(null,
                        MessageKey.of("worldguard.result." + (add ? "added-" : "removed-") + input.role().key()), input.name(), region.key().id());
            });
        }
    }

    /**
     * Deletes a region. WorldGuard rebuilds its search tree for that and does it off the main thread itself. The
     * result is the region as it was: with it in the audit log it can be made again.
     */
    public static final class Delete implements Action<RegionKey, Region> {

        private final Regions regions;
        private final RegionIndex index;
        private final TaskScheduler scheduler;

        public Delete(Regions regions, RegionIndex index, TaskScheduler scheduler) {
            this.regions = regions;
            this.index = index;
            this.scheduler = scheduler;
        }

        @Override
        public ActionId id() {
            return RegionActionIds.DELETE;
        }

        @Override
        public CompletableFuture<ActionResult<Region>> execute(ActionContext context, RegionKey key) {
            if (key.global()) {
                return CompletableFuture.completedFuture(
                        ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.global-delete")));
            }
            return scheduler.supplyOnMainThread(() -> regions.find(key)).thenCompose(found -> {
                if (found.isEmpty()) {
                    return CompletableFuture.completedFuture(RegionActions.<Region>gone(key));
                }
                return scheduler.supplyAsync(() -> {
                    regions.delete(key);
                    index.forget(key.world());
                    return ActionResult.success(found.get(), MessageKey.of("worldguard.result.deleted"), key.id(), key.world());
                });
            });
        }
    }

    /** Whom a change of the owners or members was about: names change, ids do not. */
    public static Map<String, Object> about(PersonInput input) {
        return input.person() instanceof Person.Known known ? Map.of("player", known.id().toString()) : Map.of();
    }

    /** All that a region was, for the audit log: enough to make it again. */
    public static Map<String, Object> everything(Region region) {
        Map<String, Object> all = new LinkedHashMap<>();
        all.put("shape", region.shape().name().toLowerCase(Locale.ROOT));
        if (region.min() != null) {
            all.put("from", region.min().toString());
            all.put("to", region.max().toString());
        }
        all.put("priority", region.priority());
        if (region.parent() != null) {
            all.put("parent", region.parent());
        }
        putIfAny(all, "owners", region.owners().all().stream().map(RegionActions::text));
        putIfAny(all, "members", region.members().all().stream().map(RegionActions::text));
        putIfAny(all, "flags", region.flags().entrySet().stream().map(flag -> flag.getKey() + "=" + flag.getValue()));
        return all;
    }

    private static void putIfAny(Map<String, Object> all, String key, Stream<String> values) {
        String joined = values.collect(Collectors.joining(", "));
        if (!joined.isEmpty()) {
            all.put(key, joined);
        }
    }

    private static String text(Person person) {
        return switch (person) {
            case Person.Known known -> known.id().toString();
            case Person.Named named -> named.name();
            case Person.Group group -> "g:" + group.name();
        };
    }
}
