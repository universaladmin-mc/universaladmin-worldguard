package dev.universaladmin.worldguard.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.action.Action;
import dev.universaladmin.action.ActionContext;
import dev.universaladmin.action.ActionResult;
import dev.universaladmin.action.ActionResult.FailureReason;
import dev.universaladmin.action.Actor;
import dev.universaladmin.action.Source;
import dev.universaladmin.worldguard.FakeRegions;
import dev.universaladmin.worldguard.TestScheduler;
import dev.universaladmin.worldguard.region.Change;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionIndex;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The fake regions complain about every change off the main thread and about every long search on it. */
class RegionActionsTest {

    private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final RegionKey GLOBAL = new RegionKey("world", RegionKey.GLOBAL);

    private final TestScheduler scheduler = new TestScheduler();
    private final FakeRegions regions = new FakeRegions(scheduler);
    private final RegionKey spawn = regions.region("world", "spawn", 0, null);

    private static <I, R> ActionResult<R> run(Action<I, R> action, I input) {
        return action.execute(new ActionContext(Actor.console(), Source.COMMAND), input).join();
    }

    private static void assertFailed(FailureReason reason, String key, List<Object> args, ActionResult<?> result) {
        ActionResult.Failure<?> failure = assertInstanceOf(ActionResult.Failure.class, result);
        assertEquals(reason, failure.reason());
        assertEquals(key, failure.messageKey().value());
        assertEquals(args, failure.messageArgs());
    }

    private static <R> ActionResult.Success<R> assertWorked(String key, List<Object> args, ActionResult<R> result) {
        assertInstanceOf(ActionResult.Success.class, result, result.toString());
        ActionResult.Success<R> success = (ActionResult.Success<R>) result;
        assertEquals(key, success.messageKey().value());
        assertEquals(args, success.messageArgs());
        return success;
    }

    private Region spawn() {
        return regions.find(spawn).orElseThrow();
    }

    @Test
    void aFlagKeepsWhatItWasAndWhatItIs() {
        var action = new RegionActions.SetFlag(regions, scheduler);

        assertEquals(new Change(null, "deny"), assertWorked("worldguard.result.flag-set", List.of("pvp", "spawn", "deny"),
                run(action, new SetFlagInput(spawn, "pvp", "deny", null))).value());
        assertEquals(new Change("deny", "allow (members)"), assertWorked("worldguard.result.flag-set", List.of("pvp", "spawn", "allow (members)"),
                run(action, new SetFlagInput(spawn, "pvp", "allow", "members"))).value());
        assertEquals(new Change("allow (members)", null), assertWorked("worldguard.result.flag-removed", List.of("pvp", "spawn"),
                run(action, new SetFlagInput(spawn, "pvp", null, null))).value());
        assertEquals(Map.of(), spawn().flags());
    }

