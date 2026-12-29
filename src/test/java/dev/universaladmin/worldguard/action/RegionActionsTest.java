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
import dev.universaladmin.worldguard.region.People;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionIndex;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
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

    private Region global() {
        return regions.find(GLOBAL).orElseThrow();
    }

    private ActionResult<Deleted> delete(Region shown, String... children) {
        return run(new RegionActions.Delete(regions, new RegionIndex(regions, scheduler), scheduler), new DeleteInput(shown, List.of(children)));
    }

    private void add(Region region, Role role, Person person) {
        assertInstanceOf(ActionResult.Success.class, run(new RegionActions.ChangePeople(regions, scheduler, true), new PersonInput(region, role, person, "somebody")));
    }

    @Test
    void aFlagKeepsWhatItWasAndWhatItIs() {
        var action = new RegionActions.SetFlag(regions, scheduler);

        assertEquals(new Change(null, "deny"), assertWorked("worldguard.result.flag-set", List.of("pvp", "spawn", "deny"),
                run(action, new SetFlagInput(spawn(), "pvp", "deny", null))).value());
        assertEquals(new Change("deny", "allow (members)"), assertWorked("worldguard.result.flag-set", List.of("pvp", "spawn", "allow (members)"),
                run(action, new SetFlagInput(spawn(), "pvp", "allow", "members"))).value());
        assertEquals(new Change("allow (members)", null), assertWorked("worldguard.result.flag-removed", List.of("pvp", "spawn"),
                run(action, new SetFlagInput(spawn(), "pvp", null, null))).value());
        assertEquals(Map.of(), spawn().flags());
    }

    @Test
    void aFlagThatCannotBeSetSaysWhy() {
        var action = new RegionActions.SetFlag(regions, scheduler);

        assertFailed(FailureReason.VALIDATION, "worldguard.error.flag-value", List.of("often", "heal-delay", "Not a number: often"),
                run(action, new SetFlagInput(spawn(), "heal-delay", "often", null)));
        assertFailed(FailureReason.VALIDATION, "worldguard.error.place-elsewhere", List.of("teleport", "world"),
                run(action, new SetFlagInput(spawn(), "teleport", "here", null)));
        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-flag", List.of("no-such-flag"),
                run(action, new SetFlagInput(spawn(), "no-such-flag", "allow", null)));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.orphaned-flag", List.of("shop-owner"),
                run(action, new SetFlagInput(spawn(), "shop-owner", "Steve", null)));
        assertEquals(Map.of(), spawn().flags());
    }

    @Test
    void flagsOfTheWholeWorldWork() {
        run(new RegionActions.SetFlag(regions, scheduler), new SetFlagInput(global(), "pvp", "deny", null));

        assertEquals(new FlagValue("deny", null), regions.find(GLOBAL).orElseThrow().flags().get("pvp"));
    }

    @Test
    void priorities() {
        var action = new RegionActions.SetPriority(regions, scheduler);

        assertEquals(new Change("0", "-5"), assertWorked("worldguard.result.priority-set", List.of("spawn", "-5"),
                run(action, new SetPriorityInput(spawn(), -5))).value());
        assertEquals(-5, spawn().priority());
        assertFailed(FailureReason.CONFLICT, "worldguard.error.global-priority", List.of(), run(action, new SetPriorityInput(global(), 5)));
    }

    @Test
    void peopleComeAndGo() {
        var add = new RegionActions.ChangePeople(regions, scheduler, true);
        var remove = new RegionActions.ChangePeople(regions, scheduler, false);
        // Somebody else adding another one in between does not matter for a region of its own.
        PersonInput steve = new PersonInput(spawn(), Role.MEMBER, new Person.Known(STEVE), "Steve");
        PersonInput staff = new PersonInput(spawn(), Role.OWNER, new Person.Group("staff"), "staff");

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
        run(new RegionActions.SetFlag(regions, scheduler), new SetFlagInput(spawn(), "pvp", "deny", "non_members"));
        run(new RegionActions.ChangePeople(regions, scheduler, true), new PersonInput(spawn(), Role.OWNER, new Person.Known(STEVE), "Steve"));
        run(new RegionActions.ChangePeople(regions, scheduler, true), new PersonInput(spawn(), Role.MEMBER, new Person.Group("vip"), "vip"));

        Deleted was = assertWorked("worldguard.result.deleted", List.of("spawn", "world"), delete(spawn(), "shop")).value();

        assertFalse(regions.exists(spawn));
        assertNull(regions.find(shop).orElseThrow().parent());
        assertEquals(Map.of("shape", "cuboid", "from", "0, 60, 0", "to", "15, 80, 15", "priority", 0, "children", "shop",
                "owners", STEVE.toString(), "members", "g:vip", "flags", "pvp=deny (non_members)"), RegionActions.everything(was));
    }

    private static Region polygon(int corners) {
        return new Region(new RegionKey("world", "star"), Region.Shape.POLYGON, new Region.Point(-5, 0, 0), new Region.Point(corners, 9, 1),
                IntStream.range(0, corners).mapToObj(corner -> new Region.Corner(corner - 5, corner % 2)).toList(),
                0, "spawn", People.NOBODY, People.NOBODY, Map.of(), false);
    }

    @Test
    void ofAPolygonEveryCornerIsRemembered() {
        assertEquals(Map.of("shape", "polygon", "from", "-5, 0, 0", "to", "3, 9, 1", "corners", "-5, 0; -4, 1; -3, 0", "priority", 0, "parent", "spawn"),
                RegionActions.everything(new Deleted(polygon(3), List.of())));
    }

    /** The database would refuse an entry that is too long, and then nothing at all would be known about the region. */
    @Test
    void anEndlessListIsCutAndSaysSo() {
        String corners = RegionActions.everything(new Deleted(polygon(20_000), List.of())).get("corners").toString();

        assertTrue(corners.length() < RegionActions.LONGEST_LIST + 30, corners.length() + "");
        assertTrue(corners.startsWith("-5, 0; -4, 1; ") && corners.matches(".*; \\d+, [01] \\(and \\d+ more\\)"), corners.substring(corners.length() - 60));
        int left = Integer.parseInt(corners.replaceAll(".*and (\\d+) more.*", "$1"));
        assertEquals(20_000, corners.split(";").length + left);
    }

    @Test
    void anotherRegionWithTheSameNameIsNotTouched() {
        Region shown = spawn();
        regions.move(spawn, 500);
        Region other = spawn();

        assertFailed(FailureReason.CONFLICT, "worldguard.error.changed", List.of("spawn"), delete(shown));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.changed", List.of("spawn"),
                run(new RegionActions.SetPriority(regions, scheduler), new SetPriorityInput(shown, 7)));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.changed", List.of("spawn"),
                run(new RegionActions.SetFlag(regions, scheduler), new SetFlagInput(shown, "pvp", "deny", null)));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.changed", List.of("spawn"),
                run(new RegionActions.ChangePeople(regions, scheduler, true), new PersonInput(shown, Role.OWNER, new Person.Known(STEVE), "Steve")));
        assertEquals(other, spawn());
    }

    @Test
    void onlyWhatWasShownIsDeleted() {
        Region shown = spawn();
        add(shown, Role.MEMBER, new Person.Known(STEVE));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.changed", List.of("spawn"), delete(shown));

        regions.region("world", "shop", 5, "spawn");
        assertFailed(FailureReason.CONFLICT, "worldguard.error.changed", List.of("spawn"), delete(spawn()));
        assertWorked("worldguard.result.deleted", List.of("spawn", "world"), delete(spawn(), "shop"));
    }

    @Test
    void whatAColleagueHasJustSetIsNotOverwritten() {
        var setFlag = new RegionActions.SetFlag(regions, scheduler);
        var setPriority = new RegionActions.SetPriority(regions, scheduler);
        Region shown = spawn();
        run(setFlag, new SetFlagInput(shown, "greeting", "Private house", "non_members"));
        run(setPriority, new SetPriorityInput(shown, 3));

        assertFailed(FailureReason.CONFLICT, "worldguard.error.flag-changed", List.of("greeting", "spawn", "Private house (non_members)"),
                run(setFlag, new SetFlagInput(shown, "greeting", "Hello", null)));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.changed", List.of("spawn"), run(setPriority, new SetPriorityInput(shown, 4)));
        assertWorked("worldguard.result.flag-set", List.of("pvp", "spawn", "deny"), run(setFlag, new SetFlagInput(shown, "pvp", "deny", null)));

        shown = spawn();
        run(setFlag, new SetFlagInput(shown, "greeting", null, null));
        assertFailed(FailureReason.CONFLICT, "worldguard.error.flag-gone", List.of("greeting", "spawn"),
                run(setFlag, new SetFlagInput(shown, "greeting", "Hello", null)));
        assertEquals(3, spawn().priority());
    }

    /** With the first one a whole world is protected and without the last one it is open: that has to be what was asked. */
    @Test
    void whoBelongsToTheWholeWorldHasToBeWhatWasShown() {
        var remove = new RegionActions.ChangePeople(regions, scheduler, false);
        add(global(), Role.MEMBER, new Person.Known(STEVE));
        add(global(), Role.OWNER, new Person.Group("staff"));
        Region two = global();
        run(remove, new PersonInput(two, Role.OWNER, new Person.Group("staff"), "staff"));

        assertFailed(FailureReason.CONFLICT, "worldguard.error.changed", List.of("__global__"),
                run(remove, new PersonInput(two, Role.MEMBER, new Person.Known(STEVE), "Steve")));
        assertEquals(1, global().people());
        assertWorked("worldguard.result.removed-member", List.of("Steve", "__global__"),
                run(remove, new PersonInput(global(), Role.MEMBER, new Person.Known(STEVE), "Steve")));
    }

    @Test
    void theWholeWorldIsNotDeleted() {
        assertFailed(FailureReason.CONFLICT, "worldguard.error.global-delete", List.of(),
                delete(global()));
    }

    @Test
    void aRegionThatIsGoneIsNotChanged() {
        Region gone = new Region(new RegionKey("world", "gone"), Region.Shape.NONE, null, null, List.of(), 0, null, People.NOBODY, People.NOBODY, Map.of(), false);
        List<Object> args = List.of("gone", "world");

        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-region", args,
                run(new RegionActions.SetFlag(regions, scheduler), new SetFlagInput(gone, "pvp", "deny", null)));
        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-region", args,
                run(new RegionActions.SetPriority(regions, scheduler), new SetPriorityInput(gone, 1)));
        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-region", args,
                run(new RegionActions.ChangePeople(regions, scheduler, true), new PersonInput(gone, Role.OWNER, new Person.Group("vip"), "vip")));
        assertFailed(FailureReason.NOT_FOUND, "worldguard.error.no-region", args,
                delete(gone));
    }
}
