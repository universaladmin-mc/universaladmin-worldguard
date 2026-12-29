package dev.universaladmin.worldguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.Situation;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

/** Vanished staff must look like somebody who is not on the server, down to the last word. */
class SituationsTest {

    private static final Place OFFICE = new Place("world", 500, 64, 500);
    private static final Place WHERE_THEY_LEFT = new Place("world", 1, 64, 1);

    private final TestScheduler scheduler = new TestScheduler();
    private final FakeRegions regions = new FakeRegions(scheduler);
    private final Map<UUID, Place> left = new HashMap<>();
    private final Player boss = player(false);
    private final Player helper = player(false);
    private final Player admin = player(true);
    private final Situations situations = new Situations(regions, scheduler, new Situations.Whereabouts() {

        @Override
        public Optional<Place> now(UUID player, CommandSender viewer) {
            return Optional.of(boss).filter(online -> online.getUniqueId().equals(player) && ServerWhereabouts.mayKnow(viewer, online)).map(online -> OFFICE);
        }

        @Override
        public Optional<Place> last(UUID player) {
            return Optional.ofNullable(left.get(player));
        }
    });

    /** @param seesAll whether they see vanished players */
    private static Player player(boolean seesAll) {
        UUID id = UUID.randomUUID();
        return (Player) Proxy.newProxyInstance(SituationsTest.class.getClassLoader(), new Class<?>[] {Player.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getUniqueId" -> id;
            case "canSee" -> seesAll;
            case "equals" -> proxy == args[0];
            case "hashCode" -> id.hashCode();
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private Optional<Situation> of(UUID player, CommandSender viewer) {
        return situations.of(player, viewer).join();
    }

    @Test
    void whoMaySeeThemGetsWhereTheyAreNow() {
        left.put(boss.getUniqueId(), WHERE_THEY_LEFT);
        CommandSender console = (CommandSender) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ConsoleCommandSender.class}, (proxy, method, args) -> null);

        for (CommandSender viewer : new CommandSender[] {admin, console, boss}) {
            Situation situation = of(boss.getUniqueId(), viewer).orElseThrow();
            assertEquals(OFFICE, situation.place());
            assertTrue(situation.here());
            assertEquals(Optional.of(situation), situations.now(boss.getUniqueId(), viewer));
        }
    }

    @Test
    void everybodyElseGetsWhatTheyGetForSomebodyWhoIsNotHere() {
        UUID offline = UUID.randomUUID();
        left.put(boss.getUniqueId(), WHERE_THEY_LEFT);
        left.put(offline, WHERE_THEY_LEFT);

        Situation hidden = of(boss.getUniqueId(), helper).orElseThrow();
        assertFalse(hidden.here());
        assertEquals(of(offline, helper).orElseThrow(), hidden);
        assertEquals(Optional.empty(), situations.now(boss.getUniqueId(), helper));
    }

    @Test
    void aPlaceNobodyKnowsIsNotReplacedByTheOneWhereTheyAre() {
        assertEquals(Optional.empty(), of(boss.getUniqueId(), helper));
    }
}