    @Test
    void aFlagThatCannotBeSetSaysWhy() {
        var action = new RegionActions.SetFlag(regions, scheduler);

        assertFailed(FailureReason.VALIDATION, "worldguard.error.flag-value", List.of("often", "heal-delay", "Not a number: often"),
                run(action, new SetFlagInput(spawn, "heal-delay", "often", null)));
        assertFailed(FailureReason.VALIDATION, "worldguard.error.place-elsewhere", List.of("teleport", "world"),
                run(action, new SetFlagInput(spawn, "teleport", "here", null)));
        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-flag", List.of("no-such-flag"),
                run(action, new SetFlagInput(spawn, "no-such-flag", "allow", null)));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.orphaned-flag", List.of("shop-owner"),
                run(action, new SetFlagInput(spawn, "shop-owner", "Steve", null)));
        assertEquals(Map.of(), spawn().flags());
    }

    @Test
    void flagsOfTheWholeWorldWork() {
        run(new RegionActions.SetFlag(regions, scheduler), new SetFlagInput(GLOBAL, "pvp", "deny", null));

        assertEquals(new FlagValue("deny", null), regions.find(GLOBAL).orElseThrow().flags().get("pvp"));
    }

    @Test
    void priorities() {
        var action = new RegionActions.SetPriority(regions, scheduler);

        assertEquals(new Change("0", "-5"), assertWorked("worldguard.result.priority-set", List.of("spawn", "-5"),
                run(action, new SetPriorityInput(spawn, -5))).value());
        assertEquals(-5, spawn().priority());
        assertFailed(FailureReason.CONFLICT, "worldguard.error.global-priority", List.of(), run(action, new SetPriorityInput(GLOBAL, 5)));
    }

    @Test
    void peopleComeAndGo() {
        var add = new RegionActions.ChangePeople(regions, scheduler, true);
        var remove = new RegionActions.ChangePeople(regions, scheduler, false);
        PersonInput steve = new PersonInput(spawn, Role.MEMBER, new Person.Known(STEVE), "Steve");
        PersonInput staff = new PersonInput(spawn, Role.OWNER, new Person.Group("staff"), "staff");

        assertWorked("worldguard.result.added-member", List.of("Steve", "spawn"), run(add, steve));
        assertWorked("worldguard.result.added-owner", List.of("staff", "spawn"), run(add, staff));
        assertTrue(spawn().members().has(new Person.Known(STEVE)));
        assertTrue(spawn().owners().has(new Person.Group("staff")));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.already-member", List.of("Steve", "spawn"), run(add, steve));

        assertWorked("worldguard.result.removed-member", List.of("Steve", "spawn"), run(remove, steve));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.not-member", List.of("Steve", "spawn"), run(remove, steve));
        assertEquals(1, spawn().owners().size());
    }

    @Test
    void aDeletedRegionLeavesItsChildrenAndIsRemembered() {
        RegionKey shop = regions.region("world", "shop", 5, "spawn");
        run(new RegionActions.SetFlag(regions, scheduler), new SetFlagInput(spawn, "pvp", "deny", "non_members"));
        run(new RegionActions.ChangePeople(regions, scheduler, true), new PersonInput(spawn, Role.OWNER, new Person.Known(STEVE), "Steve"));
        run(new RegionActions.ChangePeople(regions, scheduler, true), new PersonInput(spawn, Role.MEMBER, new Person.Group("vip"), "vip"));

        Region was = assertWorked("worldguard.result.deleted", List.of("spawn", "world"),
                run(new RegionActions.Delete(regions, new RegionIndex(regions, scheduler), scheduler), spawn)).value();

        assertFalse(regions.exists(spawn));
        assertNull(regions.find(shop).orElseThrow().parent());
        assertEquals(Map.of("shape", "cuboid", "from", "0, 60, 0", "to", "15, 80, 15", "priority", 0,
                "owners", STEVE.toString(), "members", "g:vip", "flags", "pvp=deny (non_members)"), RegionActions.everything(was));
    }

    @Test
    void theWholeWorldIsNotDeleted() {
        assertFailed(FailureReason.CONFLICT, "worldguard.error.global-delete", List.of(),
                run(new RegionActions.Delete(regions, new RegionIndex(regions, scheduler), scheduler), GLOBAL));
    }

    @Test
    void aRegionThatIsGoneIsNotChanged() {
        RegionKey gone = new RegionKey("world", "gone");
        List<Object> args = List.of("gone", "world");

        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-region", args,
                run(new RegionActions.SetFlag(regions, scheduler), new SetFlagInput(gone, "pvp", "deny", null)));
        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-region", args,
                run(new RegionActions.SetPriority(regions, scheduler), new SetPriorityInput(gone, 1)));
        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-region", args,
                run(new RegionActions.ChangePeople(regions, scheduler, true), new PersonInput(gone, Role.OWNER, new Person.Group("vip"), "vip")));
        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-region", args,
                run(new RegionActions.Delete(regions, new RegionIndex(regions, scheduler), scheduler), gone));
    }
}
