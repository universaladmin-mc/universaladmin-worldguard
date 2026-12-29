package dev.universaladmin.worldguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.action.ActionContext;
import dev.universaladmin.action.ActionDefinition;
import dev.universaladmin.action.ActionId;
import dev.universaladmin.action.ActionResult;
import dev.universaladmin.action.Actor;
import dev.universaladmin.action.AuditDetails;
import dev.universaladmin.action.Source;
import dev.universaladmin.localization.MessageKey;
import dev.universaladmin.permission.PermissionDefault;
import dev.universaladmin.worldguard.action.DeleteInput;
import dev.universaladmin.worldguard.action.PersonInput;
import dev.universaladmin.worldguard.action.RegionActionIds;
import dev.universaladmin.worldguard.action.SetFlagInput;
import dev.universaladmin.worldguard.action.SetPriorityInput;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionIndex;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class WorldGuardModuleTest {

    private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final TestScheduler scheduler = new TestScheduler();
    private final FakeRegions regions = new FakeRegions(scheduler);
    private final RegionKey spawn = regions.region("world", "spawn", 3, null);
    private final Map<ActionId, ActionDefinition<?, ?>> actions = WorldGuardModule
            .actions(regions, new RegionIndex(regions, scheduler), scheduler).stream()
            .collect(Collectors.toMap(ActionDefinition::id, Function.identity()));

    /** What an action writes into the audit log, and the sentence for it in both languages. */
    private record Entry(AuditDetails details, String english, String german) {
    }

    @SuppressWarnings("unchecked")
    private <I, R> Entry audited(ActionId id, I input) {
        ActionDefinition<I, R> definition = (ActionDefinition<I, R>) actions.get(id);
        ActionResult<R> result = definition.action().execute(new ActionContext(Actor.console(), Source.COMMAND), input).join();
        List<Object> args = new ArrayList<>(List.of("Alex", definition.targetExtractor().apply(input).orElseThrow().displayName()));
        args.addAll(definition.auditArgs().apply(input));
        return new Entry(definition.auditDetails().apply(input, result), sentence("en_US", id, args), sentence("de_DE", id, args));
    }

    private Region spawn() {
        return regions.find(spawn).orElseThrow();
    }

    private static String sentence(String locale, ActionId id, List<Object> args) {
        TestMessages messages = new TestMessages(locale);
        return messages.get(MessageKey.of("audit.entry." + id.toString().replace(':', '.') + ".text"),
                args.stream().map(arg -> arg.toString().startsWith("text:")
                        ? messages.get(MessageKey.of(arg.toString().substring(5))).replaceAll("<[^>]+>", "") : arg).toArray());
    }

    /** {@code /admin modules} lists every extension by its plugin; the menu says what is in it. */
    @Test
    void theModuleIsNamedAfterThePluginAndTheMenuEntryAfterItsContent() {
        assertEquals("WorldGuard", new WorldGuardModule(regions, null).descriptor().displayName());
        assertEquals("Regions", TestMessages.bundled("en_US").get("menu.worldguard.regions.name"));
        assertEquals("Regionen", TestMessages.bundled("de_DE").get("menu.worldguard.regions.name"));
    }

    @Test
    void everyActionHasItsOwnPermissionAndOperatorsOnlyHaveIt() {
        assertEquals(RegionActionIds.ALL.stream().collect(Collectors.toSet()), actions.keySet());
        assertEquals(WorldGuardPermissions.FLAGS, actions.get(RegionActionIds.SET_FLAG).permission());
        assertEquals(WorldGuardPermissions.PRIORITY, actions.get(RegionActionIds.SET_PRIORITY).permission());
        assertEquals(WorldGuardPermissions.MEMBERS, actions.get(RegionActionIds.ADD_PERSON).permission());
        assertEquals(WorldGuardPermissions.MEMBERS, actions.get(RegionActionIds.REMOVE_PERSON).permission());
        assertEquals(WorldGuardPermissions.TELEPORT, actions.get(RegionActionIds.TELEPORT).permission());
        assertEquals(WorldGuardPermissions.DELETE, actions.get(RegionActionIds.DELETE).permission());
        WorldGuardPermissions.ALL.forEach(permission -> assertEquals(PermissionDefault.OP, permission.defaultValue(), permission.node().value()));
        assertEquals(6, WorldGuardPermissions.ALL.size());
    }

    @Test
    void aFlagInTheAuditLog() {
        audited(RegionActionIds.SET_FLAG, new SetFlagInput(spawn(), "pvp", "allow", null));
        Entry entry = audited(RegionActionIds.SET_FLAG, new SetFlagInput(spawn(), "pvp", "deny", "non_members"));

        assertEquals("allow", entry.details().oldValue());
        assertEquals("deny (non_members)", entry.details().newValue());
        assertEquals("world", entry.details().world());
        assertEquals("Alex changed the flag pvp of region spawn in world: deny (non_members)", entry.english());

        entry = audited(RegionActionIds.SET_FLAG, new SetFlagInput(spawn(), "pvp", null, null));
        assertEquals("deny (non_members)", entry.details().oldValue());
        assertEquals(null, entry.details().newValue());
        assertEquals("Alex changed the flag pvp of region spawn in world: not set", entry.english());
        assertEquals("Alex hat das Flag pvp der Region spawn in world geändert: nicht gesetzt", entry.german());
    }

    @Test
    void aPriorityInTheAuditLog() {
        Entry entry = audited(RegionActionIds.SET_PRIORITY, new SetPriorityInput(spawn(), 1500));

        assertEquals("3", entry.details().oldValue());
        assertEquals("1500", entry.details().newValue());
        assertEquals("Alex hat die Priorität der Region spawn in world auf 1500 gesetzt", entry.german());
    }

    @Test
    void peopleInTheAuditLog() {
        PersonInput steve = new PersonInput(spawn(), Role.MEMBER, new Person.Known(STEVE), "Steve");

        Entry added = audited(RegionActionIds.ADD_PERSON, steve);
        assertEquals("Steve (member)", added.details().newValue());
        assertEquals(Map.of("player", STEVE.toString()), added.details().metadata());
        assertEquals("Alex added Steve to region spawn in world as member", added.english());

        Entry removed = audited(RegionActionIds.REMOVE_PERSON, steve);
        assertEquals("Steve (member)", removed.details().oldValue());
        assertEquals("Alex hat Steve aus der Region spawn in world entfernt: Mitglied", removed.german());
    }

    @Test
    void aDeletedRegionInTheAuditLog() {
        regions.region("world", "shop", 0, "spawn");
        Entry entry = audited(RegionActionIds.DELETE, new DeleteInput(spawn(), List.of("shop")));

        assertEquals(new HashMap<>(Map.of("shape", "cuboid", "from", "0, 60, 0", "to", "15, 80, 15", "priority", 3, "children", "shop")),
                entry.details().metadata());
        assertEquals("Alex deleted region spawn in world", entry.english());
        assertTrue(entry.german().contains("gelöscht"));
    }
}
