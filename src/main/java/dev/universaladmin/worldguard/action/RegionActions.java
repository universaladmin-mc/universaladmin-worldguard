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
import dev.universaladmin.worldguard.region.FlagValue;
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
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * What staff can change about a region. The changes happen on the main thread, where WorldGuard's own commands make
 * them, too; WorldGuard saves them on its own. Every action looks the region up again and compares it with what staff
 * saw when they decided: since then it may be gone, be another one with the same name, or have been changed by somebody
 * else.
 */
public final class RegionActions {

    /** The database keeps an entry's metadata in one field of 64 KB: five lists of this length fit. */
    static final int LONGEST_LIST = 10_000;

    private RegionActions() {
    }

    static <R> ActionResult<R> gone(RegionKey region) {
        return ActionResult.failure(FailureReason.NOT_FOUND, MessageKey.of("worldguard.error.no-region"), region.id(), region.world());
    }

    private static <R> ActionResult<R> changed(RegionKey region) {
        return ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.changed"), region.id());
    }

    /** Runs {@code change} on the main thread with the region as it is by then, if it still is the one that was shown. */
    private static <R> CompletableFuture<ActionResult<R>> change(
            Regions regions, TaskScheduler scheduler, Region shown, Function<Region, ActionResult<R>> change) {
        return scheduler.supplyOnMainThread(() -> regions.find(shown.key())
                .map(region -> region.samePlace(shown) ? change.apply(region) : RegionActions.<R>changed(shown.key()))
                .orElseGet(() -> gone(shown.key())));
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
            return change(regions, scheduler, input.shown(), region -> {
                Optional<FlagInfo> flag = regions.flag(input.flag());
                if (flag.isEmpty()) {
                    return ActionResult.failure(FailureReason.NOT_FOUND, MessageKey.of("worldguard.error.no-flag"), input.flag());
                }
                if (flag.get().type() == FlagInfo.Type.ORPHANED) {
                    return ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.orphaned-flag"), input.flag());
                }
                FlagValue now = region.flags().get(input.flag());
                if (!Objects.equals(now, input.before())) {
                    return now == null
                            ? ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.flag-gone"), input.flag(), region.key().id())
                            : ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.flag-changed"),
                                    input.flag(), region.key().id(), now.toString());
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
            return change(regions, scheduler, input.shown(), region -> {
                if (input.region().global()) {
                    // It counts below every other region, whatever its number says.
                    return ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.global-priority"));
                }
                if (region.priority() != input.shown().priority()) {
                    return changed(region.key());
                }
                return ActionResult.success(regions.setPriority(input.region(), input.priority()),
                        MessageKey.of("worldguard.result.priority-set"), region.key().id(), Integer.toString(input.priority()));
            });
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
            return change(regions, scheduler, input.shown(), region -> {
                // Whether the first one is added or the last one removed decides there whether a whole world is protected.
                if (region.key().global() && !(region.owners().equals(input.shown().owners()) && region.members().equals(input.shown().members()))) {
                    return changed(region.key());
                }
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
     * Deletes a region, if it still is in every way what staff were asked about. WorldGuard rebuilds its search tree for
     * that and does it off the main thread itself. The result is the region as it was: with it in the audit log it can
     * be made again.
     */
    public static final class Delete implements Action<DeleteInput, Deleted> {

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
        public CompletableFuture<ActionResult<Deleted>> execute(ActionContext context, DeleteInput input) {
            RegionKey key = input.region();
            if (key.global()) {
                return CompletableFuture.completedFuture(
                        ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.global-delete")));
            }
            return scheduler.supplyAsync(() -> regions.children(key)).thenCompose(children ->
                    scheduler.supplyOnMainThread(() -> regions.find(key)).thenCompose(found -> {
                        if (found.isEmpty()) {
                            return CompletableFuture.completedFuture(RegionActions.<Deleted>gone(key));
                        }
                        if (!found.get().equals(input.shown()) || !children.equals(input.children())) {
                            return CompletableFuture.completedFuture(RegionActions.<Deleted>changed(key));
                        }
                        return scheduler.supplyAsync(() -> {
                            regions.delete(key);
                            index.forget(key.world());
                            return ActionResult.success(new Deleted(found.get(), children),
                                    MessageKey.of("worldguard.result.deleted"), key.id(), key.world());
                        });
                    }));
        }
    }

    /** Whom a change of the owners or members was about: names change, ids do not. */
    public static Map<String, Object> about(PersonInput input) {
        return input.person() instanceof Person.Known known ? Map.of("player", known.id().toString()) : Map.of();
    }

    /** What a deleted region was, for the audit log: enough to make it again, unless a list is longer than any usual one. */
    public static Map<String, Object> everything(Deleted deleted) {
        Region region = deleted.region();
        Map<String, Object> all = new LinkedHashMap<>();
        all.put("shape", region.shape().name().toLowerCase(Locale.ROOT));
        if (region.min() != null) {
            all.put("from", region.min().toString());
            all.put("to", region.max().toString());
        }
        putIfAny(all, "corners", "; ", region.corners().stream().map(Region.Corner::toString));
        all.put("priority", region.priority());
        if (region.parent() != null) {
            all.put("parent", region.parent());
        }
        putIfAny(all, "children", ", ", deleted.children().stream());
        putIfAny(all, "owners", ", ", region.owners().all().stream().map(RegionActions::text));
        putIfAny(all, "members", ", ", region.members().all().stream().map(RegionActions::text));
        putIfAny(all, "flags", ", ", region.flags().entrySet().stream().map(flag -> flag.getKey() + "=" + flag.getValue()));
        return all;
    }

    /** As many of them as fit, and how many do not. */
    private static void putIfAny(Map<String, Object> all, String key, String between, Stream<String> values) {
        StringBuilder joined = new StringBuilder();
        int left = 0;
        for (String value : values.toList()) {
            if (left > 0 || joined.length() + between.length() + value.length() > LONGEST_LIST) {
                left++;
            } else {
                joined.append(joined.isEmpty() ? "" : between).append(value);
            }
        }
        if (left > 0) {
            joined.append(" (and ").append(left).append(" more)");
        }
        if (!joined.isEmpty()) {
            all.put(key, joined.toString());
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
